package de.dread.quotes;

import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record QuoteBody(@NotNull UUID bookId, @NotBlank @Size(max = 5000) String text,
        @NotBlank @Size(max = 4000) String anchor, @Positive Integer page,
        @DecimalMin("0.0") @DecimalMax("1.0") Double percentage, @Size(max = 1000) String note) {
}
