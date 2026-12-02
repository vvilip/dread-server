package de.dread.auth;

public record AuthResponse(String token, UserView user) {
}
