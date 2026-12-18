package de.dread.stats;

import java.time.LocalDate;
import java.util.List;

public record ActivityView(LocalDate from, LocalDate to, List<DayStats> days) {
}
