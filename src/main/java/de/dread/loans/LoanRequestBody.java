package de.dread.loans;

import java.util.UUID;

public record LoanRequestBody(UUID bookId, UUID ownerId) {
}
