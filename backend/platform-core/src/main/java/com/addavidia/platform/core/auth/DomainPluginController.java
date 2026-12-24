package com.addavidia.platform.core.auth;

import java.util.List;

import com.addavidia.platform.core.auth.DomainPluginService.Plugin;
import com.addavidia.platform.core.biz.BusinessPluginRepository.Binding;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/domains/{bizId}/plugins")
@PreAuthorize("hasRole('GLOBAL_ADMIN') and principal.bizId() == null")
class DomainPluginController {
    private final DomainPluginService service;

    DomainPluginController(DomainPluginService service) {
        this.service = service;
    }

    @GetMapping
    public List<Plugin> list(@PathVariable long bizId) {
        return service.list(bizId);
    }

    @PutMapping
    public Binding save(
            @PathVariable long bizId,
            @RequestBody Binding binding) {
        return service.save(bizId, binding);
    }
}
