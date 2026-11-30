package com.talkcs.backend.security;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilsTests {

    // Same value as application-test.properties
    private static final String TEST_PROFILE_SECRET =
        "dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtMTIzNA==";

    private JwtUtils jwt(String secret) {
        JwtUtils utils = new JwtUtils();
        ReflectionTestUtils.setField(utils, "jwtSecret", secret);
        ReflectionTestUtils.setField(utils, "jwtExpirationMs", 60_000L);
        return utils;
    }

    @Test
    void init_acceptsTestProfileSecretAndRoundTripsToken() {
        JwtUtils utils = jwt(TEST_PROFILE_SECRET);
        utils.init();

        String token = utils.generateToken("u@t.com");
        assertThat(utils.validateToken(token)).isTrue();
        assertThat(utils.getUserNameFromToken(token)).isEqualTo("u@t.com");
    }

    @Test
    void init_rejectsNonBase64Secret() {
        // the old default from application.properties
        JwtUtils utils = jwt("change-me-in-production-use-a-long-random-secret");
        assertThatThrownBy(utils::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("app.jwt.secret");
    }

    @Test
    void init_rejectsTooShortSecret() {
        String short31 = Base64.getEncoder().encodeToString(new byte[31]);
        assertThatThrownBy(jwt(short31)::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("31 bytes");
    }

    @Test
    void init_acceptsExactly32Bytes() {
        String ok = Base64.getEncoder().encodeToString(new byte[32]);
        jwt(ok).init();
    }

    @Test
    void init_rejectsBlankSecret() {
        assertThatThrownBy(jwt("  ")::init)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("not set");
    }

    @Test
    void validateToken_rejectsTokenSignedWithOtherKey() {
        JwtUtils a = jwt(TEST_PROFILE_SECRET);
        a.init();
        JwtUtils b = jwt(Base64.getEncoder().encodeToString(new byte[48]));
        b.init();

        assertThat(b.validateToken(a.generateToken("x"))).isFalse();
    }
}
