package de.dread.books;

import static de.dread.support.Api.as;
import static de.dread.support.Api.registerAndGetToken;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.Fixtures;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class BookStatusTest {

    private String token;
    private String bookId;

    @BeforeEach
    void setUp() {
        token = registerAndGetToken();
        bookId = as(token).multiPart("file", "a.pdf", Fixtures.pdf(), "application/octet-stream").post("/api/books")
                .then().statusCode(201).extract().path("id");
    }

    @Test
    void newBooksArePlannedWithoutPageCount() {
        // when / then
        as(token).get("/api/books/" + bookId).then().statusCode(200).body("status", equalTo("PLANNED"))
                .body("finishedAt", nullValue()).body("pageCount", nullValue());
    }

    @Test
    void firstProgressStartsReadingAndRecordsPageCount() {
        // given
        String now = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();

        // when
        as(token).contentType("application/json")
                .body(Map.of("locator", "page:3", "percentage", 0.01, "updatedAt", now, "page", 3, "totalPages", 412))
                .put("/api/books/" + bookId + "/progress").then().statusCode(200).body("page", equalTo(3))
                .body("totalPages", equalTo(412));

        // then
        as(token).get("/api/books/" + bookId).then().body("status", equalTo("READING")).body("pageCount", equalTo(412))
                .body("progress.page", equalTo(3));
    }

    @Test
    void markingDoneSetsFinishedAtAndReopeningClearsIt() {
        // when / then
        as(token).contentType("application/json").body(Map.of("status", "DONE")).patch("/api/books/" + bookId).then()
                .statusCode(200).body("status", equalTo("DONE")).body("finishedAt", notNullValue());
        as(token).contentType("application/json").body(Map.of("status", "READING")).patch("/api/books/" + bookId).then()
                .statusCode(200).body("status", equalTo("READING")).body("finishedAt", nullValue());
    }

    @Test
    void progressDoesNotReopenAFinishedBook() {
        // given
        as(token).contentType("application/json").body(Map.of("status", "DONE")).patch("/api/books/" + bookId).then()
                .statusCode(200);

        // when
        as(token).contentType("application/json")
                .body(Map.of("locator", "page:1", "percentage", 0.0, "updatedAt", Instant.now().toString()))
                .put("/api/books/" + bookId + "/progress").then().statusCode(200);

        // then
        as(token).get("/api/books/" + bookId).then().body("status", equalTo("DONE"));
    }

    @Test
    void unknownStatusIsBadRequest() {
        // when / then
        as(token).contentType("application/json").body(Map.of("status", "SOMEDAY")).patch("/api/books/" + bookId).then()
                .statusCode(400);
    }
}
