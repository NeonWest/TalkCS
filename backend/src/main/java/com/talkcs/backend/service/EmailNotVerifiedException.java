package com.talkcs.backend.service;

/** Thrown at login when the password is correct but the email address is not confirmed yet. */
public class EmailNotVerifiedException extends RuntimeException {
    public static final String CODE = "EMAIL_NOT_VERIFIED";

    public EmailNotVerifiedException() {
        super(CODE);
    }
}
