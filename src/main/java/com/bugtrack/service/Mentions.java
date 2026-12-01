package com.bugtrack.service;

import com.bugtrack.domain.User;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the users a comment mentions with {@code @name} (FR-25). A mention matches a user's first name
 * ({@code @Hina}) or their whole name without spaces ({@code @HinaTariq}), ignoring case and any punctuation after
 * it. Only active users can be mentioned.
 */
public final class Mentions {

    /** An at sign that does not follow a letter or digit (so an email address is not a mention), then the name. */
    private static final Pattern MENTION = Pattern.compile("(?<![\\p{L}\\p{N}])@([\\p{L}\\p{N}]+)");

    private Mentions() {
    }

    /**
     * Finds the mentioned users.
     *
     * @param body       the comment text
     * @param candidates the users that may be mentioned
     * @return the distinct mentioned users, in the order of the candidates
     */
    public static List<User> find(String body, List<User> candidates) {
        Set<String> handles = new LinkedHashSet<>();
        Matcher matcher = MENTION.matcher(body);
        while (matcher.find()) {
            handles.add(matcher.group(1).toLowerCase(Locale.ROOT));
        }
        List<User> mentioned = new ArrayList<>();
        for (User user : candidates) {
            if (user.isActive() && matches(handles, user.getName())) {
                mentioned.add(user);
            }
        }
        return mentioned;
    }

    private static boolean matches(Set<String> handles, String name) {
        String lower = name.toLowerCase(Locale.ROOT).trim();
        String firstName = lower.split("\\s+")[0];
        return handles.contains(firstName) || handles.contains(lower.replaceAll("\\s+", ""));
    }
}
