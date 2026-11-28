package org.verduttio.dominicanappbackend.dto.salka;

import java.time.LocalDate;
import java.util.List;

public record SalkaWeeklyPageDTO(
        boolean canManage,
        List<Week> weeks
) {
    public record Week(
            LocalDate startDate,
            LocalDate endDate,
            List<Brother> brothers,
            List<Duty> duties,
            List<UserStats> statistics
    ) {}

    public record Brother(
            Long userId,
            String name,
            String surname
    ) {}

    public record Duty(
            Long id,
            LocalDate date,
            Integer pora,
            Long userId,
            String name,
            String surname
    ) {}

    public record UserStats(
            Long userId,
            String name,
            String surname,
            long count
    ) {}
}