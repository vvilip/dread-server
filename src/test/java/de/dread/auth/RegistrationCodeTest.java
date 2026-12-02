package de.dread.auth;

import static de.dread.support.Api.uniqueUsername;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@TestProfile(RegistrationCodeProfile.class)
class RegistrationCodeTest {

    @Test
    void ownerBootstrapsFreelyThenSignUpsNeedTheSharedCode() {
        // given
        given().get("/api/info").then().body("registrationOpen", is(true)).body("registrationRequiresCode", is(false));
        given().contentType("application/json").body(Map.of("username", uniqueUsername(), "password", "correct-horse"))
                .post("/api/auth/register").then().statusCode(201);

        // when / then
        given().get("/api/info").then().body("registrationOpen", is(true)).body("registrationRequiresCode", is(true));
        given().contentType("application/json").body(Map.of("username", uniqueUsername(), "password", "correct-horse"))
                .post("/api/auth/register").then().statusCode(403);
        given().contentType("application/json")
                .body(Map.of("username", uniqueUsername(), "password", "correct-horse", "registrationCode", "nope"))
                .post("/api/auth/register").then().statusCode(403);
        given().contentType("application/json").body(
                Map.of("username", uniqueUsername(), "password", "correct-horse", "registrationCode", "let-me-in"))
                .post("/api/auth/register").then().statusCode(201);
    }
}
