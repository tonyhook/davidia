package cc.tonyhook.davidia.core.tenant;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invitations")
@PreAuthorize("principal.bizId() != null")
class InvitationAcceptanceController {
    record InvitationToken(String token) {
        @Override
        public String toString() {
            return "InvitationToken[redacted]";
        }
    }

    private final Invitations invitations;

    InvitationAcceptanceController(Invitations invitations) {
        this.invitations = invitations;
    }

    @PostMapping("/preview")
    Invitations.Item preview(
            @AuthenticationPrincipal(expression = "userId") long userId,
            @RequestBody InvitationToken input) {
        return invitations.preview(userId, input.token());
    }

    @PostMapping("/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accept(
            @AuthenticationPrincipal(expression = "userId") long userId,
            @RequestBody InvitationToken input) {
        invitations.accept(userId, input.token());
    }
}
