package com.hackerrank.challenge.repository;

import com.hackerrank.challenge.domain.Seller;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface SellerRepository extends JpaRepository<Seller, UUID> {

  /** Used by the volume seeder to stay idempotent across restarts. */
  Optional<Seller> findByName(String name);
}
