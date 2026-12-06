package de.dread.loans;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Response;

import de.dread.auth.CurrentUser;
import io.quarkus.security.Authenticated;

@Path("/api/loans")
@Authenticated
public class LoanResource {

    private final LoanService loans;
    private final CurrentUser currentUser;

    LoanResource(LoanService loans, CurrentUser currentUser) {
        this.loans = loans;
        this.currentUser = currentUser;
    }

    @GET
    public LoansView overview() {
        return loans.overview(currentUser.id());
    }

    @POST
    public Response request(@NotNull LoanRequestBody body) {
        LoanView loan = loans.request(currentUser.id(), body);
        return Response.created(URI.create("/api/loans/" + loan.id())).entity(loan).build();
    }

    @POST
    @Path("/{id}/accept")
    public LoanView accept(@PathParam("id") UUID id) {
        return loans.accept(currentUser.id(), id);
    }

    @DELETE
    @Path("/{id}")
    public Response remove(@PathParam("id") UUID id) {
        loans.remove(currentUser.id(), id);
        return Response.noContent().build();
    }
}
