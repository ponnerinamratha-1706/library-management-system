package com.library.service;

@FunctionalInterface
public interface LibraryEventListener {
    void onEvent(LibraryEvent event);
}
