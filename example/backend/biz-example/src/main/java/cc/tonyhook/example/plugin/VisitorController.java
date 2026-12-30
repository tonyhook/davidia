package cc.tonyhook.example.plugin;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import cc.tonyhook.davidia.core.crypto.SecretUnavailableException;
import cc.tonyhook.davidia.core.plugin.ClientAccess;
import cc.tonyhook.davidia.core.plugin.ClientRestController;
import cc.tonyhook.davidia.core.plugin.ManagedWechatService;
import cc.tonyhook.davidia.wechat.WechatException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

@ClientRestController
class VisitorController {
    record Login(String code) {
        @Override
        public String toString() {
            return "Login[redacted]";
        }
    }

    record Session(String token) {
        @Override
        public String toString() {
            return "Session[redacted]";
        }
    }

    record VisitRecord(long tenantId, long signedInAt) {
    }

    private final ClientAccess access;
    private final ManagedWechatService wechat;
    private final Visits visits;

    VisitorController(
            ClientAccess access,
            ManagedWechatService wechat,
            Visits visits) {
        this.access = access;
        this.wechat = wechat;
        this.visits = visits;
    }

    @GetMapping("/home")
    Map<String, String> home() {
        return Map.of("client", access.requireClientDeployment().clientSlug());
    }

    @PostMapping("/login")
    Session login(@RequestBody Login input) {
        var clientDeployment = access.requireClientDeployment();
        var wechatClient = wechat.requireWechatClient();

        try {
            var identity = wechatClient.login(input.code());
            return new Session(
                    visits.start(clientDeployment.id(), identity.openId(), Instant.now()));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        } catch (WechatException e) {
            if (e.code() != null && (e.code() == 40029 || e.code() == 40163)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
            }
            throw e;
        }
    }

    @GetMapping("/tenants")
    List<ClientAccess.Tenant> tenants(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        requireVisit(authorization);
        return access.coveredTenants();
    }

    @GetMapping("/tenants/{tenantId}/records")
    List<VisitRecord> records(
            @PathVariable long tenantId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        var visit = requireVisit(authorization);
        access.requireClientDeployment(tenantId);

        return List.of(new VisitRecord(tenantId, visit.started().toEpochMilli()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        visits.end(access.requireClientDeployment().id(), authorization, Instant.now());
    }

    private Visits.Visit requireVisit(String authorization) {
        var clientDeployment = access.requireClientDeployment();
        return visits.require(clientDeployment.id(), authorization, Instant.now());
    }

    @ExceptionHandler(Visits.InvalidSession.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    void invalidSession() {
    }

    @ExceptionHandler({SecretUnavailableException.class, WechatException.class})
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    ProblemDetail unavailable(RuntimeException error) {
        var problem = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        problem.setProperty("code",
                error instanceof SecretUnavailableException
                        ? "secretUnavailable"
                        : "wechatUnavailable");
        return problem;
    }
}
