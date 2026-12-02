package de.dread.stats;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import de.dread.DreadConfig;

@ApplicationScoped
public class ReadingActivityRecorder {

    static final Duration MIN_SECONDS_PER_PAGE = Duration.ofSeconds(15);
    static final Duration MAX_ACTIVE_PER_WRITE = Duration.ofMinutes(10);

    private final ReadingActivity.Repo activities;
    private final DreadConfig config;

    ReadingActivityRecorder(ReadingActivity.Repo activities, DreadConfig config) {
        this.activities = activities;
        this.config = config;
    }

    @Transactional
    public void record(UUID userId, UUID bookId, Integer previousPage, Instant previousAt, Integer page, Instant at) {
        if (previousPage == null || page == null || page <= previousPage) {
            return;
        }
        int pages = page - previousPage;
        Duration elapsed = Duration.between(previousAt, at);
        if (elapsed.compareTo(MIN_SECONDS_PER_PAGE.multipliedBy(pages)) < 0) {
            return;
        }
        int seconds = elapsed.compareTo(MAX_ACTIVE_PER_WRITE) > 0 ? (int) MAX_ACTIVE_PER_WRITE.toSeconds()
                : (int) elapsed.toSeconds();
        LocalDate day = LocalDate.ofInstant(at, config.timezone());
        ReadingActivity activity = activities.find(userId, bookId, day).orElseGet(() -> {
            var created = new ReadingActivity();
            created.userId = userId;
            created.bookId = bookId;
            created.day = day;
            activities.persist(created);
            return created;
        });
        activity.pages += pages;
        activity.seconds += seconds;
    }
}
