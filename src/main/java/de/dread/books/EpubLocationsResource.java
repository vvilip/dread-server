package de.dread.books;

import java.util.List;
import java.util.UUID;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import de.dread.auth.CurrentUser;
import io.quarkus.security.Authenticated;

@Path("/api/books/{id}/locations")
@Authenticated
public class EpubLocationsResource {

    private final EpubLocationsService locations;
    private final CurrentUser currentUser;

    EpubLocationsResource(EpubLocationsService locations, CurrentUser currentUser) {
        this.locations = locations;
        this.currentUser = currentUser;
    }

    @GET
    public Response get(@PathParam("id") UUID id) {
        return Response.ok(locations.locations(currentUser.id(), id).toFile(), MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "private, no-cache").build();
    }

    @PUT
    @Consumes(MediaType.APPLICATION_JSON)
    public Response put(@PathParam("id") UUID id, List<String> body) {
        locations.save(currentUser.id(), id, body);
        return Response.noContent().build();
    }
}
