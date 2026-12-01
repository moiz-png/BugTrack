package com.bugtrack.service;

import com.bugtrack.domain.Bug;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Finds bugs that may be duplicates of a bug being reported, by matching the keywords of their titles (FR-11).
 *
 * <p>A keyword is a word of at least four letters or digits that is not a common filler word. The bugs that share
 * the most keywords with the typed title come first; ties go to the newer bug. At most {@value #MAX_RESULTS} are
 * returned.</p>
 */
public final class DuplicateDetector {

    /** The most similar bugs returned. */
    public static final int MAX_RESULTS = 5;

    private static final int MIN_KEYWORD_LENGTH = 4;
    private static final Set<String> FILLER = Set.of(
            "when", "with", "that", "this", "from", "into", "does", "after", "page", "screen", "shows", "show",
            "have", "been", "were", "will", "your", "than", "then", "there", "their", "just", "only");

    private DuplicateDetector() {
    }

    /**
     * Picks the bugs whose titles share keywords with a title.
     *
     * @param title      the title being typed
     * @param candidates the bugs to compare with; the caller passes the open bugs of the project
     * @return up to five bugs, most similar first; empty if the title has no keywords
     */
    public static List<Bug> findSimilar(String title, List<Bug> candidates) {
        Set<String> wanted = keywords(title);
        if (wanted.isEmpty()) {
            return List.of();
        }
        return candidates.stream()
                .filter(bug -> shared(wanted, bug.getTitle()) > 0)
                .sorted(Comparator.<Bug>comparingLong(bug -> shared(wanted, bug.getTitle())).reversed()
                        .thenComparing(Comparator.comparing(Bug::getCreatedAt,
                                Comparator.nullsFirst(Comparator.naturalOrder())).reversed())
                        .thenComparing(Comparator.comparing(Bug::getId).reversed()))
                .limit(MAX_RESULTS)
                .toList();
    }

    /**
     * Extracts the keywords of a text.
     *
     * @param text a title
     * @return its keywords in lower case
     */
    public static Set<String> keywords(String text) {
        if (text == null) {
            return Set.of();
        }
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(word -> word.length() >= MIN_KEYWORD_LENGTH && !FILLER.contains(word))
                .collect(Collectors.toSet());
    }

    private static long shared(Set<String> wanted, String title) {
        Set<String> common = new HashSet<>(keywords(title));
        common.retainAll(wanted);
        return common.size();
    }
}
