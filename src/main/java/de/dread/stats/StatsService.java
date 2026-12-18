package de.dread.stats;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.Response.Status;

import de.dread.DreadConfig;
import de.dread.books.Book;
import de.dread.books.BookService;
import de.dread.books.BookStatus;
import de.dread.books.ShelfEntry;
import de.dread.common.ApiErrors;

@ApplicationScoped
public class StatsService {

    static final int DEFAULT_DAYS = 365;
    static final int MAX_YEARS = 3;

    private final ReadingActivity.Repo activities;
    private final BookService books;
    private final DreadConfig config;

    StatsService(ReadingActivity.Repo activities, BookService books, DreadConfig config) {
        this.activities = activities;
        this.books = books;
        this.config = config;
    }

    @Transactional
    public StatsView stats(UUID userId, LocalDate requestedFrom, LocalDate requestedTo) {
        ZoneId zone = config.timezone();
        LocalDate to = requestedTo != null ? requestedTo : LocalDate.now(zone);
        LocalDate from = requestedFrom != null ? requestedFrom : to.minusDays(DEFAULT_DAYS - 1L);
        if (from.isAfter(to) || from.isBefore(to.minusYears(MAX_YEARS))) {
            throw ApiErrors.of(Status.BAD_REQUEST, "invalid range: from must not be after to, at most 3 years");
        }

        List<ReadingActivity> range = activities.inRange(userId, from, to);
        List<ShelfEntry> library = books.shelf(userId);
        Map<UUID, ShelfEntry> byId = library.stream()
                .collect(Collectors.toMap(entry -> entry.book().id, Function.identity()));

        Map<UUID, long[]> perBook = new TreeMap<>();
        for (ReadingActivity activity : range) {
            if (activity.bookId != null && byId.containsKey(activity.bookId)) {
                add(perBook.computeIfAbsent(activity.bookId, id -> new long[2]), activity);
            }
        }

        List<DayStats> days = perDay(range);
        List<BookStats> bookStats = perBook.entrySet().stream()
                .map(entry -> bookStats(byId.get(entry.getKey()), entry.getValue()))
                .sorted(Comparator.comparingLong(BookStats::pages).reversed()).toList();

        Instant rangeStart = from.atStartOfDay(zone).toInstant();
        Instant rangeEnd = to.plusDays(1).atStartOfDay(zone).toInstant();
        long finished = library.stream().map(entry -> entry.state().finishedTime()).filter(Objects::nonNull)
                .filter(at -> !at.isBefore(rangeStart) && at.isBefore(rangeEnd)).count();

        StatsTotals totals = new StatsTotals(library.size(), count(library, BookStatus.PLANNED),
                count(library, BookStatus.READING), count(library, BookStatus.DONE), activities.totalPages(userId));

        return new StatsView(from, to, days.stream().mapToLong(DayStats::pages).sum(),
                days.stream().mapToLong(DayStats::seconds).sum(), finished, totals, days, bookStats);
    }

    @Transactional
    public ActivityView activity(UUID userId) {
        LocalDate to = LocalDate.now(config.timezone());
        LocalDate from = to.minusDays(DEFAULT_DAYS - 1L);
        return new ActivityView(from, to, perDay(activities.inRange(userId, from, to)));
    }

    private static List<DayStats> perDay(List<ReadingActivity> range) {
        Map<LocalDate, long[]> perDay = new TreeMap<>();
        range.forEach(activity -> add(perDay.computeIfAbsent(activity.day, day -> new long[2]), activity));
        return perDay.entrySet().stream().filter(entry -> entry.getValue()[0] > 0)
                .map(entry -> new DayStats(entry.getKey(), entry.getValue()[0], entry.getValue()[1])).toList();
    }

    private static void add(long[] sums, ReadingActivity activity) {
        sums[0] += activity.pages;
        sums[1] += activity.seconds;
    }

    private static BookStats bookStats(ShelfEntry entry, long[] sums) {
        Double pagesPerHour = sums[1] > 0 ? Math.round(sums[0] * 36000.0 / sums[1]) / 10.0 : null;
        Book book = entry.book();
        return new BookStats(book.id, book.title, book.author, entry.state().shelfStatus(),
                entry.state().finishedTime(), sums[0], sums[1], pagesPerHour);
    }

    private static long count(List<ShelfEntry> library, BookStatus status) {
        return library.stream().filter(entry -> entry.state().shelfStatus() == status).count();
    }
}
