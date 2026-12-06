package de.dread.friends;

import java.util.List;

public record FriendsView(List<FriendView> friends, List<FriendRequestView> incoming,
        List<FriendRequestView> outgoing) {
}
