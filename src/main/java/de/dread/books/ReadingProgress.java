package de.dread.books;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class ReadingProgress {

    @Column(name = "progress_locator")
    public String locator;

    @Column(name = "progress_percentage")
    public Double percentage;

    @Column(name = "progress_updated_at")
    public Instant updatedAt;

    @Column(name = "progress_device")
    public String device;

    @Column(name = "progress_page")
    public Integer page;

    @Column(name = "progress_total_pages")
    public Integer totalPages;
}
