package com.taskmaster.team.controller;

import com.taskmaster.security.UserPrincipal;
import com.taskmaster.team.dto.TeamResponse;
import com.taskmaster.team.service.TeamService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/invitations")
@RequiredArgsConstructor
public class InvitationController {

    private final TeamService teamService;

    @PostMapping("/{token}/accept")
    public TeamResponse accept(@AuthenticationPrincipal UserPrincipal principal, @PathVariable String token) {
        return teamService.acceptInvitation(token, principal.getId());
    }

    @PostMapping("/{token}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decline(@PathVariable String token) {
        teamService.declineInvitation(token);
    }
}
