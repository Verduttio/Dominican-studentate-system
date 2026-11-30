package org.verduttio.dominicanappbackend.dto.salka;

import java.time.LocalDate;
import java.util.List;

public record SalkaSemesterPageDTO(
        LocalDate semesterStart,
        LocalDate semesterEnd,
        boolean canManage,
        List<Week> weeks,
        List<UserStats> statistics
) {
    public record Week(
            LocalDate startDate,
            LocalDate endDate,
            List<Brother> brothers
    ) {}

    public record Brother(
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