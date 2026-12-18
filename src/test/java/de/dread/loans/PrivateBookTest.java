package de.dread.loans;

import static de.dread.support.Api.as;
import static de.dread.support.Api.befriend;
import static de.dread.support.Api.registerUser;
import static de.dread.support.Api.uploadPdf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.TestUser;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;

@QuarkusTest
class PrivateBookTest {

    private TestUser owner;
    private TestUser friend;
    private String bookId;

    @BeforeEach
    void setUp() {
        owner = registerUser();
        friend = registerUser();
        bookId = uploadPdf(owner.token());
        befriend(owner, friend);
    }

    private Response makePrivate(TestUser user, boolean value) {
        return as(user.token()).contentType("application/json").body(Map.of("private", value))
                .patch("/api/books/" + bookId);
    }

    private Response request(Map<String, String> body) {
        return as(friend.token()).contentType("application/json").body(body).post("/api/loans");
    }

    private void accept(String loanId) {
        as(owner.token()).post("/api/loans/" + loanId + "/accept").then().statusCode(200);
    }

    @Test
    void booksArePublicToFriendsByDefault() {
        as(owner.token()).get("/api/books/" + bookId).then().body("private", equalTo(false));
        as(friend.token()).get("/api/friends/" + owner.id() + "/books").then().body("id", contains(bookId));
    }

    @Test
    void privateBookIsHiddenFromFriends() {
        // when
        makePrivate(owner, true).then().statusCode(200).body("private", equalTo(true));

        // then
        as(friend.token()).get("/api/friends/" + owner.id() + "/books").then().body("id", empty());
        as(friend.token()).get("/api/books/" + bookId + "/cover").then().statusCode(404);
        request(Map.of("bookId", bookId)).then().statusCode(404);
    }

    @Test
    void libraryLoanDoesNotIncludePrivateBooks() {
        // given
        accept(request(Map.of("ownerId", owner.id())).then().statusCode(201).extract().path("id"));

        // when
        makePrivate(owner, true).then().statusCode(200);

        // then
        as(friend.token()).get("/api/books").then().body("id", not(hasItem(bookId)));
        as(friend.token()).get("/api/books/" + bookId + "/file").then().statusCode(404);
    }

    @Test
    void makingABookPrivateEndsItsLoan() {
        // given
        accept(request(Map.of("bookId", bookId)).then().statusCode(201).extract().path("id"));

        // when
        makePrivate(owner, true).then().statusCode(200);
        makePrivate(owner, false).then().statusCode(200);

        // then
        as(friend.token()).get("/api/books/" + bookId + "/file").then().statusCode(404);
        as(friend.token()).get("/api/loans").then().body("outgoing", empty());
        as(friend.token()).get("/api/friends/" + owner.id() + "/books").then().body("[0].access", equalTo("NONE"));
    }

    @Test
    void onlyTheOwnerDecidesWhetherABookIsPrivate() {
        // given
        accept(request(Map.of("bookId", bookId)).then().statusCode(201).extract().path("id"));

        // when / then
        makePrivate(friend, true).then().statusCode(403);
        as(friend.token()).get("/api/books/" + bookId).then().body("private", equalTo(false));
    }
}
