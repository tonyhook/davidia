package com.addavidia.platform.core.biz;

import java.util.List;

import com.addavidia.platform.core.biz.BusinessDomain.Create;
import com.addavidia.platform.core.biz.BusinessDomain.Edit;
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

    BusinessDomainController(BusinessDomainService service) {
        this.service = service;
    }

    @GetMapping
    public List<BusinessDomain> domains() {
        return service.list();
    }

    @GetMapping("/{id}")
    public BusinessDomain domain(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BusinessDomain create(@RequestBody Create input) {
        return service.create(input);
    }

    @PutMapping("/{id}")
    public BusinessDomain update(@PathVariable long id, @RequestBody Edit input) {
        return service.update(id, input);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ProblemDetail duplicate() {
        return ProblemDetail.forStatus(HttpStatus.CONFLICT);
    }
}
