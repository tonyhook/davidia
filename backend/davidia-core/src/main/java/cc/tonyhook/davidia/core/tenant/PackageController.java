package cc.tonyhook.davidia.core.tenant;

import java.util.List;
import java.util.Map;

import cc.tonyhook.davidia.core.plugin.Permission;
import cc.tonyhook.davidia.core.tenant.TenantPackages.EditPackage;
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
@RequestMapping("/api/packages")
@PreAuthorize("hasRole('BIZ_ADMIN') and principal.bizId() != null and #bizId == principal.bizId()")
class PackageController {
    private final TenantPackages packages;

    PackageController(TenantPackages packages) {
        this.packages = packages;
    }

    @GetMapping("/permissions")
    Map<String, Permission> permissions(
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return packages.catalog(bizId);
    }

    @GetMapping
    List<TenantPackages.Plan> list(@AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return packages.list(bizId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TenantPackages.Plan create(
            @RequestBody EditPackage input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return packages.create(bizId, input);
    }

    @PutMapping("/{id}")
    TenantPackages.Plan update(
            @PathVariable long id,
            @RequestBody EditPackage input,
            @AuthenticationPrincipal(expression = "bizId") Long bizId) {
        return packages.update(bizId, id, input);
    }
}
