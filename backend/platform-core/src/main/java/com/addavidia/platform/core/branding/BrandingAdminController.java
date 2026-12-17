package com.addavidia.platform.core.branding;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/domains/{id}/branding")
@PreAuthorize("hasRole('GLOBAL_ADMIN') and principal.bizId() == null")
class BrandingAdminController {
    private final BrandingJobs jobs;

    BrandingAdminController(BrandingJobs jobs) {
        this.jobs = jobs;
    }

    @GetMapping
    public BrandingJobs.Status status(@PathVariable long id) {
        return jobs.status(id);
    }

    @GetMapping("/preview")
    public BrandingJob.Preview preview(@PathVariable long id) {
        return jobs.preview(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void generate(@PathVariable long id) {
        jobs.start(id);
    }
}
