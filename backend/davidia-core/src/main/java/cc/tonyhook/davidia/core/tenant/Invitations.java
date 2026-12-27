package cc.tonyhook.davidia.core.tenant;

import static cc.tonyhook.davidia.core.error.InvalidInputException.require;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import cc.tonyhook.davidia.core.error.ResourceConflictException;
import cc.tonyhook.davidia.core.tenant.InvitationRepository.Invitation;
import cc.tonyhook.davidia.core.tenant.InvitationRepository.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Invitations {
    record CreateInvitation(Set<Long> roleIds, Boolean administrator, Boolean approval) {
    }

    record Link(String token, long expiresAt) {
        @Override
        public String toString() {
            return "Link[expiresAt=" + expiresAt + "]";
        }
    }

    record Item(Invitation invitation, List<Role> roles, String status, boolean review) {
    }

    record Inbox(boolean administrator, List<Role> roles, List<Item> items) {
    }

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration VALIDITY = Duration.ofDays(7);
    private final InvitationRepository repository;
    private final TenantRepository tenants;
    private final Workspaces workspaces;

    Invitations(
            InvitationRepository repository,
            TenantRepository tenants,
            Workspaces workspaces) {
        this.repository = repository;
        this.tenants = tenants;
        this.workspaces = workspaces;
    }

    @Transactional(readOnly = true)
    public Inbox list(Workspaces.Scope scope, long userId) {
        check(scope, userId);
        long tenant = scope.tenantId();
        long member = scope.memberId();
        boolean admin = repository.administrator(tenant, member);

        var invitations = repository.list(tenant, member, admin);
        var presets = repository.roles(invitations.stream().map(Invitation::id).toList());
        var items = invitations.stream().map(invite -> {
            var roles = presets.getOrDefault(invite.id(), List.of());
            String status = status(invite, roles);
            boolean review = status.equals("PENDING") && reviewer(invite, roles, member, admin);
            return new Item(invite, roles, status, review);
        }).filter(item -> item.invitation().issuerId() == member || item.review()).toList();

        return new Inbox(admin, repository.choices(tenant, member, admin), items);
    }

    @Transactional
    public Link issue(Workspaces.Scope scope, long userId, CreateInvitation input) {
        tenants.lockEnabled(scope.tenantId());
        check(scope, userId);
        require(input.roleIds() != null && input.administrator() != null
                && input.approval() != null);
        if (!covers(scope.tenantId(),
                scope.memberId(),
                input.administrator(),
                input.roleIds())) {
            throw new AccessDeniedException("Cannot delegate these roles");
        }

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        long expiresAt = System.currentTimeMillis() + VALIDITY.toMillis();
        repository.insert(scope, input, digest(token), expiresAt);

        return new Link(token, expiresAt);
    }

    @Transactional(readOnly = true)
    public Item preview(long userId, String token) {
        var invite = repository.find(digest(token), false);
        var roles = open(invite);
        repository.recipientNamespace(invite.tenantId(), userId, false);

        return new Item(invite, roles, "OPEN", false);
    }

    @Transactional
    public void accept(long userId, String token) {
        var invite = repository.find(digest(token), true);
        var roles = open(invite);
        long namespace = repository.recipientNamespace(invite.tenantId(), userId, true);

        if (invite.approval()) {
            repository.resolve(invite,
                    userId,
                    issuerEligible(invite, roles) ? "PENDING" : "TRANSFERRED");
            return;
        }

        join(invite, userId, namespace, roles);
    }

    @Transactional
    public void decide(Workspaces.Scope scope, long userId, long id, boolean approve) {
        long tenant = scope.tenantId();
        tenants.lockEnabled(tenant);
        check(scope, userId);
        var invite = repository.pending(tenant, id);
        var roles = repository.roles(id);
        if (!status(invite, roles).equals("PENDING")) {
            throw new ResourceConflictException();
        }

        boolean admin = repository.administrator(tenant, scope.memberId());
        if (!reviewer(invite, roles, scope.memberId(), admin)) {
            throw new AccessDeniedException("Invitation reviewer required");
        }
        if (!approve) {
            repository.resolve(invite, invite.recipientId(), "REJECTED");
            return;
        }

        long namespace = repository.recipientNamespace(tenant, invite.recipientId(), true);
        join(invite, invite.recipientId(), namespace, roles);
    }

    private void join(Invitation invite, long userId, long namespace, List<Role> roles) {
        repository.resolve(invite, userId, "JOINED");
        long member = tenants.insertMember(namespace, invite.tenantId(), userId);
        if (invite.administrator()) {
            tenants.grantRole(member, TenantPlatformRole.TENANT_ADMIN);
        }

        repository.grant(invite.tenantId(), member, roles);
    }

    private void check(Workspaces.Scope scope, long userId) {
        if (!workspaces.requireScope(userId, scope.tenantId()).equals(scope)) {
            throw new AccessDeniedException("Stale workspace");
        }
    }

    private boolean reviewer(Invitation invite, List<Role> roles, long member, boolean admin) {
        if (invite.state().equals("TRANSFERRED") || !issuerEligible(invite, roles)) {
            return admin;
        }

        return invite.issuerId() == member;
    }

    private boolean issuerEligible(Invitation invite, List<Role> roles) {
        var ids = roles.stream().map(Role::id).collect(Collectors.toSet());
        return repository.active(invite.tenantId(), invite.issuerId())
                && covers(invite.tenantId(), invite.issuerId(), invite.administrator(), ids);
    }

    private boolean covers(long tenant, long member, boolean administrator, Set<Long> ids) {
        boolean admin = repository.administrator(tenant, member);
        if (administrator && !admin) {
            return false;
        }

        return repository.choices(tenant, member, admin)
                .stream()
                .map(Role::id)
                .collect(Collectors.toSet())
                .containsAll(ids);
    }

    private List<Role> open(Invitation invite) {
        var roles = repository.roles(invite.id());
        if (!status(invite, roles).equals("OPEN")) {
            throw new ResourceConflictException();
        }

        return roles;
    }

    private String status(Invitation invite, List<Role> roles) {
        if (invite.state().equals("JOINED") || invite.state().equals("REJECTED")) {
            return invite.state();
        }
        if (invite.expiresAt() <= System.currentTimeMillis()) {
            return "EXPIRED";
        }
        if (roles.stream().anyMatch(role -> role.name() == null)) {
            return "INVALID";
        }

        return invite.state().equals("TRANSFERRED") ? "PENDING" : invite.state();
    }

    private String digest(String token) {
        require(token != null && token.matches("[A-Za-z0-9_-]{43}"));

        try {
            var sha = java.security.MessageDigest.getInstance("SHA-256");
            return HexFormat.of()
                    .formatHex(sha.digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
