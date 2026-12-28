package com.hackerrank.challenge.config;

import com.hackerrank.challenge.repository.AppUserRepository;
import com.hackerrank.challenge.repository.OrderRepository;
import com.hackerrank.challenge.repository.SellerRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The volume seed (200k orders) is opt-in via SEED_VOLUME_ENABLED and must
 * stay off by default: the default context only holds the demo dataset.
 */
@SpringBootTest
class VolumeDataSeederTest {

  @Autowired
  private OrderRepository orderRepository;

  @Autowired
  private SellerRepository sellerRepository;

  @Autowired
  private AppUserRepository appUserRepository;

  @Test
  void volumeSeedIsDisabledByDefault() {
    assertThat(sellerRepository.findByName("VolumeSeller")).isEmpty();
    // Only the demo seed is present: 3 main sellers x 80 orders, plus 15
    // revenue-variation showcase orders (5 + 4 + 4 + 2) from
    // DevDataSeeder#seedRevenueVariationShowcase.
    assertThat(orderRepository.count()).isEqualTo(255);
  }

  @Test
  void volumeSellerLoginUserIsNotCreatedWhenSeedIsDisabled() {
    assertThat(appUserRepository.findByEmail(VolumeDataSeeder.VOLUME_SELLER_LOGIN_EMAIL)).isEmpty();
  }
}
