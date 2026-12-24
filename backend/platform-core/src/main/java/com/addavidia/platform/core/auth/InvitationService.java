package com.addavidia.platform.core.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

import com.addavidia.platform.core.entry.NamespaceRepository;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class InvitationService {
    private final SecureRandom random = new SecureRandom();
    private final NamespaceRepository namespaces;
    private final AccountDirectoryRepository directory;
    private final InvitationRepository invitations;
    private final TenantRepository tenants;

    InvitationService(
            NamespaceRepository namespaces,
            AccountDirectoryRepository directory,
            InvitationRepository invitations,
            TenantRepository tenants) {
        this.namespaces = namespaces;
        this.directory = directory;
        this.invitations = invitations;
        this.tenants = tenants;
    }

    record Invitation(String token) {
        @Override
        public String toString() {
            return "Invitation[redacted]";
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Invitation issue(AccountPrincipal actor, long tenantId) {
        namespaces.lock(businessNamespace(actor));
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        invitations.insert(digest(token),
                tenantId,
                actor.userId(),
                System.currentTimeMillis() + Duration.ofDays(1).toMillis());
        return new Invitation(token);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public long accept(AccountPrincipal actor, Invitation invitation) {
        long namespace = businessNamespace(actor);
        namespaces.lock(namespace);
        byte[] digest = digest(invitation.token());
        long tenant = invitations.eligibleTenant(digest, actor, System.currentTimeMillis())
                .orElseThrow(ResourceNotFoundException::new);
        if (!invitations.consume(digest)) {
            throw new ResourceNotFoundException();
        }
        tenants.insertMember(namespace, tenant, actor.userId());
        return tenant;
    }

    private long businessNamespace(AccountPrincipal actor) {
        if (actor.bizId() == null) {
            throw new AccessDeniedException("Business account required");
        }
        return directory.findNamespace(actor.userId())
                .orElseThrow(ResourceNotFoundException::new);
    }

    private static byte[] digest(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            throw new ResourceNotFoundException();
        }
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
