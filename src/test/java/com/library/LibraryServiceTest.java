package com.library;

import com.library.domain.Book;
import com.library.domain.Loan;
import com.library.domain.Patron;
import com.library.service.BookFactory;
import com.library.service.LibraryEvent;
import com.library.service.LibraryEventPublisher;
import com.library.service.LibraryService;

import java.util.ArrayList;
import java.util.List;

public final class LibraryServiceTest {
    private LibraryServiceTest() {
    }

    public static void main(String[] args) {
        List<LibraryEvent> receivedEvents = new ArrayList<>();
        LibraryEventPublisher events = new LibraryEventPublisher();
        events.addListener(receivedEvents::add);
        LibraryService library = new LibraryService(new BookFactory(), events);

        Book book = library.addBook("The Left Hand of Darkness", "Ursula K. Le Guin", "isbn-1", 1969);
        Patron patron = library.addPatron("Alex Reader", "alex@example.com");
        check(library.searchBooks("left", null, null).equals(List.of(book)), "title search should ignore case");
        check(library.inventory().get("availableBooks").equals(1), "new book should be available");

        Loan loan = library.checkout(patron.id(), book.isbn());
        check(loan.isActive(), "checkout should create an active loan");
        check(library.borrowingHistory(patron.id()).size() == 1, "history should include checkout");
        check(library.inventory().get("borrowedBooks").equals(1), "checked-out book should be counted as borrowed");
        expectConflict(() -> library.checkout(patron.id(), book.isbn()));
        expectConflict(() -> library.removeBook(book.isbn()));

        Loan returned = library.returnBook(patron.id(), book.isbn());
        check(!returned.isActive(), "return should close the loan");
        check(library.inventory().get("availableBooks").equals(1), "returned book should be available");
        check(library.borrowingHistory(patron.id()).get(0).returnedAt() != null,
                "history should retain the return timestamp");
        check(receivedEvents.stream().filter(event -> event.type() == LibraryEvent.Type.CHECKED_OUT).count() == 1,
                "checkout event should be published");
        check(receivedEvents.stream().filter(event -> event.type() == LibraryEvent.Type.RETURNED).count() == 1,
                "return event should be published");
        library.removeBook(book.isbn());
        check(library.searchBooks(null, null, null).isEmpty(), "removed book should not appear in search");
        System.out.println("LibraryServiceTest passed");
    }

    private static void expectConflict(Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected a conflict");
        } catch (LibraryService.ConflictException expected) {
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
