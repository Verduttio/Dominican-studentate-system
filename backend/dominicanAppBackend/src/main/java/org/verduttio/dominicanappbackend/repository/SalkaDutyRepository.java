package org.verduttio.dominicanappbackend.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.verduttio.dominicanappbackend.domain.SalkaDuty;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SalkaDutyRepository extends JpaRepository<SalkaDuty, Long> {

    List<SalkaDuty> findAllByDateBetweenOrderByDateAscPoraAsc(
            LocalDate startDate,
            LocalDate endDate
    );

    Optional<SalkaDuty> findByDateAndPora(LocalDate date, Integer pora);

    boolean existsByDateAndPora(LocalDate date, Integer pora);
}