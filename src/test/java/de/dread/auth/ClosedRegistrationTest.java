package de.dread.auth;

import static de.dread.support.Api.uniqueUsername;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.is;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;

@QuarkusTest
@TestProfile(ClosedRegistrationProfile.class)
class ClosedRegistrationTest {

    @Test
    void firstUserBootstrapsThenRegistrationCloses() {
        // given
        given().get("/api/info").then().body("registrationOpen", is(true));

        // when
        given().contentType("application/json").body(Map.of("username", uniqueUsername(), "password", "correct-horse"))
                .post("/api/auth/register").then().statusCode(201);

        // then
        given().get("/api/info").then().body("registrationOpen", is(false));
        given().contentType("application/json").body(Map.of("username", uniqueUsername(), "password", "correct-horse"))
                .post("/api/auth/register").then().statusCode(403);
    }
}
