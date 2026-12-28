package cc.tonyhook.davidia.core.client;

import java.util.List;

import cc.tonyhook.davidia.core.client.ClientEntries.CreateEntry;
import cc.tonyhook.davidia.core.client.ClientEntries.EditEntry;
import cc.tonyhook.davidia.core.client.ClientEntries.Entry;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/client-entries")
@PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null and #bizId == principal.bizId()")
class ClientEntryController {
    private final ClientEntries entries;

    ClientEntryController(ClientEntries entries) {
        this.entries = entries;
    }

    @GetMapping
    List<Entry> list(@AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return entries.list(bizId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Entry create(
            @RequestBody CreateEntry input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return entries.create(bizId, input);
    }

    @PutMapping("/{id}")
    Entry update(
            @PathVariable long id,
            @RequestBody EditEntry input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return entries.update(bizId, id, input);
    }
}
