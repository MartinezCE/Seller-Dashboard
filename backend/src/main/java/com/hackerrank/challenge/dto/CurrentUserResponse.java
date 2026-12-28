package com.hackerrank.challenge.dto;

import java.util.UUID;

public record CurrentUserResponse(UUID id, String email, String role, UUID sellerId) {
}
