package org.verduttio.dominicanappbackend.dto.salka;

import java.time.LocalDate;

public record SalkaSemesterDatesDTO(
        LocalDate startDate,
        LocalDate endDate
) {}