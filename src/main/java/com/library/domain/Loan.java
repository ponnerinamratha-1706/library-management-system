package com.library.domain;

import java.time.Instant;

public record Loan(String patronId, String isbn, Instant borrowedAt, Instant returnedAt) {
    public Loan {
        if (patronId == null || isbn == null || borrowedAt == null) {
            throw new IllegalArgumentException("patronId, isbn, and borrowedAt are required");
        }
    }

    public boolean isActive() {
        return returnedAt == null;
    }

    public Loan returned(Instant at) {
        if (!isActive()) {
            throw new IllegalStateException("Loan has already been returned");
        }
        return new Loan(patronId, isbn, borrowedAt, at);
    }
}
