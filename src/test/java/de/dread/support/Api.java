package de.dread.support;

import static io.restassured.RestAssured.given;

import java.util.Map;
import java.util.UUID;

import io.restassured.specification.RequestSpecification;

public final class Api {

    private Api() {
    }

    public static String uniqueUsername() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    public static String registerAndGetToken() {
        return given().contentType("application/json")
                .body(Map.of("username", uniqueUsername(), "password", "correct-horse")).post("/api/auth/register")
                .then().statusCode(201).extract().path("token");
    }

    public static TestUser registerUser() {
        String username = uniqueUsername();
        var response = given().contentType("application/json")
                .body(Map.of("username", username, "password", "correct-horse")).post("/api/auth/register").then()
                .statusCode(201).extract();
        return new TestUser(response.path("token"), username, response.path("user.id"));
    }

    public static String uploadPdf(String token) {
        return as(token).multiPart("file", "book.pdf", Fixtures.pdf(), "application/octet-stream").post("/api/books")
                .then().statusCode(201).extract().path("id");
    }

    public static void befriend(TestUser a, TestUser b) {
        String requestId = as(a.token()).contentType("application/json").body(Map.of("username", b.username()))
                .post("/api/friends").then().statusCode(201).extract().path("id");
        as(b.token()).post("/api/friends/requests/" + requestId + "/accept").then().statusCode(200);
    }

    public static RequestSpecification as(String token) {
        return given().header("Authorization", "Bearer " + token);
    }
}
