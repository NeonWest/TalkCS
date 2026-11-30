package com.talkcs.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.*;


@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "users", uniqueConstraints = {
        @UniqueConstraint(name = "uk_users_email", columnNames = "email"),
        @UniqueConstraint(name = "uk_users_username", columnNames = "username")
})
public class User{

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;
    private String email;
    private String password;
    private String role;
    private LocalDateTime createdAt;
    @Builder.Default
    @Column(columnDefinition = "integer default 0")
    private int reputation = 0;

    @Builder.Default
    @Column(columnDefinition = "boolean default true")
    private boolean emailNotificationsEnabled = true;

    // New accounts start unverified (registration sets it explicitly). The column default
    // only fills in accounts that existed before email verification was introduced.
    @Builder.Default
    @Column(columnDefinition = "boolean default true")
    private boolean emailVerified = false;

    @Column(columnDefinition = "TEXT")
    private String bio;

    private String avatarUrl;
}