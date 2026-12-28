package com.hackerrank.challenge.repository;

import com.hackerrank.challenge.domain.Notification;
import com.hackerrank.challenge.domain.NotificationStatus;
import com.hackerrank.challenge.dto.PriorityLevel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

  Optional<Notification> findByQuestionIdAndChannelAndLevel(UUID questionId, String channel,
      PriorityLevel level);

  List<Notification> findByQuestionId(UUID questionId);

  /**
   * Failed deliveries still under the attempt cap; retried by the scheduled job.
   */
  @Query("""
      SELECT n FROM Notification n
      WHERE n.status = com.hackerrank.challenge.domain.NotificationStatus.FAILED
        AND n.attempts < :maxAttempts
      """)
  List<Notification> findRetryable(@Param("maxAttempts") int maxAttempts);
}
