package de.dread.books;

import java.time.Instant;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonInclude;

public record ProgressView(@NotBlank @Size(max = 4000) String locator,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double percentage, @NotNull Instant updatedAt,
        @Size(max = 100) String device, @Positive @Max(MAX_PAGES) Integer page,
        @Positive @Max(MAX_PAGES) Integer totalPages, @JsonInclude(JsonInclude.Include.NON_NULL) Boolean jumped) {

    static final int MAX_PAGES = 100_000;

    static ProgressView of(ReadingProgress progress) {
        return new ProgressView(progress.locator, progress.percentage, progress.updatedAt, progress.device,
                progress.page, progress.totalPages, null);
    }

    ReadingProgress toEntity() {
        var progress = new ReadingProgress();
        progress.locator = locator;
        progress.percentage = percentage;
        progress.updatedAt = updatedAt;
        progress.device = device;
        progress.page = page;
        progress.totalPages = totalPages;
        return progress;
    }
}
