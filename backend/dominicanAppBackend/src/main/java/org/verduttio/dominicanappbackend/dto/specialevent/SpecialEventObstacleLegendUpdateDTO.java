package org.verduttio.dominicanappbackend.dto.specialevent;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SpecialEventObstacleLegendUpdateDTO(
        @NotNull
        @Size(max = 255)
        String legend
) {}