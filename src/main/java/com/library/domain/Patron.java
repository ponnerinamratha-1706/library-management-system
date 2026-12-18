package com.library.domain;

public record Patron(String id, String name, String email) {
    public Patron {
        id = requireText(id, "id");
        name = requireText(name, "name");
        email = requireText(email, "email");
        if (!email.contains("@") || email.startsWith("@") || email.endsWith("@")) {
            throw new IllegalArgumentException("email must be a valid email address");
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }
}
