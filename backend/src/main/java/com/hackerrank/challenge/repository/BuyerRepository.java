package com.hackerrank.challenge.repository;

import com.hackerrank.challenge.domain.Buyer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface BuyerRepository extends JpaRepository<Buyer, UUID> {
}
