package de.dread.loans;

import java.time.Instant;
import java.util.UUID;

import de.dread.auth.UserView;

public record LoanView(UUID id, UserView owner, UserView borrower, LoanBookView book, LoanStatus status,
        Instant createdAt, Instant acceptedAt) {
}
