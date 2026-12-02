package de.dread.stats;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response.Status;

import de.dread.auth.CurrentUser;
import de.dread.common.ApiErrors;
import io.quarkus.security.Authenticated;

@Path("/api/stats")
@Authenticated
public class StatsResource {

    private final StatsService stats;
    private final CurrentUser currentUser;

    StatsResource(StatsService stats, CurrentUser currentUser) {
        this.stats = stats;
        this.currentUser = currentUser;
    }

    @GET
    public StatsView stats(@QueryParam("from") String from, @QueryParam("to") String to) {
        return stats.stats(currentUser.id(), parse(from), parse(to));
    }

    private static LocalDate parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw ApiErrors.of(Status.BAD_REQUEST, "dates must be formatted as YYYY-MM-DD");
        }
    }
}
