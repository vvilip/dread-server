package de.dread.books;

import java.io.InputStream;
import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.EntityTag;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;

import de.dread.auth.CurrentUser;
import io.quarkus.security.Authenticated;

@Path("/api/books")
@Authenticated
public class BookResource {

    private static final String NOSNIFF_HEADER = "X-Content-Type-Options";

    private final BookService books;
    private final CurrentUser currentUser;

    BookResource(BookService books, CurrentUser currentUser) {
        this.books = books;
        this.currentUser = currentUser;
    }

    @GET
    public List<BookView> list() {
        return books.views(books.shelf(currentUser.id()));
    }

    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    public Response upload(BookUpload upload) {
        UploadResult result = books.upload(currentUser.id(), upload);
        BookView view = books.view(new ShelfEntry(result.book(), result.book(), true));
        if (!result.created()) {
            return Response.ok(view).build();
        }
        return Response.created(URI.create("/api/books/" + view.id())).entity(view).build();
    }

    @GET
    @Path("/{id}")
    public BookView get(@PathParam("id") UUID id) {
        return books.view(books.get(currentUser.id(), id));
    }

    @PATCH
    @Path("/{id}")
    public BookView patch(@PathParam("id") UUID id, @Valid @NotNull BookPatch patch) {
        return books.view(books.patch(currentUser.id(), id, patch));
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") UUID id) {
        books.delete(currentUser.id(), id);
        return Response.noContent().build();
    }

    @GET
    @Path("/{id}/file")
    public Response file(@PathParam("id") UUID id) {
        StoredFile file = books.file(currentUser.id(), id);
        return Response.ok(file.path().toFile(), file.mediaType()).tag(new EntityTag(file.etag()))
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=31536000, immutable")
                .header(NOSNIFF_HEADER, "nosniff").build();
    }

    @GET
    @Path("/{id}/cover")
    public Response cover(@PathParam("id") UUID id) {
        StoredFile cover = books.cover(currentUser.id(), id);
        return Response.ok(cover.path().toFile(), cover.mediaType())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-cache").header(NOSNIFF_HEADER, "nosniff").build();
    }

    @PUT
    @Path("/{id}/cover")
    @Consumes({ "image/jpeg", "image/png", "image/webp" })
    public Response replaceCover(@PathParam("id") UUID id, InputStream image) {
        books.replaceCover(currentUser.id(), id, image);
        return Response.noContent().build();
    }

    @GET
    @Path("/{id}/progress")
    public ProgressView progress(@PathParam("id") UUID id) {
        return books.progress(currentUser.id(), id);
    }

    @PUT
    @Path("/{id}/progress")
    public Response updateProgress(@PathParam("id") UUID id, @Valid @NotNull ProgressView progress) {
        ProgressUpdate update = books.updateProgress(currentUser.id(), id, progress);
        Status status = update.accepted() ? Status.OK : Status.CONFLICT;
        return Response.status(status).entity(update.progress()).build();
    }
}
