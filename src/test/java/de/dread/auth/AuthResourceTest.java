package de.dread.auth;

import static de.dread.support.Api.as;
import static de.dread.support.Api.uniqueUsername;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class AuthResourceTest {

    @Test
    void infoIsPublicAndReportsOpenRegistration() {
        // when / then
        given().get("/api/info").then().statusCode(200).body("name", equalTo("dread"))
                .body("registrationOpen", is(true)).body("registrationRequiresCode", is(false));
    }

    @Test
    void registerReturnsTokenThatAuthenticatesMe() {
        // given
        String username = uniqueUsername();

        // when
        String token = given().contentType("application/json")
                .body(Map.of("username", username, "password", "correct-horse")).post("/api/auth/register").then()
                .statusCode(201).body("user.username", equalTo(username)).body("user.id", notNullValue()).extract()
                .path("token");

        // then
        as(token).get("/api/auth/me").then().statusCode(200).body("username", equalTo(username));
    }

    @Test
    void duplicateUsernameIsConflict() {
        // given
        String username = uniqueUsername();
        var body = Map.of("username", username, "password", "correct-horse");
        given().contentType("application/json").body(body).post("/api/auth/register").then().statusCode(201);

        // when / then
        given().contentType("application/json").body(body).post("/api/auth/register").then().statusCode(409)
                .body("error", notNullValue());
    }

    @Test
    void invalidCredentialsPayloadIsBadRequest() {
        // when / then
        given().contentType("application/json").body(Map.of("username", "x", "password", "short"))
                .post("/api/auth/register").then().statusCode(400);
    }

    @Test
    void loginWithCorrectPasswordSucceedsAndWrongPasswordFails() {
        // given
        String username = uniqueUsername();
        given().contentType("application/json").body(Map.of("username", username, "password", "correct-horse"))
                .post("/api/auth/register").then().statusCode(201);

        // when / then
        given().contentType("application/json").body(Map.of("username", username, "password", "correct-horse"))
                .post("/api/auth/login").then().statusCode(200).body("token", notNullValue());
        given().contentType("application/json").body(Map.of("username", username, "password", "wrong-horse"))
                .post("/api/auth/login").then().statusCode(401);
    }

    @Test
    void protectedEndpointsRejectMissingOrUnknownTokens() {
        // when / then
        given().get("/api/auth/me").then().statusCode(401);
        as("not-a-token").get("/api/auth/me").then().statusCode(401);
    }

    @Test
    void logoutRevokesToken() {
        // given
        String token = de.dread.support.Api.registerAndGetToken();

        // when
        as(token).post("/api/auth/logout").then().statusCode(204);

        // then
        as(token).get("/api/auth/me").then().statusCode(401);
    }

    @Test
    void usernamesAreCaseInsensitive() {
        // given
        String username = uniqueUsername();
        given().contentType("application/json")
                .body(Map.of("username", username.toUpperCase(), "password", "correct-horse"))
                .post("/api/auth/register").then().statusCode(201).body("user.username", equalTo(username));

        // when / then
        given().contentType("application/json").body(Map.of("username", username, "password", "correct-horse"))
                .post("/api/auth/login").then().statusCode(200);
        given().contentType("application/json").body(Map.of("username", username, "password", "correct-horse"))
                .post("/api/auth/register").then().statusCode(409);
    }
}
