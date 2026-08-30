package com.taskmaster.team.mapper;

import com.taskmaster.team.domain.Team;
import com.taskmaster.team.domain.TeamInvitation;
import com.taskmaster.team.domain.TeamMembership;
import com.taskmaster.team.dto.InvitationResponse;
import com.taskmaster.team.dto.TeamMemberResponse;
import com.taskmaster.team.dto.TeamResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface TeamMapper {

    @Mapping(target = "createdBy", source = "createdBy.id")
    TeamResponse toResponse(Team team);

    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "fullName", source = "user.fullName")
    @Mapping(target = "email", source = "user.email")
    TeamMemberResponse toMemberResponse(TeamMembership membership);

    @Mapping(target = "teamId", source = "team.id")
    InvitationResponse toInvitationResponse(TeamInvitation invitation);
}
