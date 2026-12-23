package ru.tpu.oko.catalog.repo;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface WidgetSettingsRepository extends JpaRepository<WidgetSettings, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from WidgetSettings s where s.productId = :productId")
    Optional<WidgetSettings> findForUpdate(@Param("productId") long productId);
}
