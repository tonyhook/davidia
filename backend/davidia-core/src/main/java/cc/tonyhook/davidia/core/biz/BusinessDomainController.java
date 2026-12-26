package cc.tonyhook.davidia.core.biz;

import java.util.Comparator;
import java.util.List;

import cc.tonyhook.davidia.core.biz.BusinessDomain.CreateBusinessDomain;
import cc.tonyhook.davidia.core.biz.BusinessDomain.EditBusinessDomain;
import cc.tonyhook.davidia.core.plugin.PluginDescriptor;
import cc.tonyhook.davidia.core.plugin.PluginRegistry;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/domains")
@PreAuthorize("hasRole('GLOBAL_ADMIN') and principal.bizId() == null")
public class BusinessDomainController {
    private final BusinessDomainService service;
    private final PluginRegistry plugins;

    BusinessDomainController(BusinessDomainService service, PluginRegistry plugins) {
        this.service = service;
        this.plugins = plugins;
    }

    @GetMapping
    public List<BusinessDomain> domains() {
        return service.list();
    }

    @GetMapping("/{id}")
    public BusinessDomain domain(@PathVariable long id) {
        return service.get(id);
    }

    @GetMapping("/plugins")
    public List<PluginDescriptor> plugins() {
        return plugins.installed()
                .values()
                .stream()
                .sorted(Comparator.comparing(PluginDescriptor::slug))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BusinessDomain create(@RequestBody CreateBusinessDomain input) {
        return service.create(input);
    }

    @PutMapping("/{id}")
    public BusinessDomain update(@PathVariable long id, @RequestBody EditBusinessDomain input) {
        return service.update(id, input);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ProblemDetail duplicateKey() {
        return ProblemDetail.forStatus(HttpStatus.CONFLICT);
    }
}
