package de.dread.stats;

import java.time.LocalDate;
import java.util.List;

public record StatsView(LocalDate from, LocalDate to, long pagesRead, long secondsRead, long booksFinished,
        StatsTotals totals, List<DayStats> days, List<BookStats> books) {
}
