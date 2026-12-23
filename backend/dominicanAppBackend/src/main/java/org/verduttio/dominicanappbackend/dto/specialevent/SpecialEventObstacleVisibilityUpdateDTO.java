package org.verduttio.dominicanappbackend.dto.specialevent;

import jakarta.validation.constraints.NotNull;

public record SpecialEventObstacleVisibilityUpdateDTO(
        @NotNull Long specialEventId
) {}