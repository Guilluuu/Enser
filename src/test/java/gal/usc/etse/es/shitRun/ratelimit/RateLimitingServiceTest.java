package gal.usc.etse.es.shitRun.ratelimit;

import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitingServiceTest {
    private final TestTime time = new TestTime();
    private final RateLimitingService service = new RateLimitingService(time);

    @Test
    void minuteLimitRefillsOneTokenAtATime() throws Exception {
        var operation = getClass().getDeclaredMethod("operation");
        for (int remaining = 4; remaining >= 0; remaining--) {
            var probe = consume(operation);
            assertThat(probe.isConsumed()).isTrue();
            assertThat(probe.getRemainingTokens()).isEqualTo(remaining);
        }

        var rejected = consume(operation);
        assertThat(rejected.isConsumed()).isFalse();
        assertThat(rejected.getNanosToWaitForRefill()).isEqualTo(Duration.ofSeconds(12).toNanos());
        time.advance(Duration.ofSeconds(12).minusNanos(1));
        assertThat(consume(operation).isConsumed()).isFalse();
        time.advance(Duration.ofNanos(1));
        assertThat(consume(operation).isConsumed()).isTrue();
        assertThat(consume(operation).isConsumed()).isFalse();
    }

    @Test
    void dailyQuotaSurvivesInactivityAndRefillsAtTheEndOfTheInterval() throws Exception {
        var operation = getClass().getDeclaredMethod("operation");
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(consume(operation).isConsumed()).isTrue();
        }
        time.advance(Duration.ofMinutes(1));
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(consume(operation).isConsumed()).isTrue();
        }

        time.advance(Duration.ofDays(1).minusMinutes(2));
        var rejected = consume(operation);
        assertThat(rejected.isConsumed()).isFalse();
        assertThat(rejected.getNanosToWaitForRefill()).isEqualTo(Duration.ofMinutes(1).toNanos());
        time.advance(Duration.ofMinutes(1));
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(consume(operation).isConsumed()).isTrue();
        }
        time.advance(Duration.ofMinutes(1));
        assertThat(consume(operation).isConsumed()).isTrue();
        assertThat(consume(operation).isConsumed()).isTrue();
        assertThat(consume(operation).isConsumed()).isFalse();
    }

    private ConsumptionProbe consume(Method operation) {
        return service.consume(operation, "user:alice", operation.getAnnotation(RateLimited.class));
    }

    @RateLimited(perMinute = 5, perDay = 7)
    private void operation() {}

    private static class TestTime implements TimeMeter {
        private long nanos;

        void advance(Duration elapsed) {
            nanos += elapsed.toNanos();
        }

        @Override
        public long currentTimeNanos() {
            return nanos;
        }

        @Override
        public boolean isWallClockBased() {
            return false;
        }
    }
}
