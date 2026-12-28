package com.hackerrank.challenge.dto;

import com.hackerrank.challenge.domain.OrderStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateOrderStatusRequest(@NotNull OrderStatus status) {
}
