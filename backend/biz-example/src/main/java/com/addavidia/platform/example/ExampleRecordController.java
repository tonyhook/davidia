package com.addavidia.platform.example;

import java.util.List;

import com.addavidia.platform.core.auth.TenantScope;
import com.addavidia.platform.core.plugin.RequirePermission;
import com.addavidia.platform.core.plugin.TenantRestController;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

@TenantRestController
class ExampleRecordController {
    private final ExampleRecordRepository repository;

    ExampleRecordController(ExampleRecordRepository repository) {
        this.repository = repository;
    }

    record Create(String title, String artist) {
    }

    @GetMapping("/records")
    @RequirePermission("example:record:read")
    List<ExampleRecordRepository.Track> records(TenantScope scope) {
        return repository.records(scope);
    }

    @PostMapping("/records")
    @ResponseStatus(HttpStatus.CREATED)
    @RequirePermission("example:record:create")
    ExampleRecordRepository.Track create(TenantScope scope, @RequestBody Create input) {
        return repository.create(scope, field(input.title()), field(input.artist()));
    }

    @DeleteMapping("/records/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @RequirePermission("example:record:delete")
    void delete(TenantScope scope, @PathVariable long id) {
        if (!repository.delete(scope, id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/report")
    @RequirePermission("example:report:read")
    List<ExampleRecordRepository.ArtistCount> report(TenantScope scope) {
        return repository.report(scope);
    }

    private static String field(String value) {
        if (value == null || value.isBlank() || value.length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return value.strip();
    }
}
