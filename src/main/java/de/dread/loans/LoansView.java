package de.dread.loans;

import java.util.List;

public record LoansView(List<LoanView> incoming, List<LoanView> outgoing) {
}
