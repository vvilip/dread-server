package de.dread.loans;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.PersistenceException;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.core.Response.Status;

import de.dread.auth.User;
import de.dread.auth.UserView;
import de.dread.books.Book;
import de.dread.common.ApiErrors;
import de.dread.common.Constraints;
import de.dread.friends.Friendship;

@ApplicationScoped
public class LoanService {

    private final Loan.Repo loans;
    private final Book.Repo books;
    private final User.Repo users;
    private final Friendship.Repo friendships;

    LoanService(Loan.Repo loans, Book.Repo books, User.Repo users, Friendship.Repo friendships) {
        this.loans = loans;
        this.books = books;
        this.users = users;
        this.friendships = friendships;
    }

    @Transactional
    public LoansView overview(UUID userId) {
        List<Loan> all = loans.involving(userId);
        if (all.isEmpty()) {
            return new LoansView(List.of(), List.of());
        }
        Map<UUID, UserView> people = users
                .withIds(all.stream().flatMap(loan -> Stream.of(loan.ownerId, loan.borrowerId)).distinct().toList())
                .stream().collect(Collectors.toMap(user -> user.id, UserView::of));
        List<UUID> bookIds = all.stream().map(loan -> loan.bookId).filter(Objects::nonNull).distinct().toList();
        Map<UUID, Book> titles = bookIds.isEmpty() ? Map.of()
                : books.withIds(bookIds).stream().collect(Collectors.toMap(book -> book.id, Function.identity()));
        Function<Loan, LoanView> view = loan -> view(loan, people, titles);
        return new LoansView(all.stream().filter(loan -> loan.ownerId.equals(userId)).map(view).toList(),
                all.stream().filter(loan -> loan.borrowerId.equals(userId)).map(view).toList());
    }

    @Transactional
    public LoanView request(UUID userId, LoanRequestBody body) {
        if ((body.bookId() == null) == (body.ownerId() == null)) {
            throw ApiErrors.of(Status.BAD_REQUEST, "send either bookId or ownerId");
        }
        Loan loan = body.bookId() != null ? bookLoan(userId, body.bookId()) : libraryLoan(userId, body.ownerId());
        try {
            loans.persistAndFlush(loan);
        } catch (PersistenceException e) {
            if (Constraints.violated(e)) {
                throw ApiErrors.of(Status.CONFLICT, "already requested");
            }
            throw e;
        }
        return single(loan);
    }

    @Transactional
    public LoanView accept(UUID userId, UUID loanId) {
        Loan loan = loans.findById(loanId);
        if (loan == null || loan.active() || !loan.ownerId.equals(userId) || !areFriends(userId, loan.borrowerId)) {
            throw ApiErrors.notFound();
        }
        loan.accept();
        return single(loan);
    }

    @Transactional
    public void remove(UUID userId, UUID loanId) {
        Loan loan = loans.findById(loanId);
        if (loan == null || !loan.ownerId.equals(userId) && !loan.borrowerId.equals(userId)) {
            throw ApiErrors.notFound();
        }
        loans.delete(loan);
    }

    private Loan bookLoan(UUID userId, UUID bookId) {
        Book book = books.findById(bookId);
        if (book != null && book.ownerId.equals(userId)) {
            throw ApiErrors.of(Status.BAD_REQUEST, "you already own this book");
        }
        if (book == null || book.privateBook || !areFriends(userId, book.ownerId)) {
            throw ApiErrors.notFound();
        }
        if (loans.forBook(userId, bookId).isPresent()) {
            throw ApiErrors.of(Status.CONFLICT, "already requested");
        }
        return Loan.request(book.ownerId, userId, book.id);
    }

    private Loan libraryLoan(UUID userId, UUID ownerId) {
        if (ownerId.equals(userId)) {
            throw ApiErrors.of(Status.BAD_REQUEST, "this is your own library");
        }
        if (!areFriends(userId, ownerId)) {
            throw ApiErrors.notFound();
        }
        if (loans.forLibrary(userId, ownerId).isPresent()) {
            throw ApiErrors.of(Status.CONFLICT, "already requested");
        }
        return Loan.request(ownerId, userId, null);
    }

    private boolean areFriends(UUID a, UUID b) {
        return friendships.between(a, b).filter(Friendship::accepted).isPresent();
    }

    private LoanView single(Loan loan) {
        Map<UUID, UserView> people = users.withIds(List.of(loan.ownerId, loan.borrowerId)).stream()
                .collect(Collectors.toMap(user -> user.id, UserView::of));
        Map<UUID, Book> titles = loan.bookId == null ? Map.of() : Map.of(loan.bookId, books.findById(loan.bookId));
        return view(loan, people, titles);
    }

    private static LoanView view(Loan loan, Map<UUID, UserView> people, Map<UUID, Book> titles) {
        Book book = loan.bookId == null ? null : titles.get(loan.bookId);
        LoanBookView bookView = book == null ? null
                : new LoanBookView(book.id, book.title, book.author, book.format, book.coverType != null);
        return new LoanView(loan.id, people.get(loan.ownerId), people.get(loan.borrowerId), bookView, loan.status,
                loan.createdAt, loan.acceptedAt);
    }
}
