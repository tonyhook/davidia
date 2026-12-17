package com.addavidia.platform.core.branding;

import java.time.Duration;
import java.util.EnumSet;
import java.util.UUID;

import com.addavidia.platform.core.branding.BrandingJob.Preview;
import com.addavidia.platform.core.branding.BrandingJob.State;
import com.addavidia.platform.core.branding.BrandingJobRepository.Domain;
import com.addavidia.platform.core.error.ResourceConflictException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class BrandingJobs {
    private static final Duration CLAIM_TIMEOUT = Duration.ofMinutes(10);
    private static final Logger log = LoggerFactory.getLogger(BrandingJobs.class);
    private final BrandingJobRepository repository;
    private final TransactionTemplate transactions;
    private final VisualGenerator generator;

    BrandingJobs(
            BrandingJobRepository repository,
            TransactionTemplate transactions,
            VisualGenerator generator) {
        this.repository = repository;
        this.transactions = transactions;
        this.generator = generator;
    }

    record Status(State state, boolean configured, boolean canGenerate) {
    }

    private record Claim(long id, long entryId, String token, String description) {
    }

    Preview preview(long id) {
        return repository.preview(id).orElseThrow(ResourceNotFoundException::new);
    }

    Status status(long id) {
        var domain = repository.findDomain(id).orElseThrow(ResourceNotFoundException::new);
        return status(id, domain);
    }

    @TransactionalEventListener
    void created(BrandingRequested event) {
        if (generator.enabled()) {
            Thread.startVirtualThread(() -> {
                try {
                    generate(claim(event.domainId()));
                } catch (ResourceNotFoundException | ResourceConflictException ignored) {
                    // An empty description, disabled domain or another claimant needs no work.
                }
            });
        }
    }

    void start(long id) {
        Claim claim = claim(id);
        Thread.startVirtualThread(() -> generate(claim));
    }

    private Status status(long id, Domain domain) {
        if (repository.hasAssets(domain.entryId())) {
            return new Status(State.READY, generator.enabled(), false);
        }

        State state = repository.findJob(id).map(job -> {
            // A crashed worker must not block a manual retry forever.
            if (job.state() == State.RUNNING && System.currentTimeMillis()
                    - job.startedAt() > CLAIM_TIMEOUT.toMillis()) {
                return State.FAILED;
            }
            return job.state();
        }).orElse(State.EMPTY);
        return new Status(
                state,
                generator.enabled(),
                generator.enabled() && domain.enabled() && !domain.description().isBlank()
                        && (state == State.EMPTY || state == State.FAILED));
    }

    private Claim claim(long id) {
        return transactions.execute(tx -> {
            var domain = repository.lockDomain(id).orElseThrow(ResourceNotFoundException::new);
            var status = status(id, domain);
            if (!status.canGenerate()) {
                throw new ResourceConflictException();
            }

            var claim = new Claim(
                    id,
                    domain.entryId(),
                    UUID.randomUUID().toString(),
                    domain.description());
            if (status.state == State.EMPTY) {
                repository.insertJob(id, claim.token, System.currentTimeMillis());
            } else {
                repository.restartJob(id, claim.token, System.currentTimeMillis());
            }
            return claim;
        });
    }

    private void generate(Claim claim) {
        try {
            var assets = generator.generate(claim.description);
            if (!assets.keySet().equals(EnumSet.allOf(Artwork.Kind.class))) {
                throw new IllegalStateException("Incomplete assets");
            }

            transactions.executeWithoutResult(tx -> {
                if (!repository.finish(claim.id, claim.token, State.READY)) {
                    return;
                }
                assets.forEach(
                        (kind, asset) -> repository.insertAsset(claim.entryId, kind, asset));
            });
        } catch (Exception ex) {
            log.warn("Branding generation failed for domain {} ({})",
                    claim.id,
                    ex.getClass().getSimpleName());
            repository.finish(claim.id, claim.token, State.FAILED);
        }
    }
}
