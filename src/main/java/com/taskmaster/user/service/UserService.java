package com.taskmaster.user.service;

import com.taskmaster.common.config.CacheConfig;
import com.taskmaster.common.exception.ResourceNotFoundException;
import com.taskmaster.user.domain.User;
import com.taskmaster.user.dto.UpdateProfileRequest;
import com.taskmaster.user.dto.UserResponse;
import com.taskmaster.user.mapper.UserMapper;
import com.taskmaster.user.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Transactional(readOnly = true)
    @Cacheable(value = CacheConfig.USER_PROFILES, key = "#userId")
    public UserResponse getProfile(UUID userId) {
        return userMapper.toResponse(getUserOrThrow(userId));
    }

    @CacheEvict(value = CacheConfig.USER_PROFILES, key = "#userId")
    public UserResponse updateProfile(UUID userId, UpdateProfileRequest request) {
        User user = getUserOrThrow(userId);
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName());
        }
        if (request.avatarUrl() != null) {
            user.setAvatarUrl(request.avatarUrl());
        }
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public UserResponse getById(UUID userId) {
        return userMapper.toResponse(getUserOrThrow(userId));
    }

    private User getUserOrThrow(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }
}
