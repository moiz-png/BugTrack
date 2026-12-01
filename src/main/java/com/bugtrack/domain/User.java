package com.bugtrack.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * A person who can log in: an Admin / PM, a developer or a QA tester (FR-01, FR-04).
 * Only the BCrypt hash of the password is ever stored (NFR-01).
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Required by JPA. */
    protected User() {
    }

    /**
     * Creates an active user.
     *
     * @param name         the display name
     * @param email        the login email, unique across users
     * @param passwordHash the BCrypt hash of the password (never the plain password)
     * @param role         the user's role
     */
    public User(String name, String email, String passwordHash, Role role) {
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /** @return the database id, or {@code null} before the user is saved */
    public Long getId() {
        return id;
    }

    /** @return the display name */
    public String getName() {
        return name;
    }

    /** @param name the new display name */
    public void setName(String name) {
        this.name = name;
    }

    /** @return the login email */
    public String getEmail() {
        return email;
    }

    /** @param email the new login email */
    public void setEmail(String email) {
        this.email = email;
    }

    /** @return the BCrypt password hash */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** @param passwordHash the new BCrypt password hash */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** @return the user's role */
    public Role getRole() {
        return role;
    }

    /** @param role the new role */
    public void setRole(Role role) {
        this.role = role;
    }

    /** @return {@code false} if the account is deactivated and may not log in (FR-02) */
    public boolean isActive() {
        return active;
    }

    /** @param active {@code false} to deactivate the account */
    public void setActive(boolean active) {
        this.active = active;
    }

    /** @return when the account was created */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }

    @Override
    public String toString() {
        return "User{id=" + id + ", email=" + email + ", role=" + role + '}';
    }
}
