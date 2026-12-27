package com.priorauth.dto;

import com.priorauth.domain.UserRole;

public record AuthUserResponse(
        Long id,
        String username,
        String fullName,
        UserRole role
) {}
