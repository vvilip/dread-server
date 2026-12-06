package de.dread.friends;

import java.time.Instant;
import java.util.UUID;

import de.dread.auth.UserView;

public record FriendRequestView(UUID id, UserView user, Instant createdAt) {
}
