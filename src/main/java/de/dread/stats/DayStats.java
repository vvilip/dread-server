package de.dread.stats;

import java.time.LocalDate;

public record DayStats(LocalDate date, long pages, long seconds) {
}
