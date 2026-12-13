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
import static org.hamcrest.Matchers.nullValue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import de.dread.support.Fixtures;
import de.dread.support.TestUser;
import io.quarkus.test.junit.QuarkusTest;
import io.restassured.response.Response;

@QuarkusTest
class LoanResourceTest {

    private TestUser owner;
    private TestUser borrower;
    private String bookId;

    @BeforeEach
    void setUp() {
        owner = registerUser();
        borrower = registerUser();
        bookId = uploadPdf(owner.token());
        befriend(owner, borrower);
    }

    private Response requestBook(TestUser from, String id) {
        return as(from.token()).contentType("application/json").body(Map.of("bookId", id)).post("/api/loans");
    }

    private Response requestLibrary(TestUser from, String ownerId) {
        return as(from.token()).contentType("application/json").body(Map.of("ownerId", ownerId)).post("/api/loans");
    }

    private String borrowBook() {
        String loanId = requestBook(borrower, bookId).then().statusCode(201).extract().path("id");
        as(owner.token()).post("/api/loans/" + loanId + "/accept").then().statusCode(200);
        return loanId;
    }

    private Response putProgress(TestUser user, String locator, String updatedAt) {
        return as(user.token()).contentType("application/json")
                .body(Map.of("locator", locator, "percentage", 0.5, "updatedAt", updatedAt, "device", "Phone"))
                .put("/api/books/" + bookId + "/progress");
    }

    @Test
    void bookRequestShowsUpForBothSides() {
        // when
        String loanId = requestBook(borrower, bookId).then().statusCode(201).body("status", equalTo("PENDING"))
                .body("book.id", equalTo(bookId)).body("owner.username", equalTo(owner.username()))
                .body("borrower.username", equalTo(borrower.username())).extract().path("id");

        // then
        as(owner.token()).get("/api/loans").then().statusCode(200).body("incoming.id", contains(loanId))
                .body("outgoing", empty());
        as(borrower.token()).get("/api/loans").then().statusCode(200).body("outgoing.id", contains(loanId))
                .body("incoming", empty());
    }

    @Test
    void pendingRequestGrantsNoAccess() {
        // given
        requestBook(borrower, bookId).then().statusCode(201);

        // when / then
        as(borrower.token()).get("/api/books/" + bookId + "/file").then().statusCode(404);
        as(borrower.token()).get("/api/books").then().body("id", not(hasItem(bookId)));
    }

    @Test
    void acceptedLoanPutsBookIntoBorrowersLibrary() {
        // when
        borrowBook();

        // then
        as(borrower.token()).get("/api/books").then().body("id", contains(bookId))
                .body("[0].owner.username", equalTo(owner.username())).body("[0].status", equalTo("PLANNED"));
        as(borrower.token()).get("/api/books/" + bookId + "/file").then().statusCode(200);
        as(owner.token()).get("/api/books").then().body("[0].owner", nullValue());
    }

    @Test
    void borrowerSharesTheLocationsOfABorrowedEpub() {
        // given
        bookId = as(owner.token()).multiPart("file", "a.epub", Fixtures.epub(), "application/octet-stream")
                .post("/api/books").then().statusCode(201).extract().path("id");
        borrowBook();
        List<String> locations = List.of("epubcfi(/6/2!/4/1:0)");

        // when
        as(borrower.token()).contentType("application/json").body(locations).put("/api/books/" + bookId + "/locations")
                .then().statusCode(204);

        // then
        as(owner.token()).get("/api/books/" + bookId + "/locations").then().statusCode(200).body("$",
                contains(locations.toArray()));
    }

    @Test
    void borrowerKeepsOwnProgressAndStatus() {
        // given
        borrowBook();
        putProgress(owner, "page:3", "2026-11-25T10:00:00Z").then().statusCode(200);

        // when
        putProgress(borrower, "page:40", "2026-11-25T09:00:00Z").then().statusCode(200);
        as(borrower.token()).contentType("application/json").body(Map.of("status", "DONE"))
                .patch("/api/books/" + bookId).then().statusCode(200).body("status", equalTo("DONE"));

        // then
        as(borrower.token()).get("/api/books/" + bookId + "/progress").then().body("locator", equalTo("page:40"));
        as(owner.token()).get("/api/books/" + bookId + "/progress").then().body("locator", equalTo("page:3"));
        as(owner.token()).get("/api/books/" + bookId).then().body("status", equalTo("READING"));
    }

    @Test
    void borrowerDoesNotChangeTheOwnersPageCount() {
        // given
        borrowBook();

        // when
        as(borrower.token())
                .contentType("application/json").body(Map.of("locator", "page:2", "percentage", 0.1, "updatedAt",
                        "2026-11-25T09:00:00Z", "page", 2, "totalPages", 9999))
                .put("/api/books/" + bookId + "/progress").then().statusCode(200);

        // then
        as(owner.token()).get("/api/books/" + bookId).then().body("pageCount", nullValue());
    }

    @Test
    void borrowerCannotRenameDeleteOrReplaceCover() {
        // given
        borrowBook();

        // when / then
        as(borrower.token()).contentType("application/json").body(Map.of("title", "Mine now"))
                .patch("/api/books/" + bookId).then().statusCode(403);
        as(borrower.token()).delete("/api/books/" + bookId).then().statusCode(403);
        as(borrower.token()).contentType("image/png").body(Fixtures.png()).put("/api/books/" + bookId + "/cover").then()
                .statusCode(403);
        as(owner.token()).get("/api/books/" + bookId).then().statusCode(200).body("title", equalTo("book"));
    }

    @Test
    void ownerCanRevokeALoan() {
        // given
        String loanId = borrowBook();

        // when
        as(owner.token()).delete("/api/loans/" + loanId).then().statusCode(204);

        // then
        as(borrower.token()).get("/api/books/" + bookId + "/file").then().statusCode(404);
        as(borrower.token()).get("/api/books").then().body("$", empty());
    }

    @Test
    void borrowerCanReturnABook() {
        // given
        String loanId = borrowBook();

        // when
        as(borrower.token()).delete("/api/loans/" + loanId).then().statusCode(204);

        // then
        as(borrower.token()).get("/api/books/" + bookId).then().statusCode(404);
        as(owner.token()).get("/api/loans").then().body("incoming", empty());
    }

    @Test
    void progressSurvivesBorrowingAgain() {
        // given
        String loanId = borrowBook();
        putProgress(borrower, "page:40", "2026-11-25T09:00:00Z").then().statusCode(200);
        as(borrower.token()).delete("/api/loans/" + loanId).then().statusCode(204);

        // when
        borrowBook();

        // then
        as(borrower.token()).get("/api/books/" + bookId + "/progress").then().body("locator", equalTo("page:40"));
    }

    @Test
    void onlyTheOwnerCanAccept() {
        // given
        String loanId = requestBook(borrower, bookId).then().statusCode(201).extract().path("id");

        // when / then
        as(borrower.token()).post("/api/loans/" + loanId + "/accept").then().statusCode(404);
    }

    @Test
    void strangersCannotTouchALoan() {
        // given
        String loanId = requestBook(borrower, bookId).then().statusCode(201).extract().path("id");
        TestUser mallory = registerUser();

        // when / then
        as(mallory.token()).delete("/api/loans/" + loanId).then().statusCode(404);
    }

    @Test
    void cannotBorrowFromAStranger() {
        // given
        TestUser stranger = registerUser();
        String strangerBook = uploadPdf(stranger.token());

        // when / then
        requestBook(borrower, strangerBook).then().statusCode(404);
        requestLibrary(borrower, stranger.id()).then().statusCode(404);
    }

    @Test
    void cannotBorrowYourOwnBook() {
        // when / then
        requestBook(owner, bookId).then().statusCode(400);
    }

    @Test
    void repeatedRequestIsConflict() {
        // given
        requestBook(borrower, bookId).then().statusCode(201);

        // when / then
        requestBook(borrower, bookId).then().statusCode(409);
    }

    @Test
    void requestNeedsExactlyOneTarget() {
        // when / then
        as(borrower.token()).contentType("application/json").body(Map.of()).post("/api/loans").then().statusCode(400);
        as(borrower.token()).contentType("application/json").body(Map.of("bookId", bookId, "ownerId", owner.id()))
                .post("/api/loans").then().statusCode(400);
    }

    @Test
    void libraryLoanCoversExistingAndFutureBooks() {
        // given
        String loanId = requestLibrary(borrower, owner.id()).then().statusCode(201).body("book", nullValue()).extract()
                .path("id");
        as(owner.token()).post("/api/loans/" + loanId + "/accept").then().statusCode(200).body("status",
                equalTo("ACTIVE"));

        // when
        String later = uploadPdf(owner.token());

        // then
        as(borrower.token()).get("/api/books/" + bookId + "/file").then().statusCode(200);
        as(borrower.token()).get("/api/books/" + later + "/file").then().statusCode(200);
    }

    @Test
    void friendLibraryShowsBorrowState() {
        // given
        String other = uploadPdf(owner.token());
        String loanId = requestBook(borrower, bookId).then().statusCode(201).extract().path("id");

        // then
        as(borrower.token()).get("/api/friends/" + owner.id() + "/books").then()
                .body("find { it.id == '" + bookId + "' }.access", equalTo("REQUESTED"))
                .body("find { it.id == '" + other + "' }.access", equalTo("NONE"));

        // when
        as(owner.token()).post("/api/loans/" + loanId + "/accept").then().statusCode(200);

        // then
        as(borrower.token()).get("/api/friends/" + owner.id() + "/books").then()
                .body("find { it.id == '" + bookId + "' }.access", equalTo("BORROWED"));
    }

    @Test
    void friendsCanSeeCoversButStrangersCannot() {
        // given
        String covered = as(owner.token()).multiPart("file", "c.epub", Fixtures.epubWithCover(), "application/epub+zip")
                .post("/api/books").then().statusCode(201).extract().path("id");
        TestUser stranger = registerUser();

        // when / then
        as(borrower.token()).get("/api/books/" + covered + "/cover").then().statusCode(200);
        as(stranger.token()).get("/api/books/" + covered + "/cover").then().statusCode(404);
    }

    @Test
    void unfriendingEndsLoans() {
        // given
        borrowBook();

        // when
        as(owner.token()).delete("/api/friends/" + borrower.id()).then().statusCode(204);

        // then
        as(borrower.token()).get("/api/books/" + bookId + "/file").then().statusCode(404);
        as(borrower.token()).get("/api/loans").then().body("outgoing", empty());
    }
}
