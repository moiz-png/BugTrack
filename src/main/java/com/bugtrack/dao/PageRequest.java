package com.bugtrack.dao;

/**
 * Which page of a result to load.
 *
 * @param page the zero-based page number
 * @param size the number of rows per page, at least 1
 */
public record PageRequest(int page, int size) {

    /**
     * Validates the request.
     *
     * @param page the zero-based page number
     * @param size the number of rows per page, at least 1
     */
    public PageRequest {
        if (page < 0) {
            throw new IllegalArgumentException("page must not be negative: " + page);
        }
        if (size < 1) {
            throw new IllegalArgumentException("size must be at least 1: " + size);
        }
    }

    /**
     * Creates a request.
     *
     * @param page the zero-based page number
     * @param size the number of rows per page
     * @return the request
     */
    public static PageRequest of(int page, int size) {
        return new PageRequest(page, size);
    }

    /**
     * Returns the index of the first row of this page.
     *
     * @return {@code page * size}
     */
    public int offset() {
        return page * size;
    }
}
