package cc.tonyhook.davidia.core.client;

import java.util.List;

import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.CreateClientDeployment;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.ClientDeploymentDetails;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.EditClientDeployment;
import cc.tonyhook.davidia.core.client.ClientDeploymentManagement.ReplaceWechatAppSecret;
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
class ClientDeploymentController {
    private final ClientDeploymentService service;

    ClientDeploymentController(ClientDeploymentService service) {
        this.service = service;
    }

    @GetMapping("/clients")
    List<Client> clients(@AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.clients(bizId);
    }

    @GetMapping
    List<ClientDeploymentDetails> list(
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.list(bizId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ClientDeploymentDetails create(
            @RequestBody CreateClientDeployment input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.create(bizId, input);
    }

    @PutMapping("/{id}")
    ClientDeploymentDetails update(
            @PathVariable long id,
            @RequestBody EditClientDeployment input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.update(bizId, id, input);
    }

    @PutMapping("/{id}/secret")
    ClientDeploymentDetails replaceWechatAppSecret(
            @PathVariable long id,
            @RequestBody ReplaceWechatAppSecret input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return service.replaceWechatAppSecret(bizId, id, input);
    }
}
