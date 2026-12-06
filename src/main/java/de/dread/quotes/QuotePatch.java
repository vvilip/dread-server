package de.dread.quotes;

import jakarta.validation.constraints.Size;

public record QuotePatch(@Size(max = 1000) String note) {
}
