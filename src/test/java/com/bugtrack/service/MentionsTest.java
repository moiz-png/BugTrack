package com.bugtrack.service;

import static com.bugtrack.testsupport.Entities.user;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.domain.Role;
import com.bugtrack.domain.User;
import java.util.List;
import org.junit.jupiter.api.Test;

class MentionsTest {

    private final User hina = user(4, "Hina Tariq", Role.QA_TESTER);
    private final User ali = user(2, "Ali Raza", Role.DEVELOPER);
    private final User hinaKhan = user(7, "Hina Khan", Role.DEVELOPER);
    private final List<User> everyone = List.of(ali, hina, hinaKhan);

    @Test
    void aFirstNameMentionsEveryoneWithThatFirstName() {
        assertEquals(List.of(hina, hinaKhan), Mentions.find("thanks @Hina, looking now", everyone));
    }

    @Test
    void aFullNameWithoutSpacesMentionsOnePerson() {
        assertEquals(List.of(hina), Mentions.find("cc @HinaTariq", everyone));
    }

    @Test
    void caseAndPunctuationAfterTheHandleAreIgnored() {
        assertEquals(List.of(ali), Mentions.find("@ALI, can you look? or @ali.", everyone));
        assertEquals(List.of(ali), Mentions.find("(@ali)", everyone));
    }

    @Test
    void anEmailAddressIsNotAMention() {
        assertTrue(Mentions.find("write to ali@example.com or hina@example.com", everyone).isEmpty());
        assertEquals(List.of(ali), Mentions.find("mail ali@example.com, cc @Ali", everyone));
    }

    @Test
    void aNameWithoutAnAtSignIsNotAMention() {
        assertTrue(Mentions.find("Hina and Ali should look at this", everyone).isEmpty());
    }

    @Test
    void aLoneAtSignOrAnUnknownNameMentionsNobody() {
        assertTrue(Mentions.find("email me @ home", everyone).isEmpty());
        assertTrue(Mentions.find("@Nobody @", everyone).isEmpty());
        assertTrue(Mentions.find("@!!!", everyone).isEmpty());
    }

    @Test
    void aPersonMentionedTwiceIsListedOnce() {
        assertEquals(List.of(ali), Mentions.find("@Ali @Ali @AliRaza", everyone));
    }

    @Test
    void deactivatedUsersCannotBeMentioned() {
        ali.setActive(false);

        assertTrue(Mentions.find("@Ali", everyone).isEmpty());
    }
}
