package de.dread.books;

import static de.dread.support.Api.as;
import static de.dread.support.Api.registerAndGetToken;
import static org.hamcrest.Matchers.contains;

import java.util.List;

import org.junit.jupiter.api.Test;

import de.dread.support.Fixtures;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class EpubLocationsResourceTest {

    private static final List<String> LOCATIONS = List.of("epubcfi(/6/2!/4/1:0)", "epubcfi(/6/4!/4/2/1:120)");

    private static String upload(String token, String filename, byte[] content) {
        return as(token).multiPart("file", filename, content, "application/octet-stream").post("/api/books").then()
                .statusCode(201).extract().path("id");
    }

    @Test
    void savedLocationsAreServedBack() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.epub", Fixtures.epub());

        // when
        as(token).contentType("application/json").body(LOCATIONS).put("/api/books/" + id + "/locations").then()
                .statusCode(204);

        // then
        as(token).get("/api/books/" + id + "/locations").then().statusCode(200).contentType("application/json")
                .body("$", contains(LOCATIONS.toArray()));
    }

    @Test
    void bookWithoutLocationsIsNotFound() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.epub", Fixtures.epub());

        // when / then
        as(token).get("/api/books/" + id + "/locations").then().statusCode(404);
    }

    @Test
    void locationsAreOnlyForEpubs() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.pdf", Fixtures.pdf());

        // when / then
        as(token).contentType("application/json").body(LOCATIONS).put("/api/books/" + id + "/locations").then()
                .statusCode(400);
    }

    @Test
    void locationsMustBeCfis() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.epub", Fixtures.epub());

        // when / then
        as(token).contentType("application/json").body(List.of()).put("/api/books/" + id + "/locations").then()
                .statusCode(400);
        as(token).contentType("application/json").body(List.of("<script>")).put("/api/books/" + id + "/locations")
                .then().statusCode(400);
        as(token).get("/api/books/" + id + "/locations").then().statusCode(404);
    }

    @Test
    void strangersCannotReadOrWriteLocations() {
        // given
        String owner = registerAndGetToken();
        String stranger = registerAndGetToken();
        String id = upload(owner, "a.epub", Fixtures.epub());
        as(owner).contentType("application/json").body(LOCATIONS).put("/api/books/" + id + "/locations").then()
                .statusCode(204);

        // when / then
        as(stranger).get("/api/books/" + id + "/locations").then().statusCode(404);
        as(stranger).contentType("application/json").body(LOCATIONS).put("/api/books/" + id + "/locations").then()
                .statusCode(404);
    }

    @Test
    void deletingTheBookRemovesItsLocations() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.epub", Fixtures.epub());
        as(token).contentType("application/json").body(LOCATIONS).put("/api/books/" + id + "/locations").then()
                .statusCode(204);

        // when
        as(token).delete("/api/books/" + id).then().statusCode(204);

        // then
        as(token).get("/api/books/" + id + "/locations").then().statusCode(404);
    }
}
