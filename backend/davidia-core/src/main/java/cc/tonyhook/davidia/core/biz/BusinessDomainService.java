package cc.tonyhook.davidia.core.biz;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.util.List;

import cc.tonyhook.davidia.core.biz.BusinessDomain.CreateBusinessDomain;
import cc.tonyhook.davidia.core.biz.BusinessDomain.EditBusinessDomain;
import cc.tonyhook.davidia.core.branding.BrandingRequested;
import cc.tonyhook.davidia.core.entry.EntryRepository;
import cc.tonyhook.davidia.core.entry.EntryResolver;
import cc.tonyhook.davidia.core.error.StaleVersionException;
import cc.tonyhook.davidia.core.error.ResourceNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class BusinessDomainService {
    private static final int MAX_NAME_LENGTH = 128;
    private static final int MAX_DESCRIPTION_LENGTH = 512;

    private final BusinessDomainRepository domains;
    private final EntryRepository entries;
    private final BusinessBootstrap bootstrap;
    private final EntryResolver resolver;
    private final ApplicationEventPublisher events;

    BusinessDomainService(
            BusinessDomainRepository domains,
            EntryRepository entries,
            BusinessBootstrap bootstrap,
            EntryResolver resolver,
            ApplicationEventPublisher events) {
        this.domains = domains;
        this.entries = entries;
        this.bootstrap = bootstrap;
        this.resolver = resolver;
        this.events = events;
    }

    List<BusinessDomain> list() {
        return domains.findAll();
    }

    BusinessDomain get(long id) {
        return domains.findById(id).orElseThrow(ResourceNotFoundException::new);
    }

    @Transactional
    public BusinessDomain create(CreateBusinessDomain input) {
        require(input.pluginSlug() != null && resolver.installed(input.pluginSlug()));
        String host = resolver.validateBusinessHost(input.host());

        long id = domains
                .insert(input.pluginSlug(),
                        name(input.name()),
                        description(input.description()));
        bootstrap.create(id, host, input.username(), input.password());

        events.publishEvent(new BrandingRequested(id));
        return get(id);
    }

    @Transactional
    public BusinessDomain update(long id, EditBusinessDomain input) {
        require(input.enabled() != null && input.version() != null);
        String name = name(input.name());
        String description = description(input.description());
        String host = resolver.validateBusinessHost(input.host());

        if (!domains.update(id, name, description, input.enabled(), input.version())) {
            get(id);
            throw new StaleVersionException();
        }

        entries.updateHost(id, host);

        return get(id);
    }

    private static String name(String value) {
        require(value != null && !value.isBlank() && value.length() <= MAX_NAME_LENGTH);
        return value.strip();
    }

    private static String description(String value) {
        require(value == null || value.length() <= MAX_DESCRIPTION_LENGTH);
        return value == null ? "" : value.strip();
    }
}
