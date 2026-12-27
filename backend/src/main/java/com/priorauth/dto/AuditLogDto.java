package com.priorauth.dto;

import java.time.OffsetDateTime;

public record AuditLogDto(
        Long id,
        String actorUsername,
        String actorRole,
        String action,
        String details,
        OffsetDateTime createdAt
) {}
