package com.hackerrank.challenge.mapper;

import com.hackerrank.challenge.domain.Order;
import com.hackerrank.challenge.domain.OrderItem;
import com.hackerrank.challenge.dto.OrderDetailResponse;
import com.hackerrank.challenge.dto.OrderItemResponse;
import com.hackerrank.challenge.dto.OrderSummaryResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.math.BigDecimal;
import java.util.List;

@Mapper(componentModel = "spring", unmappedTargetPolicy = org.mapstruct.ReportingPolicy.ERROR)
public interface OrderMapper {

  @Mapping(target = "buyerName", source = "buyer.fullName")
  @Mapping(target = "buyerEmail", source = "buyer.email")
  @Mapping(target = "totalArs", source = "items", qualifiedByName = "totalArs")
  @Mapping(target = "itemCount", source = "items", qualifiedByName = "itemCount")
  @Mapping(target = "hasOpenQuestions", ignore = true)
  OrderSummaryResponse toSummary(Order order);

  @Mapping(target = "buyerName", source = "buyer.fullName")
  @Mapping(target = "buyerEmail", source = "buyer.email")
  @Mapping(target = "totalArs", source = "items", qualifiedByName = "totalArs")
  @Mapping(target = "items", source = "items")
  OrderDetailResponse toDetail(Order order);

  @Mapping(target = "productTitle", source = "product.title")
  OrderItemResponse toItem(OrderItem item);

  List<OrderItemResponse> toItems(List<OrderItem> items);

  @Named("totalArs")
  default BigDecimal totalArs(List<OrderItem> items) {
    return items.stream()
        .map(item -> item.getUnitPriceArs().multiply(BigDecimal.valueOf(item.getQuantity())))
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  @Named("itemCount")
  default int itemCount(List<OrderItem> items) {
    return items.size();
  }
}
