package de.dread.quotes;

import static de.dread.support.Api.as;
import static de.dread.support.Api.befriend;
import static de.dread.support.Api.registerUser;
import static de.dread.support.Api.uploadPdf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.TestUser;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;

@QuarkusTest
class QuoteResourceTest {

    private TestUser reader;
    private String bookId;

    @BeforeEach
    void setUp() {
        reader = registerUser();
        bookId = uploadPdf(reader.token());
    }

    private Response save(TestUser user, String book, String text) {
        var body = new HashMap<String, Object>();
        body.put("bookId", book);
        body.put("text", text);
        body.put("anchor", "pdf:3:10-42");
        body.put("page", 3);
        body.put("percentage", 0.25);
        return as(user.token()).contentType("application/json").body(body).post("/api/quotes");
    }

    @Test
    void savedQuoteIsListedWithItsBook() {
        // when
        String quoteId = save(reader, bookId, "It was a dark and stormy night.").then().statusCode(201)
                .body("text", equalTo("It was a dark and stormy night.")).body("anchor", equalTo("pdf:3:10-42"))
                .body("page", equalTo(3)).body("bookTitle", equalTo("book")).body("readable", equalTo(true))
                .body("createdAt", notNullValue()).extract().path("id");

        // then
        as(reader.token()).get("/api/quotes").then().statusCode(200).body("id", contains(quoteId)).body("[0].bookId",
                equalTo(bookId));
    }

    @Test
    void quotesCanBeFilteredByBook() {
        // given
        String other = uploadPdf(reader.token());
        save(reader, bookId, "first").then().statusCode(201);
        String wanted = save(reader, other, "second").then().statusCode(201).extract().path("id");

        // when / then
        as(reader.token()).get("/api/quotes?bookId=" + other).then().statusCode(200).body("id", contains(wanted));
    }

    @Test
    void newestQuoteComesFirst() {
        // given
        String older = save(reader, bookId, "older").then().statusCode(201).extract().path("id");
        String newer = save(reader, bookId, "newer").then().statusCode(201).extract().path("id");

        // when / then
        as(reader.token()).get("/api/quotes").then().body("id", contains(newer, older));
    }

    @Test
    void noteCanBeEditedAndCleared() {
        // given
        String quoteId = save(reader, bookId, "quote").then().statusCode(201).extract().path("id");

        // when / then
        as(reader.token()).contentType("application/json").body(Map.of("note", "  love this  "))
                .patch("/api/quotes/" + quoteId).then().statusCode(200).body("note", equalTo("love this"));
        as(reader.token()).contentType("application/json").body(Map.of("note", "")).patch("/api/quotes/" + quoteId)
                .then().statusCode(200).body("note", nullValue());
    }

    @Test
    void deletedQuoteIsGone() {
        // given
        String quoteId = save(reader, bookId, "quote").then().statusCode(201).extract().path("id");

        // when
        as(reader.token()).delete("/api/quotes/" + quoteId).then().statusCode(204);

        // then
        as(reader.token()).get("/api/quotes").then().body("$", empty());
    }

    @Test
    void quotesArePrivate() {
        // given
        String quoteId = save(reader, bookId, "mine").then().statusCode(201).extract().path("id");
        TestUser other = registerUser();

        // when / then
        as(other.token()).get("/api/quotes").then().body("$", empty());
        as(other.token()).contentType("application/json").body(Map.of("note", "x")).patch("/api/quotes/" + quoteId)
                .then().statusCode(404);
        as(other.token()).delete("/api/quotes/" + quoteId).then().statusCode(404);
    }

    @Test
    void cannotQuoteABookYouCannotRead() {
        // given
        TestUser stranger = registerUser();

        // when / then
        save(stranger, bookId, "not mine").then().statusCode(404).body("error", notNullValue());
        save(reader, bookId, "mine").then().statusCode(201);
    }

    @Test
    void borrowersCanQuoteAndKeepQuotesAfterTheLoanEnds() {
        // given
        TestUser friend = registerUser();
        befriend(reader, friend);
        String loanId = as(friend.token()).contentType("application/json").body(Map.of("bookId", bookId))
                .post("/api/loans").then().statusCode(201).extract().path("id");
        as(reader.token()).post("/api/loans/" + loanId + "/accept").then().statusCode(200);
        save(friend, bookId, "borrowed words").then().statusCode(201).body("readable", equalTo(true));

        // when
        as(reader.token()).delete("/api/loans/" + loanId).then().statusCode(204);

        // then
        as(friend.token()).get("/api/quotes").then().body("[0].text", equalTo("borrowed words")).body("[0].readable",
                equalTo(false));
        as(reader.token()).get("/api/quotes").then().body("$", empty());
    }

    @Test
    void quotesSurviveDeletingTheBook() {
        // given
        save(reader, bookId, "keep me").then().statusCode(201);

        // when
        as(reader.token()).delete("/api/books/" + bookId).then().statusCode(204);

        // then
        as(reader.token()).get("/api/quotes").then().body("[0].text", equalTo("keep me"))
                .body("[0].bookId", nullValue()).body("[0].bookTitle", equalTo("book"))
                .body("[0].readable", equalTo(false));
    }

    @Test
    void blankOrHugeTextIsRejected() {
        // when / then
        save(reader, bookId, "   ").then().statusCode(400);
        save(reader, bookId, "x".repeat(5001)).then().statusCode(400);
    }

    @Test
    void anchorIsRequired() {
        // when / then
        as(reader.token()).contentType("application/json").body(Map.of("bookId", bookId, "text", "words"))
                .post("/api/quotes").then().statusCode(400);
    }
}
