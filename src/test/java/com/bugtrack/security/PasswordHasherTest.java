package com.bugtrack.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bugtrack.exception.ValidationException;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {

    private final PasswordHasher hasher = new PasswordHasher(4);

    @Test
    void storesABcryptHashNeverThePassword() {
        String hash = hasher.hash("correct horse");

        assertTrue(hash.startsWith("$2a$04$"), hash);
        assertEquals(60, hash.length());
        assertFalse(hash.contains("correct horse"));
    }

    @Test
    void theSamePasswordGetsADifferentSaltEachTime() {
        String first = hasher.hash("correct horse");
        String second = hasher.hash("correct horse");

        assertNotEquals(first, second, "a per-password salt means equal passwords have different hashes");
        assertTrue(hasher.matches("correct horse", first));
        assertTrue(hasher.matches("correct horse", second));
    }

    @Test
    void matchesOnlyTheRightPassword() {
        String hash = hasher.hash("correct horse");

        assertTrue(hasher.matches("correct horse", hash));
        assertFalse(hasher.matches("Correct horse", hash));
        assertFalse(hasher.matches("correct horse ", hash));
        assertFalse(hasher.matches("", hash));
    }

    @Test
    void aMissingOrMalformedHashNeverMatchesAndNeverThrows() {
        assertFalse(hasher.matches("correct horse", null));
        assertFalse(hasher.matches(null, hasher.hash("correct horse")));
        assertFalse(hasher.matches("correct horse", "not a bcrypt hash"));
        assertFalse(hasher.matches("correct horse", ""));
    }

    @Test
    void readsTheHashesInTheSeedData() {
        // the demo accounts in db/seed.sql all use the password "password" with a work factor of 10
        String seedHash = "$2a$10$QiJ476ITA4pqpfQqEn2cK.rPIcFfPPEVMx2BwvWmYjbdoKEJVIxui";

        assertTrue(new PasswordHasher().matches("password", seedHash));
        assertFalse(new PasswordHasher().matches("Password", seedHash));
    }

    @Test
    void refusesPasswordsThatAreTooShort() {
        assertThrows(ValidationException.class, () -> hasher.hash("1234567"));
        assertThrows(ValidationException.class, () -> hasher.hash(""));
        assertThrows(ValidationException.class, () -> hasher.hash(null));
        assertDoesNotThrow(() -> hasher.hash("12345678"));
    }

    @Test
    void refusesPasswordsBcryptWouldPartlyIgnore() {
        String seventyTwoBytes = "a".repeat(72);
        String seventyThreeBytes = "a".repeat(73);

        assertDoesNotThrow(() -> hasher.hash(seventyTwoBytes));
        assertThrows(ValidationException.class, () -> hasher.hash(seventyThreeBytes));
    }

    @Test
    void countsBytesNotCharacters() {
        // 37 two-byte characters are 74 bytes, over the limit although only 37 characters long
        String tooManyBytes = "é".repeat(37);

        assertThrows(ValidationException.class, () -> hasher.hash(tooManyBytes));
        assertDoesNotThrow(() -> hasher.hash("é".repeat(36)));
    }

    @Test
    void theWorkFactorMustBeSensible() {
        assertThrows(IllegalArgumentException.class, () -> new PasswordHasher(3));
        assertThrows(IllegalArgumentException.class, () -> new PasswordHasher(32));
        assertDoesNotThrow(() -> new PasswordHasher(4));
    }

    @Test
    void validationMessagesAreWrittenForTheUser() {
        ValidationException e = assertThrows(ValidationException.class, () -> hasher.validate("short"));

        assertEquals("The password must be at least 8 characters long.", e.getMessage());
    }
}
