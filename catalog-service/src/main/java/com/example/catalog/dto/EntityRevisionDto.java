package com.example.catalog.dto;

import java.time.Instant;
import java.util.Map;

public record EntityRevisionDto(
        int revisionNumber,
        String revisionType,
        Instant revisionTimestamp,
        String author,
        Map<String, Object> entityState
) {
}