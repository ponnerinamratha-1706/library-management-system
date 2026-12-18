package com.library.api;

import com.library.domain.Book;
import com.library.domain.Loan;
import com.library.domain.Patron;
import com.library.service.LibraryService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LibraryApi implements HttpHandler {
    private static final Logger LOGGER = Logger.getLogger(LibraryApi.class.getName());
    private static final int MAX_REQUEST_BYTES = 1_048_576;
    private final LibraryService library;

    public LibraryApi(LibraryService library) {
        this.library = library;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            dispatch(exchange);
        } catch (LibraryService.NotFoundException exception) {
            sendError(exchange, 404, exception.getMessage());
        } catch (LibraryService.ConflictException exception) {
            sendError(exchange, 409, exception.getMessage());
        } catch (IllegalArgumentException exception) {
            sendError(exchange, 400, exception.getMessage());
        } catch (MethodNotAllowedException exception) {
            sendError(exchange, 405, exception.getMessage());
        } catch (RequestTooLargeException exception) {
            sendError(exchange, 413, exception.getMessage());
        } catch (Exception exception) {
            LOGGER.log(Level.SEVERE, "Unexpected API error", exception);
            sendError(exchange, 500, "Internal server error");
        } finally {
            exchange.close();
        }
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        String[] parts = Arrays.stream(exchange.getRequestURI().getRawPath().split("/"))
                .filter(part -> !part.isEmpty())
                .map(LibraryApi::decodePath)
                .toArray(String[]::new);
        if (parts.length < 2 || !parts[0].equals("api")) {
            sendError(exchange, 404, "Endpoint not found");
            return;
        }

        String method = exchange.getRequestMethod();
        String resource = parts[1];
        if (resource.equals("books")) {
            books(exchange, method, parts);
        } else if (resource.equals("patrons")) {
            patrons(exchange, method, parts);
        } else if (resource.equals("loans") && parts.length == 2) {
            requireMethod(method, "POST");
            Map<String, Object> body = body(exchange);
            Loan loan = library.checkout(text(body, "patronId"), text(body, "isbn"));
            sendJson(exchange, 201, loan);
        } else if (resource.equals("returns") && parts.length == 2) {
            requireMethod(method, "POST");
            Map<String, Object> body = body(exchange);
            Loan loan = library.returnBook(text(body, "patronId"), text(body, "isbn"));
            sendJson(exchange, 200, loan);
        } else if (resource.equals("inventory") && parts.length == 2) {
            requireMethod(method, "GET");
            sendJson(exchange, 200, library.inventory());
        } else {
            sendError(exchange, 404, "Endpoint not found");
        }
    }

    private void books(HttpExchange exchange, String method, String[] parts) throws IOException {
        if (parts.length == 2) {
            if (method.equals("GET")) {
                Map<String, String> query = query(exchange);
                sendJson(exchange, 200, library.searchBooks(query.get("title"), query.get("author"), query.get("isbn")));
            } else if (method.equals("POST")) {
                Map<String, Object> body = body(exchange);
                sendJson(exchange, 201, library.addBook(text(body, "title"), text(body, "author"),
                        text(body, "isbn"), integer(body, "publicationYear")));
            } else {
                throw new MethodNotAllowedException();
            }
            return;
        }
        if (parts.length != 3) {
            sendError(exchange, 404, "Endpoint not found");
            return;
        }
        String isbn = parts[2];
        switch (method) {
            case "GET" -> sendJson(exchange, 200, library.getBook(isbn));
            case "PUT" -> {
                Map<String, Object> body = body(exchange);
                sendJson(exchange, 200, library.updateBook(isbn, text(body, "title"),
                        text(body, "author"), integer(body, "publicationYear")));
            }
            case "DELETE" -> {
                library.removeBook(isbn);
                sendEmpty(exchange, 204);
            }
            default -> throw new MethodNotAllowedException();
        }
    }

    private void patrons(HttpExchange exchange, String method, String[] parts) throws IOException {
        if (parts.length == 2) {
            if (method.equals("GET")) {
                sendJson(exchange, 200, library.listPatrons());
            } else if (method.equals("POST")) {
                Map<String, Object> body = body(exchange);
                sendJson(exchange, 201, library.addPatron(text(body, "name"), text(body, "email")));
            } else {
                throw new MethodNotAllowedException();
            }
            return;
        }
        if (parts.length == 4 && parts[3].equals("history")) {
            requireMethod(method, "GET");
            sendJson(exchange, 200, library.borrowingHistory(parts[2]));
            return;
        }
        if (parts.length != 3) {
            sendError(exchange, 404, "Endpoint not found");
            return;
        }
        switch (method) {
            case "GET" -> sendJson(exchange, 200, library.getPatron(parts[2]));
            case "PUT" -> {
                Map<String, Object> body = body(exchange);
                sendJson(exchange, 200, library.updatePatron(parts[2], text(body, "name"), text(body, "email")));
            }
            default -> throw new MethodNotAllowedException();
        }
    }

    private static Map<String, Object> body(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(MAX_REQUEST_BYTES + 1);
        if (bytes.length > MAX_REQUEST_BYTES) {
            throw new RequestTooLargeException();
        }
        Object parsed = Json.parse(new String(bytes, StandardCharsets.UTF_8));
        if (!(parsed instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("Request body must be a JSON object");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    private static Map<String, String> query(HttpExchange exchange) {
        Map<String, String> result = new LinkedHashMap<>();
        String rawQuery = exchange.getRequestURI().getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            int separator = pair.indexOf('=');
            String key = decode(separator < 0 ? pair : pair.substring(0, separator));
            String value = decode(separator < 0 ? "" : pair.substring(separator + 1));
            result.put(key, value);
        }
        return result;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static String decodePath(String value) {
        return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    private static String text(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return text;
    }

    private static int integer(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (value instanceof Number number) {
            try {
                return new java.math.BigDecimal(number.toString()).intValueExact();
            } catch (ArithmeticException exception) {
                throw new IllegalArgumentException(field + " must be an integer");
            }
        }
        throw new IllegalArgumentException(field + " must be an integer");
    }

    private static void requireMethod(String actual, String expected) {
        if (!actual.equals(expected)) {
            throw new MethodNotAllowedException();
        }
    }

    private static void sendJson(HttpExchange exchange, int status, Object value) throws IOException {
        byte[] response = Json.stringify(value).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, response.length);
        exchange.getResponseBody().write(response);
    }

    private static void sendError(HttpExchange exchange, int status, String message) throws IOException {
        sendJson(exchange, status, Map.of("error", message == null ? "Request failed" : message));
    }

    private static void sendEmpty(HttpExchange exchange, int status) throws IOException {
        exchange.sendResponseHeaders(status, -1);
    }

    private static final class MethodNotAllowedException extends RuntimeException {
        private MethodNotAllowedException() {
            super("Method not allowed");
        }
    }

    private static final class RequestTooLargeException extends RuntimeException {
        private RequestTooLargeException() {
            super("Request body exceeds 1 MiB");
        }
    }
}
