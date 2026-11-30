package com.talkcs.backend.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * A registration waiting for email confirmation. The user account is created only when the
 * link is confirmed, so an unconfirmed attempt reserves neither the email nor the username.
 */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
@Entity @Table(name = "pending_registrations")
public class PendingRegistration {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String token;
    @Column(nullable = false)
    private String username;
    /** Stored lowercase. */
    @Column(nullable = false)
    private String email;
    @Column(nullable = false)
    private String passwordHash;
    @Column(nullable = false)
    private LocalDateTime createdAt;
    @Column(nullable = false)
    private LocalDateTime expiresAt;
    /** When the last confirmation email was sent; limits how often emails go to one address. */
    private LocalDateTime lastSentAt;
}
