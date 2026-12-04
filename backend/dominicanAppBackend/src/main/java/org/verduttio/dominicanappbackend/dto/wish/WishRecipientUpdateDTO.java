package org.verduttio.dominicanappbackend.dto.wish;

import jakarta.validation.constraints.NotBlank;

public record WishRecipientUpdateDTO(
        @NotBlank String recipient
) {}