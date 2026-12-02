package de.dread.books;

import static de.dread.support.Api.as;
import static de.dread.support.Api.registerAndGetToken;
import static org.hamcrest.Matchers.equalTo;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.Fixtures;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class ProgressResourceTest {

    private String token;
    private String bookId;

    @BeforeEach
    void setUp() {
        token = registerAndGetToken();
        bookId = as(token).multiPart("file", "a.pdf", Fixtures.pdf(), "application/octet-stream").post("/api/books")
                .then().statusCode(201).extract().path("id");
    }

    private io.restassured.response.Response put(String locator, double percentage, String updatedAt, String device) {
        return as(token).contentType("application/json")
                .body(Map.of("locator", locator, "percentage", percentage, "updatedAt", updatedAt, "device", device))
                .put("/api/books/" + bookId + "/progress");
    }

    @Test
    void progressIsNotFoundUntilWritten() {
        // when / then
        as(token).get("/api/books/" + bookId + "/progress").then().statusCode(404);
    }

    @Test
    void writtenProgressIsReadableAndEmbeddedInBook() {
        // when
        put("page:12", 0.42, "2026-11-25T10:00:00Z", "iPhone").then().statusCode(200).body("locator",
                equalTo("page:12"));

        // then
        as(token).get("/api/books/" + bookId + "/progress").then().statusCode(200).body("locator", equalTo("page:12"))
                .body("percentage", equalTo(0.42f)).body("updatedAt", equalTo("2026-11-25T10:00:00Z"))
                .body("device", equalTo("iPhone"));
        as(token).get("/api/books/" + bookId).then().body("progress.locator", equalTo("page:12"));
    }

    @Test
    void newerWriteWins() {
        // given
        put("page:12", 0.42, "2026-11-25T10:00:00Z", "iPhone").then().statusCode(200);

        // when / then
        put("page:20", 0.7, "2026-11-25T11:00:00Z", "Web").then().statusCode(200).body("locator", equalTo("page:20"));
    }

    @Test
    void staleWriteIsConflictWithServerState() {
        // given
        put("page:20", 0.7, "2026-11-25T11:00:00Z", "Web").then().statusCode(200);

        // when / then
        put("page:12", 0.42, "2026-11-25T10:00:00Z", "iPhone").then().statusCode(409)
                .body("locator", equalTo("page:20")).body("device", equalTo("Web"));
    }

    @Test
    void percentageOutOfRangeIsBadRequest() {
        // when / then
        put("page:1", 1.5, "2026-11-25T10:00:00Z", "Web").then().statusCode(400);
    }

    @Test
    void progressOfForeignBookIsNotFound() {
        // given
        String stranger = registerAndGetToken();

        // when / then
        as(stranger).contentType("application/json")
                .body(Map.of("locator", "page:1", "percentage", 0.1, "updatedAt", "2026-11-25T10:00:00Z"))
                .put("/api/books/" + bookId + "/progress").then().statusCode(404);
    }

    @Test
    void progressFromTheFutureIsBadRequest() {
        // when / then
        put("page:1", 0.1, java.time.Instant.now().plus(java.time.Duration.ofHours(1)).toString(), "Web").then()
                .statusCode(400);
    }

    @Test
    void pageBeyondTotalPagesIsBadRequest() {
        // when / then
        as(token)
                .contentType("application/json").body(Map.of("locator", "page:12", "percentage", 0.1, "updatedAt",
                        "2026-11-25T10:00:00Z", "page", 12, "totalPages", 10))
                .put("/api/books/" + bookId + "/progress").then().statusCode(400);
        as(token)
                .contentType("application/json").body(Map.of("locator", "page:1", "percentage", 0.1, "updatedAt",
                        "2026-11-25T10:00:00Z", "page", 1, "totalPages", 5_000_000))
                .put("/api/books/" + bookId + "/progress").then().statusCode(400);
    }
}
