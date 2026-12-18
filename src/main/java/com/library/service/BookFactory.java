package com.library.service;

import com.library.domain.Book;

public final class BookFactory {
    public Book create(String title, String author, String isbn, int publicationYear) {
        return new Book(title, author, isbn, publicationYear);
    }
}
