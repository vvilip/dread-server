package de.dread.books;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonProperty;

public record BookPatch(@Size(min = 1, max = 500) String title, @Size(max = 500) String author, BookStatus status,
        @Min(0) @Max(5) Integer rating, @JsonProperty("private") Boolean privateBook) {
}
