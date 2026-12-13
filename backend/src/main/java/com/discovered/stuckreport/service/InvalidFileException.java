package com.discovered.stuckreport.service;

import java.util.List;

public class InvalidFileException extends RuntimeException {
    private final List<String> details;

    public InvalidFileException(String message) {
        super(message);
        this.details = List.of();
    }

    public InvalidFileException(String message, List<String> details) {
        super(message);
        this.details = details != null ? List.copyOf(details) : List.of();
    }

    public List<String> getDetails() {
        return details;
    }
}
