package de.dread.books;

import static de.dread.support.Api.as;
import static de.dread.support.Api.befriend;
import static de.dread.support.Api.registerUser;
import static de.dread.support.Api.uploadPdf;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.TestUser;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;

@QuarkusTest
class RatingTest {

    private TestUser owner;
    private String bookId;

    @BeforeEach
    void setUp() {
        owner = registerUser();
        bookId = uploadPdf(owner.token());
    }

    private Response rate(TestUser user, int rating) {
        return as(user.token()).contentType("application/json").body(Map.of("rating", rating))
                .patch("/api/books/" + bookId);
    }

    @Test
    void booksStartUnrated() {
        as(owner.token()).get("/api/books/" + bookId).then().body("rating", nullValue());
    }

    @Test
    void ratingIsStoredAndZeroClearsIt() {
        // when
        rate(owner, 4).then().statusCode(200).body("rating", equalTo(4));

        // then
        as(owner.token()).get("/api/books").then().body("[0].rating", equalTo(4));
        rate(owner, 0).then().statusCode(200).body("rating", nullValue());
    }

    @Test
    void ratingOutsideOneToFiveIsBadRequest() {
        rate(owner, 6).then().statusCode(400);
        rate(owner, -1).then().statusCode(400);
    }

    @Test
    void borrowerRatesForThemselves() {
        // given
        TestUser borrower = registerUser();
        befriend(owner, borrower);
        String loanId = as(borrower.token()).contentType("application/json").body(Map.of("bookId", bookId))
                .post("/api/loans").then().statusCode(201).extract().path("id");
        as(owner.token()).post("/api/loans/" + loanId + "/accept").then().statusCode(200);
        rate(owner, 2).then().statusCode(200);

        // when
        rate(borrower, 5).then().statusCode(200).body("rating", equalTo(5));

        // then
        as(owner.token()).get("/api/books/" + bookId).then().body("rating", equalTo(2));
    }
}
