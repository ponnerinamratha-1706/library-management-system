package com.library.domain;

public record Book(String title, String author, String isbn, int publicationYear) {
    public Book {
        title = requireText(title, "title");
        author = requireText(author, "author");
        isbn = requireText(isbn, "isbn");
        if (publicationYear < 1 || publicationYear > java.time.Year.now().getValue()) {
            throw new IllegalArgumentException("publicationYear must be between 1 and the current year");
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }
}
