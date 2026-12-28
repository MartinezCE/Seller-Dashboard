package com.hackerrank.challenge.dto;

public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
}
