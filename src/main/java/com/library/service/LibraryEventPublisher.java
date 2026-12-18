package com.library.service;

import java.util.concurrent.CopyOnWriteArrayList;

public final class LibraryEventPublisher {
    private final CopyOnWriteArrayList<LibraryEventListener> listeners = new CopyOnWriteArrayList<>();

    public void addListener(LibraryEventListener listener) {
        listeners.addIfAbsent(listener);
    }

    public void publish(LibraryEvent event) {
        listeners.forEach(listener -> listener.onEvent(event));
    }
}
