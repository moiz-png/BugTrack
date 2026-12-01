package com.bugtrack.dao;

import java.util.List;

/**
 * One page of a larger result, as shown by a paged table (FR-29).
 *
 * @param items      the rows on this page
 * @param totalItems how many rows match in all pages together
 * @param page       the zero-based page number
 * @param size       the maximum number of rows per page
 * @param <T>        the row type
 */
public record Page<T>(List<T> items, long totalItems, int page, int size) {

    /**
     * Creates a page. The item list is copied so the page cannot change afterwards.
     *
     * @param items      the rows on this page
     * @param totalItems how many rows match in all pages together
     * @param page       the zero-based page number
     * @param size       the maximum number of rows per page
     */
    public Page {
        items = List.copyOf(items);
    }

    /**
     * Returns how many pages the whole result needs.
     *
     * @return the number of pages, 0 when there are no rows
     */
    public int totalPages() {
        return size <= 0 ? 0 : (int) ((totalItems + size - 1) / size);
    }

    /**
     * Tells whether another page follows this one.
     *
     * @return {@code true} if there is a next page
     */
    public boolean hasNext() {
        return page + 1 < totalPages();
    }
}
