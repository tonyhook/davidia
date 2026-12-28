package cc.tonyhook.davidia.core.client;

import java.util.List;

import cc.tonyhook.davidia.core.client.DeploymentManagement.CreateDeployment;
import cc.tonyhook.davidia.core.client.DeploymentManagement.Deployment;
import cc.tonyhook.davidia.core.client.DeploymentManagement.EditDeployment;
import cc.tonyhook.davidia.core.client.DeploymentManagement.ReplaceSecret;
import cc.tonyhook.davidia.core.plugin.Client;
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
@RequestMapping("/api/client-deployments")
@PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null and #bizId == principal.bizId()")
class DeploymentController {
    private final DeploymentService service;

    DeploymentController(DeploymentService service) {
        this.service = service;
    }

    @GetMapping("/clients")
    List<Client> clients(@AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.clients(bizId);
    }

    @GetMapping
    List<Deployment> list(@AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.list(bizId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Deployment create(
            @RequestBody CreateDeployment input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.create(bizId, input);
    }

    @PutMapping("/{id}")
    Deployment update(
            @PathVariable long id,
            @RequestBody EditDeployment input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.update(bizId, id, input);
    }

    @PutMapping("/{id}/secret")
    Deployment replaceSecret(
            @PathVariable long id,
            @RequestBody ReplaceSecret input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.replaceSecret(bizId, id, input);
    }
}
