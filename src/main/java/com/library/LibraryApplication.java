package com.library;

import com.library.api.LibraryApi;
import com.library.service.BookFactory;
import com.library.service.LibraryEvent;
import com.library.service.LibraryEventPublisher;
import com.library.service.LibraryService;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.logging.Logger;

public final class LibraryApplication {
    private static final Logger LOGGER = Logger.getLogger(LibraryApplication.class.getName());

    private LibraryApplication() {
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("LIBRARY_PORT", "8080"));
        LibraryEventPublisher events = new LibraryEventPublisher();
        events.addListener(event -> LOGGER.info(() -> "Library event: " + event.type()
                + ", patronId=" + event.patronId() + ", isbn=" + event.isbn()
                + ", occurredAt=" + event.occurredAt()));
        LibraryService service = new LibraryService(new BookFactory(), events);
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api", new LibraryApi(service));
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(
                Math.max(4, Runtime.getRuntime().availableProcessors())));
        server.start();
        LOGGER.info("Library API listening on http://localhost:" + port);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
    }
}
