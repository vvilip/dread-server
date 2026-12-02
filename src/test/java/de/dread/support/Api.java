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

    public static RequestSpecification as(String token) {
        return given().header("Authorization", "Bearer " + token);
    }
}
