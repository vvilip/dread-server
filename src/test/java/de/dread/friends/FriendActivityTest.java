package de.dread.friends;

import static de.dread.support.Api.as;
import static de.dread.support.Api.befriend;
import static de.dread.support.Api.registerUser;
import static de.dread.support.Api.uploadPdf;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.Test;

import de.dread.support.TestUser;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class FriendActivityTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    private static void read(TestUser user, String book, int page, Instant at) {
        as(user.token())
                .contentType("application/json").body(Map.of("locator", "page:" + page, "percentage", page / 400.0,
                        "updatedAt", at.toString(), "page", page, "totalPages", 400))
                .put("/api/books/" + book + "/progress").then().statusCode(200);
    }

    @Test
    void friendsSeeDailyPagesButNoBooks() {
        // given
        TestUser reader = registerUser();
        TestUser friend = registerUser();
        befriend(reader, friend);
        String book = uploadPdf(reader.token());
        Instant start = Instant.now().minus(2, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        read(reader, book, 10, start);
        read(reader, book, 17, start.plusSeconds(300));
        String day = LocalDate.ofInstant(start.plusSeconds(300), ZONE).toString();

        // when / then
        as(friend.token()).get("/api/friends/" + reader.id() + "/activity").then().statusCode(200)
                .body("days", hasSize(1)).body("days[0].date", equalTo(day)).body("days[0].pages", equalTo(7))
                .body("$", not(hasKey("books")));
    }

    @Test
    void strangersCannotSeeActivity() {
        // given
        TestUser reader = registerUser();
        TestUser stranger = registerUser();

        // when / then
        as(stranger.token()).get("/api/friends/" + reader.id() + "/activity").then().statusCode(404);
    }
}
