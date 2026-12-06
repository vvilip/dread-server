package de.dread.friends;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record FriendRequestBody(@NotBlank @Size(max = 32) String username) {
}
