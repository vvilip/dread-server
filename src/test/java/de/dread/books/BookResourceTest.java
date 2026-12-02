package de.dread.books;

import static de.dread.support.Api.as;
import static de.dread.support.Api.registerAndGetToken;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.util.Map;

import org.junit.jupiter.api.Test;

import de.dread.support.Fixtures;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class BookResourceTest {

    private static String upload(String token, String filename, byte[] content) {
        return as(token).multiPart("file", filename, content, "application/octet-stream").post("/api/books").then()
                .statusCode(201).extract().path("id");
    }

    @Test
    void uploadPdfDetectsFormatAndDefaultsTitleToFilename() {
        // given
        String token = registerAndGetToken();
        byte[] pdf = Fixtures.pdf();

        // when / then
        as(token).multiPart("file", "Dune Messiah.pdf", pdf, "application/octet-stream").post("/api/books").then()
                .statusCode(201).body("title", equalTo("Dune Messiah")).body("author", nullValue())
                .body("format", equalTo("PDF")).body("sizeBytes", equalTo(pdf.length)).body("hasCover", is(false))
                .body("progress", nullValue());
    }

    @Test
    void uploadEpubWithMetadataAndCover() {
        // given
        String token = registerAndGetToken();

        // when
        String id = as(token).multiPart("file", "book.bin", Fixtures.epub(), "application/octet-stream")
                .multiPart("cover", "cover.png", Fixtures.png(), "image/png").multiPart("title", "Neuromancer")
                .multiPart("author", "William Gibson").post("/api/books").then().statusCode(201)
                .body("format", equalTo("EPUB")).body("title", equalTo("Neuromancer"))
                .body("author", equalTo("William Gibson")).body("hasCover", is(true)).extract().path("id");

        // then
        byte[] cover = as(token).get("/api/books/" + id + "/cover").then().statusCode(200).contentType("image/png")
                .extract().asByteArray();
        assertArrayEquals(Fixtures.png(), cover);
    }

    @Test
    void unsupportedFormatIsRejected() {
        // given
        String token = registerAndGetToken();

        // when / then
        as(token).multiPart("file", "notes.pdf", "hello".getBytes(), "application/pdf").post("/api/books").then()
                .statusCode(415);
    }

    @Test
    void duplicateUploadReturnsExistingBook() {
        // given
        String token = registerAndGetToken();
        byte[] pdf = Fixtures.pdf();
        String id = upload(token, "a.pdf", pdf);

        // when / then
        as(token).multiPart("file", "b.pdf", pdf, "application/octet-stream").post("/api/books").then().statusCode(200)
                .body("id", equalTo(id));
    }

    @Test
    void fileDownloadReturnsBytesWithContentTypeAndEtag() {
        // given
        String token = registerAndGetToken();
        byte[] pdf = Fixtures.pdf();
        String id = upload(token, "a.pdf", pdf);
        String sha = as(token).get("/api/books/" + id).then().extract().path("sha256");

        // when
        byte[] body = as(token).get("/api/books/" + id + "/file").then().statusCode(200).contentType("application/pdf")
                .header("ETag", "\"" + sha + "\"").extract().asByteArray();

        // then
        assertArrayEquals(pdf, body);
    }

    @Test
    void booksAreIsolatedPerUser() {
        // given
        String owner = registerAndGetToken();
        String stranger = registerAndGetToken();
        String id = upload(owner, "a.pdf", Fixtures.pdf());

        // when / then
        as(stranger).get("/api/books").then().statusCode(200).body("$", empty());
        as(stranger).get("/api/books/" + id).then().statusCode(404);
        as(stranger).get("/api/books/" + id + "/file").then().statusCode(404);
        as(stranger).delete("/api/books/" + id).then().statusCode(404);
    }

    @Test
    void patchRenamesAndDeleteRemoves() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.pdf", Fixtures.pdf());

        // when
        as(token).contentType("application/json").body(Map.of("title", "Renamed", "author", "Someone"))
                .patch("/api/books/" + id).then().statusCode(200).body("title", equalTo("Renamed"))
                .body("author", equalTo("Someone"));
        as(token).delete("/api/books/" + id).then().statusCode(204);

        // then
        as(token).get("/api/books/" + id).then().statusCode(404);
        as(token).get("/api/books/" + id + "/file").then().statusCode(404);
    }

    @Test
    void putCoverMarksBookAsHavingCover() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.pdf", Fixtures.pdf());
        as(token).get("/api/books/" + id + "/cover").then().statusCode(404);

        // when
        as(token).contentType("image/png").body(Fixtures.png()).put("/api/books/" + id + "/cover").then()
                .statusCode(204);

        // then
        as(token).get("/api/books/" + id).then().body("hasCover", is(true));
        as(token).get("/api/books/" + id + "/cover").then().statusCode(200).contentType("image/png");
    }

    @Test
    void listIsOrderedByLastReadThenNewest() {
        // given
        String token = registerAndGetToken();
        String first = upload(token, "first.pdf", Fixtures.pdf());
        String second = upload(token, "second.pdf", Fixtures.pdf());
        String third = upload(token, "third.pdf", Fixtures.pdf());
        as(token).contentType("application/json")
                .body(Map.of("locator", "page:3", "percentage", 0.1, "updatedAt", "2026-01-01T10:00:00Z"))
                .put("/api/books/" + first + "/progress").then().statusCode(200);

        // when / then
        as(token).get("/api/books").then().statusCode(200).body("id", contains(first, third, second));
    }

    @Test
    void overlongTitleIsBadRequest() {
        // given
        String token = registerAndGetToken();

        // when / then
        as(token).multiPart("file", "a.pdf", Fixtures.pdf(), "application/octet-stream")
                .multiPart("title", "x".repeat(501)).post("/api/books").then().statusCode(400);
    }

    @Test
    void coverThatIsNotAnImageIsRejected() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.pdf", Fixtures.pdf());

        // when / then
        as(token).contentType("image/png").body("<script>alert(1)</script>".getBytes())
                .put("/api/books/" + id + "/cover").then().statusCode(415);
        as(token).get("/api/books/" + id).then().body("hasCover", is(false));
    }

    @Test
    void fileResponsesForbidContentSniffing() {
        // given
        String token = registerAndGetToken();
        String id = upload(token, "a.pdf", Fixtures.pdf());

        // when / then
        as(token).get("/api/books/" + id + "/file").then().header("X-Content-Type-Options", "nosniff");
    }

    @Test
    void pdfWithoutUploadedCoverGetsItsFirstPageAsCover() {
        // given
        String token = registerAndGetToken();

        // when
        String id = as(token).multiPart("file", "real.pdf", Fixtures.renderablePdf(), "application/octet-stream")
                .post("/api/books").then().statusCode(201).body("hasCover", is(true)).extract().path("id");

        // then
        byte[] cover = as(token).get("/api/books/" + id + "/cover").then().statusCode(200).contentType("image/jpeg")
                .extract().asByteArray();
        org.junit.jupiter.api.Assertions.assertEquals((byte) 0xFF, cover[0]);
    }

    @Test
    void epubWithoutUploadedCoverUsesItsEmbeddedCover() {
        // given
        String token = registerAndGetToken();

        // when
        String id = as(token).multiPart("file", "book.epub", Fixtures.epubWithCover(), "application/octet-stream")
                .post("/api/books").then().statusCode(201).body("hasCover", is(true)).extract().path("id");

        // then
        byte[] cover = as(token).get("/api/books/" + id + "/cover").then().statusCode(200).contentType("image/png")
                .extract().asByteArray();
        assertArrayEquals(Fixtures.png(), cover);
    }
}
