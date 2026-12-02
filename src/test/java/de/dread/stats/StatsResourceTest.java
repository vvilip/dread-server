package de.dread.stats;

import static de.dread.support.Api.as;
import static de.dread.support.Api.registerAndGetToken;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.Fixtures;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class StatsResourceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    private String token;
    private String bookId;
    private Instant start;

    @BeforeEach
    void setUp() {
        token = registerAndGetToken();
        bookId = upload("Dune");
        start = Instant.now().minus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
    }

    private String upload(String title) {
        return as(token).multiPart("file", title + ".pdf", Fixtures.pdf(), "application/octet-stream")
                .post("/api/books").then().statusCode(201).extract().path("id");
    }

    private void read(String book, int page, Instant at) {
        as(token)
                .contentType("application/json").body(Map.of("locator", "page:" + page, "percentage", page / 400.0,
                        "updatedAt", at.toString(), "page", page, "totalPages", 400))
                .put("/api/books/" + book + "/progress").then().statusCode(200);
    }

    @Test
    void forwardReadingIsRecordedAsPagesAndTime() {
        // given
        read(bookId, 10, start);
        read(bookId, 15, start.plusSeconds(300));
        String day = LocalDate.ofInstant(start.plusSeconds(300), ZONE).toString();

        // when / then
        as(token).get("/api/stats").then().statusCode(200).body("pagesRead", equalTo(5))
                .body("secondsRead", equalTo(300)).body("days", hasSize(1)).body("days[0].date", equalTo(day))
                .body("days[0].pages", equalTo(5)).body("books", hasSize(1)).body("books[0].bookId", equalTo(bookId))
                .body("books[0].title", equalTo("Dune")).body("books[0].pages", equalTo(5))
                .body("books[0].pagesPerHour", equalTo(60.0f));
    }

    @Test
    void jumpsAndBackwardMovesAreNotCounted() {
        // given
        read(bookId, 10, start);
        read(bookId, 200, start.plusSeconds(10));
        read(bookId, 150, start.plusSeconds(400));

        // when / then
        as(token).get("/api/stats").then().statusCode(200).body("pagesRead", equalTo(0)).body("days", empty());
    }

    @Test
    void pagesAreNotCountedTwiceAfterJumpingBack() {
        // given
        read(bookId, 10, start);
        read(bookId, 15, start.plusSeconds(300));
        read(bookId, 5, start.plusSeconds(600));
        read(bookId, 18, start.plusSeconds(900));

        // when / then
        as(token).get("/api/stats").then().body("pagesRead", equalTo(8));
    }

    private void jump(String book, int page, Instant at) {
        as(token).contentType("application/json")
                .body(Map.of("locator", "page:" + page, "percentage", page / 400.0, "updatedAt", at.toString(), "page",
                        page, "totalPages", 400, "jumped", true))
                .put("/api/books/" + book + "/progress").then().statusCode(200);
    }

    @Test
    void jumpsMarkedByTheClientAreNeverCounted() {
        // given
        read(bookId, 1, start);
        jump(bookId, 100, start.plusSeconds(3000));
        read(bookId, 102, start.plusSeconds(3120));

        // when / then
        as(token).get("/api/stats").then().body("pagesRead", equalTo(2));
    }

    @Test
    void unmarkedJumpsAfterAPauseAreNotCountedEither() {
        // given
        read(bookId, 1, start);
        read(bookId, 100, start.plusSeconds(600));

        // when / then
        as(token).get("/api/stats").then().body("pagesRead", equalTo(0));
    }

    @Test
    void activeTimeIsCappedPerWrite() {
        // given
        read(bookId, 10, start);
        read(bookId, 12, start.plusSeconds(3600));

        // when / then
        as(token).get("/api/stats").then().body("secondsRead", equalTo(600));
    }

    @Test
    void finishedBooksAndShelvesAreCounted() {
        // given
        String second = upload("Neuromancer");
        upload("Snow Crash");
        read(second, 1, start);
        as(token).contentType("application/json").body(Map.of("status", "DONE")).patch("/api/books/" + bookId).then()
                .statusCode(200);

        // when / then
        as(token).get("/api/stats").then().statusCode(200).body("booksFinished", equalTo(1))
                .body("totals.books", equalTo(3)).body("totals.done", equalTo(1)).body("totals.reading", equalTo(1))
                .body("totals.planned", equalTo(1));
    }

    @Test
    void explicitRangeExcludesOtherDays() {
        // given
        read(bookId, 10, start);
        read(bookId, 15, start.plusSeconds(300));
        String past = LocalDate.now(ZONE).minusDays(30).toString();

        // when / then
        as(token).get("/api/stats?from=" + past + "&to=" + past).then().statusCode(200).body("from", equalTo(past))
                .body("to", equalTo(past)).body("pagesRead", equalTo(0)).body("totals.pagesRead", equalTo(5));
    }

    @Test
    void invalidRangeIsBadRequest() {
        // when / then
        as(token).get("/api/stats?from=2026-05-02&to=2026-05-01").then().statusCode(400);
        as(token).get("/api/stats?from=2020-01-01&to=2026-01-01").then().statusCode(400);
    }

    @Test
    void statsAreIsolatedPerUser() {
        // given
        read(bookId, 10, start);
        read(bookId, 15, start.plusSeconds(300));
        String stranger = registerAndGetToken();

        // when / then
        as(stranger).get("/api/stats").then().statusCode(200).body("pagesRead", equalTo(0)).body("totals.books",
                equalTo(0));
    }

    @Test
    void statsRequireAuthentication() {
        // when / then
        io.restassured.RestAssured.given().get("/api/stats").then().statusCode(401);
    }
}
