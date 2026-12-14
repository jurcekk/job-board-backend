package com.jobboard.talent;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Companies invite candidates (/talent/..., /companies/me/...); candidates answer (/users/me/...). */
@RestController
@RequestMapping("/api/v1")
public class InvitationController {

    private final InvitationService invitationService;

    public InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    @PostMapping("/talent/{publicId}/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public SentInvitationResponse invite(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID publicId,
                                         @Valid @RequestBody InviteRequest request) {
        return invitationService.invite(accountId(jwt), publicId, request);
    }

    @GetMapping("/companies/me/invitations")
    public List<SentInvitationResponse> listSent(@AuthenticationPrincipal Jwt jwt) {
        return invitationService.listSent(accountId(jwt));
    }

    @GetMapping("/users/me/invitations")
    public List<MyInvitationResponse> listMine(@AuthenticationPrincipal Jwt jwt) {
        return invitationService.listMine(accountId(jwt));
    }

    @PostMapping("/users/me/invitations/{id}/decline")
    public MyInvitationResponse decline(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return invitationService.decline(accountId(jwt), id);
    }

    private static Long accountId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
