package de.dread.auth;

import java.util.UUID;

public record UserView(UUID id, String username) {

    public static UserView of(User user) {
        return new UserView(user.id, user.username);
    }
}
