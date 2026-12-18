package com.library.service;

import com.library.domain.Book;
import com.library.domain.Loan;
import com.library.domain.Patron;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LibraryService {
    private final Map<String, Book> books = new LinkedHashMap<>();
    private final Map<String, Patron> patrons = new LinkedHashMap<>();
    private final List<Loan> loans = new ArrayList<>();
    private final BookFactory bookFactory;
    private final LibraryEventPublisher events;

    public LibraryService(BookFactory bookFactory, LibraryEventPublisher events) {
        this.bookFactory = bookFactory;
        this.events = events;
    }

    public synchronized Book addBook(String title, String author, String isbn, int publicationYear) {
        Book book = bookFactory.create(title, author, isbn, publicationYear);
        if (books.containsKey(book.isbn())) {
            throw new ConflictException("A book with this ISBN already exists");
        }
        books.put(book.isbn(), book);
        publish(LibraryEvent.Type.BOOK_ADDED, null, book.isbn());
        return book;
    }

    public synchronized Book updateBook(String isbn, String title, String author, int publicationYear) {
        requireBook(isbn);
        Book updated = bookFactory.create(title, author, isbn, publicationYear);
        books.put(isbn, updated);
        publish(LibraryEvent.Type.BOOK_UPDATED, null, isbn);
        return updated;
    }

    public synchronized void removeBook(String isbn) {
        requireBook(isbn);
        if (isBookBorrowed(isbn)) {
            throw new ConflictException("A borrowed book cannot be removed");
        }
        books.remove(isbn);
        publish(LibraryEvent.Type.BOOK_REMOVED, null, isbn);
    }

    public synchronized Book getBook(String isbn) {
        return requireBook(isbn);
    }

    public synchronized List<Book> searchBooks(String title, String author, String isbn) {
        return books.values().stream()
                .filter(book -> containsIgnoreCase(book.title(), title))
                .filter(book -> containsIgnoreCase(book.author(), author))
                .filter(book -> isbn == null || isbn.isBlank() || book.isbn().equalsIgnoreCase(isbn.trim()))
                .sorted(Comparator.comparing(Book::title, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public synchronized Patron addPatron(String name, String email) {
        Patron patron = new Patron(UUID.randomUUID().toString(), name, email);
        patrons.put(patron.id(), patron);
        publish(LibraryEvent.Type.PATRON_ADDED, patron.id(), null);
        return patron;
    }

    public synchronized Patron updatePatron(String id, String name, String email) {
        requirePatron(id);
        Patron updated = new Patron(id, name, email);
        patrons.put(id, updated);
        publish(LibraryEvent.Type.PATRON_UPDATED, id, null);
        return updated;
    }

    public synchronized Patron getPatron(String id) {
        return requirePatron(id);
    }

    public synchronized List<Patron> listPatrons() {
        return List.copyOf(patrons.values());
    }

    public synchronized Loan checkout(String patronId, String isbn) {
        requirePatron(patronId);
        requireBook(isbn);
        if (isBookBorrowed(isbn)) {
            throw new ConflictException("This book is already checked out");
        }
        Loan loan = new Loan(patronId, isbn, Instant.now(), null);
        loans.add(loan);
        publish(LibraryEvent.Type.CHECKED_OUT, patronId, isbn);
        return loan;
    }

    public synchronized Loan returnBook(String patronId, String isbn) {
        requirePatron(patronId);
        requireBook(isbn);
        for (int i = loans.size() - 1; i >= 0; i--) {
            Loan loan = loans.get(i);
            if (loan.isActive() && loan.isbn().equals(isbn)) {
                if (!loan.patronId().equals(patronId)) {
                    throw new ConflictException("This book is checked out to a different patron");
                }
                Loan returned = loan.returned(Instant.now());
                loans.set(i, returned);
                publish(LibraryEvent.Type.RETURNED, patronId, isbn);
                return returned;
            }
        }
        throw new ConflictException("This book is not currently checked out");
    }

    public synchronized List<Loan> borrowingHistory(String patronId) {
        requirePatron(patronId);
        return loans.stream().filter(loan -> loan.patronId().equals(patronId)).toList();
    }

    public synchronized Map<String, Object> inventory() {
        List<Book> available = new ArrayList<>();
        List<Book> borrowed = new ArrayList<>();
        for (Book book : books.values()) {
            (isBookBorrowed(book.isbn()) ? borrowed : available).add(book);
        }
        return Map.of("totalBooks", books.size(), "availableBooks", available.size(),
                "borrowedBooks", borrowed.size(), "available", List.copyOf(available),
                "borrowed", List.copyOf(borrowed));
    }

    private boolean isBookBorrowed(String isbn) {
        return loans.stream().anyMatch(loan -> loan.isActive() && loan.isbn().equals(isbn));
    }

    private Book requireBook(String isbn) {
        Book book = books.get(isbn);
        if (book == null) {
            throw new NotFoundException("Book not found: " + isbn);
        }
        return book;
    }

    private Patron requirePatron(String id) {
        Patron patron = patrons.get(id);
        if (patron == null) {
            throw new NotFoundException("Patron not found: " + id);
        }
        return patron;
    }

    private void publish(LibraryEvent.Type type, String patronId, String isbn) {
        events.publish(new LibraryEvent(type, patronId, isbn, Instant.now()));
    }

    private static boolean containsIgnoreCase(String value, String search) {
        return search == null || search.isBlank()
                || value.toLowerCase(java.util.Locale.ROOT).contains(search.trim().toLowerCase(java.util.Locale.ROOT));
    }

    public static final class NotFoundException extends RuntimeException {
        public NotFoundException(String message) {
            super(message);
        }
    }

    public static final class ConflictException extends RuntimeException {
        public ConflictException(String message) {
            super(message);
        }
    }
}
