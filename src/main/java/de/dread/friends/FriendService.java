package de.dread.friends;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.Response.Status;

import de.dread.auth.User;
import de.dread.auth.UserView;
import de.dread.books.Book;
import de.dread.common.ApiErrors;
import de.dread.common.Constraints;
import de.dread.loans.Loan;

@ApplicationScoped
public class FriendService {

    private final Friendship.Repo friendships;
    private final User.Repo users;
    private final Book.Repo books;
    private final Loan.Repo loans;

    FriendService(Friendship.Repo friendships, User.Repo users, Book.Repo books, Loan.Repo loans) {
        this.friendships = friendships;
        this.users = users;
        this.books = books;
        this.loans = loans;
    }

    @Transactional
    public FriendsView overview(UUID userId) {
        List<Friendship> all = friendships.involving(userId);
        Map<UUID, User> others = usersById(all.stream().map(friendship -> friendship.other(userId)).toList());
        var friends = new ArrayList<FriendView>();
        var incoming = new ArrayList<FriendRequestView>();
        var outgoing = new ArrayList<FriendRequestView>();
        for (Friendship friendship : all) {
            User other = others.get(friendship.other(userId));
            if (friendship.accepted()) {
                friends.add(new FriendView(other.id, other.username, friendship.acceptedAt));
            } else if (friendship.addresseeId.equals(userId)) {
                incoming.add(requestView(friendship, other));
            } else {
                outgoing.add(requestView(friendship, other));
            }
        }
        friends.sort((a, b) -> a.username().compareTo(b.username()));
        return new FriendsView(friends, incoming, outgoing);
    }

    @Transactional
    public FriendRequestOutcome request(UUID userId, String username) {
        User other = users.findByUsername(username.strip().toLowerCase(Locale.ROOT)).orElseThrow(ApiErrors::notFound);
        if (other.id.equals(userId)) {
            throw ApiErrors.of(Status.BAD_REQUEST, "you cannot befriend yourself");
        }
        var existing = friendships.between(userId, other.id);
        if (existing.isPresent()) {
            Friendship friendship = existing.get();
            if (friendship.accepted() || friendship.requesterId.equals(userId)) {
                throw ApiErrors.of(Status.CONFLICT, "already friends or requested");
            }
            friendship.accept();
            return new FriendRequestOutcome(null, new FriendView(other.id, other.username, friendship.acceptedAt));
        }
        Friendship created = Friendship.request(userId, other.id);
        try {
            friendships.persistAndFlush(created);
        } catch (PersistenceException e) {
            if (Constraints.violated(e)) {
                throw ApiErrors.of(Status.CONFLICT, "already friends or requested");
            }
            throw e;
        }
        return new FriendRequestOutcome(requestView(created, other), null);
    }

    @Transactional
    public FriendView accept(UUID userId, UUID requestId) {
        Friendship friendship = friendships.findById(requestId);
        if (friendship == null || friendship.accepted() || !friendship.addresseeId.equals(userId)) {
            throw ApiErrors.notFound();
        }
        friendship.accept();
        User other = users.findById(friendship.requesterId);
        return new FriendView(other.id, other.username, friendship.acceptedAt);
    }

    @Transactional
    public void withdraw(UUID userId, UUID requestId) {
        Friendship friendship = friendships.findById(requestId);
        if (friendship == null || friendship.accepted() || !friendship.involves(userId)) {
            throw ApiErrors.notFound();
        }
        friendships.delete(friendship);
    }

    @Transactional
    public void unfriend(UUID userId, UUID friendId) {
        Friendship friendship = friendships.between(userId, friendId).filter(Friendship::accepted)
                .orElseThrow(ApiErrors::notFound);
        friendships.delete(friendship);
        loans.deleteBetween(userId, friendId);
    }

    @Transactional
    public void requireFriends(UUID userId, UUID friendId) {
        friendships.between(userId, friendId).filter(Friendship::accepted).orElseThrow(ApiErrors::notFound);
    }

    @Transactional
    public List<FriendBookView> library(UUID userId, UUID friendId) {
        requireFriends(userId, friendId);
        List<Loan> mine = loans.fromOwner(userId, friendId);
        return books.sharedBy(friendId).stream().map(book -> new FriendBookView(book.id, book.title, book.author,
                book.format, book.coverType != null, book.pageCount, lendingState(book, mine))).toList();
    }

    private static LendingState lendingState(Book book, List<Loan> loans) {
        LendingState state = LendingState.NONE;
        for (Loan loan : loans) {
            if (loan.bookId != null && !loan.bookId.equals(book.id)) {
                continue;
            }
            if (loan.active()) {
                return LendingState.BORROWED;
            }
            state = LendingState.REQUESTED;
        }
        return state;
    }

    private static FriendRequestView requestView(Friendship friendship, User other) {
        return new FriendRequestView(friendship.id, UserView.of(other), friendship.createdAt);
    }

    private Map<UUID, User> usersById(List<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return users.withIds(ids).stream().collect(Collectors.toMap(user -> user.id, Function.identity()));
    }
}
