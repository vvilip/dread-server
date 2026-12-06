package de.dread.friends;

import java.time.Instant;
import java.util.UUID;

public record FriendView(UUID id, String username, Instant since) {
}
