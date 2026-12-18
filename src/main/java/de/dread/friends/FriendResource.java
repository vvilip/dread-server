package de.dread.friends;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;

import de.dread.auth.CurrentUser;
import de.dread.stats.ActivityView;
import de.dread.stats.StatsService;
import io.quarkus.security.Authenticated;

@Path("/api/friends")
@Authenticated
public class FriendResource {

    private final FriendService friends;
    private final StatsService stats;
    private final CurrentUser currentUser;

    FriendResource(FriendService friends, StatsService stats, CurrentUser currentUser) {
        this.friends = friends;
        this.stats = stats;
        this.currentUser = currentUser;
    }

    @GET
    public FriendsView overview() {
        return friends.overview(currentUser.id());
    }

    @POST
    public Response request(@Valid @NotNull FriendRequestBody body) {
        FriendRequestOutcome outcome = friends.request(currentUser.id(), body.username());
        if (outcome.friend() != null) {
            return Response.ok(outcome.friend()).build();
        }
        return Response.status(Status.CREATED).entity(outcome.request()).build();
    }

    @POST
    @Path("/requests/{id}/accept")
    public FriendView accept(@PathParam("id") UUID id) {
        return friends.accept(currentUser.id(), id);
    }

    @DELETE
    @Path("/requests/{id}")
    public Response withdraw(@PathParam("id") UUID id) {
        friends.withdraw(currentUser.id(), id);
        return Response.noContent().build();
    }

    @DELETE
    @Path("/{userId}")
    public Response unfriend(@PathParam("userId") UUID userId) {
        friends.unfriend(currentUser.id(), userId);
        return Response.noContent().build();
    }

    @GET
    @Path("/{userId}/books")
    public List<FriendBookView> library(@PathParam("userId") UUID userId) {
        return friends.library(currentUser.id(), userId);
    }

    @GET
    @Path("/{userId}/activity")
    public ActivityView activity(@PathParam("userId") UUID userId) {
        friends.requireFriends(currentUser.id(), userId);
        return stats.activity(userId);
    }
}
