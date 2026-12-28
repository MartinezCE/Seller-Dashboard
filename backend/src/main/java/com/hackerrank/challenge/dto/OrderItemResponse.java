package com.hackerrank.challenge.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemResponse(
    UUID id,
    UUID productId,
    String productTitle,
    int quantity,
    BigDecimal unitPriceArs) {
}
