package de.dread.books;

import java.time.Instant;

public interface ReadingState {

    BookStatus shelfStatus();

    Instant finishedTime();

    Integer furthestPageRead();

    Integer rating();

    void rate(Integer rating);

    ReadingProgress currentProgress();

    void changeStatus(BookStatus status);

    void reachPage(int page);

    void recordProgress(ReadingProgress progress);

    default boolean hasProgress() {
        return currentProgress() != null && currentProgress().updatedAt != null;
    }
}
