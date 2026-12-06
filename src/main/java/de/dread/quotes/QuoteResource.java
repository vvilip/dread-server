package de.dread.quotes;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;

import de.dread.auth.CurrentUser;
import io.quarkus.security.Authenticated;

@Path("/api/quotes")
@Authenticated
public class QuoteResource {

    private final QuoteService quotes;
    private final CurrentUser currentUser;

    QuoteResource(QuoteService quotes, CurrentUser currentUser) {
        this.quotes = quotes;
        this.currentUser = currentUser;
    }

    @GET
    public List<QuoteView> list(@QueryParam("bookId") UUID bookId) {
        return quotes.list(currentUser.id(), bookId);
    }

    @POST
    public Response save(@Valid @NotNull QuoteBody body) {
        QuoteView quote = quotes.save(currentUser.id(), body);
        return Response.created(URI.create("/api/quotes/" + quote.id())).entity(quote).build();
    }

    @PATCH
    @Path("/{id}")
    public QuoteView updateNote(@PathParam("id") UUID id, @Valid @NotNull QuotePatch patch) {
        return quotes.updateNote(currentUser.id(), id, patch);
    }

    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") UUID id) {
        quotes.delete(currentUser.id(), id);
        return Response.noContent().build();
    }
}
