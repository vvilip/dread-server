package de.dread.auth;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import de.dread.DreadConfig;

@Path("/api/info")
public class InfoResource {

    private final AccountService accounts;
    private final DreadConfig config;

    InfoResource(AccountService accounts, DreadConfig config) {
        this.accounts = accounts;
        this.config = config;
    }

    @GET
    public ServerInfo info() {
        return new ServerInfo("dread", config.version(), accounts.registrationOpen(),
                accounts.registrationRequiresCode());
    }
}
