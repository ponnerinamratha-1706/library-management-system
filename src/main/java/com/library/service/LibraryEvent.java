package com.library.service;

import java.time.Instant;

public record LibraryEvent(Type type, String patronId, String isbn, Instant occurredAt) {
    public enum Type {
        BOOK_ADDED, BOOK_UPDATED, BOOK_REMOVED, PATRON_ADDED, PATRON_UPDATED, CHECKED_OUT, RETURNED
    }
}
