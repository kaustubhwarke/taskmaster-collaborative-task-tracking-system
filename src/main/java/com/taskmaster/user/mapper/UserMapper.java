package com.taskmaster.user.mapper;

import com.taskmaster.user.domain.User;
import com.taskmaster.user.dto.UserResponse;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface UserMapper {

    UserResponse toResponse(User user);
}
