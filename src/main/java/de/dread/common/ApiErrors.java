package de.dread.common;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

public final class ApiErrors {

    private ApiErrors() {
    }

    public static WebApplicationException of(Response.Status status, String message) {
        return new WebApplicationException(
                Response.status(status).type(MediaType.APPLICATION_JSON_TYPE).entity(new ErrorBody(message)).build());
    }

    public static WebApplicationException notFound() {
        return of(Response.Status.NOT_FOUND, "not found");
    }
}
