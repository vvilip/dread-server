package de.dread.friends;

import static de.dread.support.Api.as;
import static de.dread.support.Api.befriend;
import static de.dread.support.Api.registerUser;
import static de.dread.support.Api.uploadPdf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.TestUser;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;

@QuarkusTest
class FriendResourceTest {

    private TestUser alice;
    private TestUser bob;

    @BeforeEach
    void setUp() {
        alice = registerUser();
        bob = registerUser();
    }

    private Response request(TestUser from, String username) {
        return as(from.token()).contentType("application/json").body(Map.of("username", username)).post("/api/friends");
    }

    @Test
    void requestShowsUpOnBothSides() {
        // when
        String requestId = request(alice, bob.username()).then().statusCode(201)
                .body("user.username", equalTo(bob.username())).extract().path("id");

        // then
        as(alice.token()).get("/api/friends").then().statusCode(200).body("friends", empty())
                .body("outgoing.id", contains(requestId)).body("incoming", empty());
        as(bob.token()).get("/api/friends").then().statusCode(200).body("incoming.id", contains(requestId))
                .body("incoming[0].user.username", equalTo(alice.username()));
    }

    @Test
    void usernameLookupIgnoresCase() {
        // when / then
        request(alice, bob.username().toUpperCase()).then().statusCode(201);
    }

    @Test
    void acceptingMakesBothFriends() {
        // when
        befriend(alice, bob);

        // then
        as(alice.token()).get("/api/friends").then().body("friends.username", contains(bob.username())).body("outgoing",
                empty());
        as(bob.token()).get("/api/friends").then().body("friends.username", contains(alice.username())).body("incoming",
                empty());
    }

    @Test
    void onlyTheAddresseeCanAccept() {
        // given
        String requestId = request(alice, bob.username()).then().statusCode(201).extract().path("id");

        // when / then
        as(alice.token()).post("/api/friends/requests/" + requestId + "/accept").then().statusCode(404);
    }

    @Test
    void mutualRequestBecomesFriendship() {
        // given
        request(alice, bob.username()).then().statusCode(201);

        // when
        request(bob, alice.username()).then().statusCode(200).body("username", equalTo(alice.username()));

        // then
        as(alice.token()).get("/api/friends").then().body("friends.username", contains(bob.username()));
    }

    @Test
    void unknownUsernameIsNotFound() {
        // when / then
        request(alice, "nobody_" + System.nanoTime()).then().statusCode(404);
    }

    @Test
    void befriendingYourselfIsBadRequest() {
        // when / then
        request(alice, alice.username()).then().statusCode(400);
    }

    @Test
    void repeatedRequestIsConflict() {
        // given
        request(alice, bob.username()).then().statusCode(201);

        // when / then
        request(alice, bob.username()).then().statusCode(409);
    }

    @Test
    void requestToExistingFriendIsConflict() {
        // given
        befriend(alice, bob);

        // when / then
        request(alice, bob.username()).then().statusCode(409);
    }

    @Test
    void declinedRequestDisappears() {
        // given
        String requestId = request(alice, bob.username()).then().statusCode(201).extract().path("id");

        // when
        as(bob.token()).delete("/api/friends/requests/" + requestId).then().statusCode(204);

        // then
        as(alice.token()).get("/api/friends").then().body("outgoing", empty());
        as(bob.token()).get("/api/friends").then().body("incoming", empty());
    }

    @Test
    void strangersCannotWithdrawARequest() {
        // given
        String requestId = request(alice, bob.username()).then().statusCode(201).extract().path("id");
        TestUser mallory = registerUser();

        // when / then
        as(mallory.token()).delete("/api/friends/requests/" + requestId).then().statusCode(404);
    }

    @Test
    void unfriendingEndsFriendshipForBoth() {
        // given
        befriend(alice, bob);

        // when
        as(alice.token()).delete("/api/friends/" + bob.id()).then().statusCode(204);

        // then
        as(alice.token()).get("/api/friends").then().body("friends", empty());
        as(bob.token()).get("/api/friends").then().body("friends", empty());
    }

    @Test
    void friendsCanBrowseEachOthersLibrary() {
        // given
        String bookId = uploadPdf(bob.token());
        befriend(alice, bob);

        // when / then
        as(alice.token()).get("/api/friends/" + bob.id() + "/books").then().statusCode(200).body("$", hasSize(1))
                .body("[0].id", equalTo(bookId)).body("[0].title", equalTo("book")).body("[0].access", equalTo("NONE"));
    }

    @Test
    void strangersCannotBrowseALibrary() {
        // given
        uploadPdf(bob.token());

        // when / then
        as(alice.token()).get("/api/friends/" + bob.id() + "/books").then().statusCode(404);
    }

    @Test
    void pendingRequestDoesNotOpenTheLibrary() {
        // given
        uploadPdf(bob.token());
        request(alice, bob.username()).then().statusCode(201);

        // when / then
        as(alice.token()).get("/api/friends/" + bob.id() + "/books").then().statusCode(404);
    }
}
