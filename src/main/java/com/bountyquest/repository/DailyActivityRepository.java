// DailyActivityRepository.java
package com.bountyquest.repository;

import com.bountyquest.entity.DailyActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyActivityRepository extends JpaRepository<DailyActivity, Long> {
    Optional<DailyActivity> findByUserIdAndActivityDate(Long userId, LocalDate activityDate);

    List<DailyActivity> findByUserIdAndActivityDateBetweenOrderByActivityDateAsc(
            Long userId, LocalDate startDate, LocalDate endDate
    );

    List<DailyActivity> findTop14ByUserIdOrderByActivityDateDesc(Long userId);
}