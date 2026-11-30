package com.talkcs.backend.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class UserTokenTests {

    private static final Instant RESET = Instant.parse("2026-11-30T12:00:00Z");

    @Test
    void anyTokenIsAcceptedWhenThePasswordNeverChanged() {
        assertThat(new User().acceptsTokenIssuedAt(RESET.minusSeconds(3600))).isTrue();
    }

    @Test
    void tokenIssuedBeforeTheResetIsRefused() {
        User user = User.builder().passwordChangedAt(RESET).build();
        assertThat(user.acceptsTokenIssuedAt(RESET.minusSeconds(1))).isFalse();
    }

    @Test
    void tokenIssuedInTheSameSecondOrLaterIsAccepted() {
        User user = User.builder().passwordChangedAt(RESET).build();
        assertThat(user.acceptsTokenIssuedAt(RESET)).isTrue();
        assertThat(user.acceptsTokenIssuedAt(RESET.plusSeconds(5))).isTrue();
    }

    @Test
    void tokenWithoutIssueTimeIsRefusedAfterAReset() {
        User user = User.builder().passwordChangedAt(RESET).build();
        assertThat(user.acceptsTokenIssuedAt(null)).isFalse();
    }
}
