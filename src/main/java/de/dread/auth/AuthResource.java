package de.dread.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;

import de.dread.common.ApiErrors;
import io.quarkus.security.Authenticated;
import io.vertx.core.http.HttpServerRequest;

@Path("/api/auth")
public class AuthResource {

    private final AccountService accounts;
    private final TokenService tokens;
    private final CurrentUser currentUser;

    AuthResource(AccountService accounts, TokenService tokens, CurrentUser currentUser) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.currentUser = currentUser;
    }

    @POST
    @Path("/register")
    public Response register(@Valid @NotNull Registration registration) {
        User user = accounts.register(registration);
        return Response.status(Status.CREATED).entity(new AuthResponse(tokens.issue(user), UserView.of(user))).build();
    }

    @POST
    @Path("/login")
    public AuthResponse login(@Valid @NotNull Credentials credentials) {
        User user = accounts.authenticate(credentials)
                .orElseThrow(() -> ApiErrors.of(Status.UNAUTHORIZED, "invalid username or password"));
        return new AuthResponse(tokens.issue(user), UserView.of(user));
    }

    @POST
    @Path("/logout")
    @Authenticated
    public Response logout(HttpServerRequest request) {
        BearerToken.from(request).ifPresent(tokens::revoke);
        return Response.noContent().build();
    }

    @GET
    @Path("/me")
    @Authenticated
    public UserView me() {
        return UserView.of(accounts.get(currentUser.id()));
    }
}
