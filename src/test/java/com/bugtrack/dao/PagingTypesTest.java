package com.bugtrack.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.BugStatus;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PagingTypesTest {

    @Test
    void pageRequestComputesTheOffset() {
        assertEquals(0, PageRequest.of(0, 25).offset());
        assertEquals(75, PageRequest.of(3, 25).offset());
    }

    @Test
    void pageRequestRejectsNonsense() {
        assertThrows(IllegalArgumentException.class, () -> PageRequest.of(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> PageRequest.of(0, 0));
    }

    @Test
    void pageCountsPages() {
        assertEquals(0, new Page<>(List.of(), 0, 0, 10).totalPages());
        assertEquals(1, new Page<>(List.of(1), 1, 0, 10).totalPages());
        assertEquals(1, new Page<>(List.of(1), 10, 0, 10).totalPages());
        assertEquals(2, new Page<>(List.of(1), 11, 0, 10).totalPages());
    }

    @Test
    void pageKnowsWhetherThereIsANextPage() {
        assertTrue(new Page<>(List.of(1), 25, 0, 10).hasNext());
        assertTrue(new Page<>(List.of(1), 25, 1, 10).hasNext());
        assertFalse(new Page<>(List.of(1), 25, 2, 10).hasNext());
        assertFalse(new Page<>(List.of(), 0, 0, 10).hasNext());
    }

    @Test
    void pageItemsCannotBeChangedAfterwards() {
        List<Integer> source = new ArrayList<>(List.of(1, 2));
        Page<Integer> page = new Page<>(source, 2, 0, 10);

        source.add(3);

        assertEquals(2, page.items().size());
        assertThrows(UnsupportedOperationException.class, () -> page.items().add(4));
    }

    @Test
    void criteriaDefaultToNewestFirstWithNoFilters() {
        BugSearchCriteria all = BugSearchCriteria.all();

        assertNull(all.text());
        assertNull(all.projectId());
        assertNull(all.status());
        assertFalse(all.openOnly());
        assertEquals(BugSearchCriteria.SortField.CREATED_AT, all.sortField());
        assertFalse(all.ascending());
    }

    @Test
    void criteriaBuilderSetsEveryFilter() {
        BugSearchCriteria c = BugSearchCriteria.builder()
                .text("  csv  ").projectId(1L).moduleId(2L).status(BugStatus.NEW).assigneeId(3L).reporterId(4L)
                .openOnly(true).sortBy(BugSearchCriteria.SortField.TITLE, true).build();

        assertEquals("csv", c.text(), "text is trimmed");
        assertEquals(1L, c.projectId());
        assertEquals(2L, c.moduleId());
        assertEquals(BugStatus.NEW, c.status());
        assertEquals(3L, c.assigneeId());
        assertEquals(4L, c.reporterId());
        assertTrue(c.openOnly());
        assertTrue(c.ascending());
    }

    @Test
    void blankTextBecomesNoTextFilter() {
        assertNull(BugSearchCriteria.builder().text("   ").build().text());
        assertNull(BugSearchCriteria.builder().text(null).build().text());
    }
}
