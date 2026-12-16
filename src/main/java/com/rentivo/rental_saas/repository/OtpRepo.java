package com.rentivo.rental_saas.repository;

import com.rentivo.rental_saas.common.messaging.event.OtpEventType;
import com.rentivo.rental_saas.entity.Otps;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OtpRepo extends JpaRepository<Otps, Long> {
    Optional<Otps> findTopByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<Otps> findTopByUserIdAndEventTypeOrderByCreatedAtDesc(
            Long userId,
            OtpEventType eventType
    );

    void deleteByUserId(Long userId);
}
