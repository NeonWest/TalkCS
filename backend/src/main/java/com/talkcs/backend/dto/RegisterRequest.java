package com.talkcs.backend.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class RegisterRequest {
    // ASCII word characters only: what an @mention matches (MentionService) and what is
    // safe in profile URLs. At least 3 characters, so "me" (/api/users/me) is impossible.
    @NotBlank
    @Pattern(regexp = "^[A-Za-z0-9_]{3,30}$",
             message = "must be 3-30 characters: letters, digits and underscores")
    private String username;
    @NotBlank
    @Email
    @Size(max = 255)
    private String email;
    @NotBlank
    @Size(min = 8)
    private String password;
}