package com.addavidia.platform.core.biz;

import java.util.List;

import com.addavidia.platform.core.biz.BusinessDomain.Create;
import com.addavidia.platform.core.biz.BusinessDomain.Edit;
import com.addavidia.platform.core.branding.BrandingRequested;
import com.addavidia.platform.core.entry.EntryRepository;
import com.addavidia.platform.core.entry.EntryResolver;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.StaleVersionException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class BusinessDomainService {
    private static final int MAX_NAME_LENGTH = 128;
    private static final int MAX_DESCRIPTION_LENGTH = 512;
    private static final int MAX_HOST_LENGTH = 253;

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
    public BusinessDomain create(Create input) {
        require(input.code() != null && input.code().matches("[a-z][a-z0-9-]{0,47}"));

        String host = host(input.host());
        long id = domains
                .insert(input.code(), name(input.name()), description(input.description()));
        bootstrap.create(id, host, input.username(), input.password());

        events.publishEvent(new BrandingRequested(id));
        return get(id);
    }

    @Transactional
    public BusinessDomain update(long id, Edit input) {
        require(input.enabled() != null && input.version() != null);
        String name = name(input.name());
        String description = description(input.description());

        String host = host(input.host());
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

    private String host(String value) {
        require(value != null);
        String host = EntryResolver.normalize(value.strip());
        require(!host.isEmpty() && host.length() <= MAX_HOST_LENGTH
                && !resolver.isCoreHost(host));

        for (String label : host.split("[.]", -1)) {
            require(label.matches("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"));
        }
        return host;
    }

    private static String description(String value) {
        require(value == null || value.length() <= MAX_DESCRIPTION_LENGTH);
        return value == null ? "" : value.strip();
    }

    private static void require(boolean valid) {
        if (!valid) {
            throw new InvalidInputException();
        }
    }
}
