package com.addavidia.platform.core.auth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.addavidia.platform.core.biz.BusinessPluginRepository.Binding;
import com.addavidia.platform.core.biz.BusinessPluginRepository;
import com.addavidia.platform.core.entry.NamespaceRepository;
import com.addavidia.platform.core.error.InvalidInputException;
import com.addavidia.platform.core.error.ResourceNotFoundException;
import com.addavidia.platform.core.plugin.PluginRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class DomainPluginService {
    private final NamespaceRepository namespaces;
    private final BusinessPluginRepository bindings;
    private final PluginRegistry plugins;

    DomainPluginService(
            NamespaceRepository namespaces,
            BusinessPluginRepository bindings,
            PluginRegistry plugins) {
        this.namespaces = namespaces;
        this.bindings = bindings;
        this.plugins = plugins;
    }

    record Plugin(String name, Binding binding, boolean installed) {
    }

    List<Plugin> list(long bizId) {
        primaryNamespace(bizId);
        var result = new ArrayList<Plugin>();
        for (var binding : bindings.list(bizId)) {
            var plugin = plugins.installed().get(binding.pluginSlug());
            result.add(new Plugin(
                    plugin == null ? binding.pluginSlug() : plugin.name(),
                    binding,
                    plugin != null));
        }
        for (var plugin : plugins.installed().values()) {
            if (result.stream()
                    .noneMatch(item -> item.binding().pluginSlug().equals(plugin.slug()))) {
                result.add(
                        new Plugin(
                                plugin.name(),
                                new Binding(plugin.slug(), false, 0, null),
                                true));
            }
        }
        result.sort(Comparator.comparingInt((Plugin p) -> p.binding().displayOrder())
                .thenComparing(p -> p.binding().pluginSlug()));
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Binding save(long bizId, Binding input) {
        namespaces.lock(primaryNamespace(bizId));
        if (input.displayOrder() < 0 || input.pluginSlug() == null
                || (!plugins.installed().containsKey(input.pluginSlug())
                        && (input.enabled() || bindings.list(bizId)
                                .stream()
                                .noneMatch(b -> b.pluginSlug().equals(input.pluginSlug()))))) {
            throw new InvalidInputException();
        }
        return bindings.save(bizId, input);
    }

    private long primaryNamespace(long bizId) {
        return namespaces.findPrimary(bizId).orElseThrow(ResourceNotFoundException::new);
    }
}
