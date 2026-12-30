package com.turfballers;

import com.turfballers.exception.ApiException;
import com.turfballers.security.RateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimiterTest {
    @Test
    void blocksAfterTheLimitForThatClientAndActionOnly() {
        RateLimiter limiter = new RateLimiter();
        for (int i = 0; i < 3; i++) limiter.check("login", "203.0.113.1", 3);
        assertThatThrownBy(() -> limiter.check("login", "203.0.113.1", 3))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.status).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
        assertThatCode(() -> limiter.check("login", "203.0.113.2", 3)).doesNotThrowAnyException();
        assertThatCode(() -> limiter.check("book", "203.0.113.1", 3)).doesNotThrowAnyException();
    }
}
