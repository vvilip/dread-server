package de.dread.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record Registration(@NotNull @Pattern(regexp = "[a-zA-Z0-9_.-]{3,32}") String username,
        @NotNull @Size(min = 8, max = 200) String password, @Size(max = 200) String registrationCode) {

    Credentials credentials() {
        return new Credentials(username, password);
    }
}
