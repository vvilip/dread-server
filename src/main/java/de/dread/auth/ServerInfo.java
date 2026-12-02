package de.dread.auth;

public record ServerInfo(String name, String version, boolean registrationOpen, boolean registrationRequiresCode) {
}
