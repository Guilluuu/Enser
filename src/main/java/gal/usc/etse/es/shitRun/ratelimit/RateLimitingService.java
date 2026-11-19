package gal.usc.etse.es.shitRun.ratelimit;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import org.springframework.stereotype.Service;

import java.lang.reflect.Method;
import java.time.Duration;

@Service
public class RateLimitingService {
    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration DAY = Duration.ofDays(1);

    private record Key(Method operation, String client) {}

    private final TimeMeter timeMeter;
    private final Cache<Key, Bucket> buckets;

    public RateLimitingService() {
        this(TimeMeter.SYSTEM_NANOTIME);
    }

    RateLimitingService(TimeMeter timeMeter) {
        this.timeMeter = timeMeter;
        // After a day without access, both limits have had time to refill completely.
        this.buckets = Caffeine.newBuilder()
                .ticker(timeMeter::currentTimeNanos)
                .expireAfterAccess(DAY)
                .build();
    }

    ConsumptionProbe consume(Method operation, String client, RateLimited limit) {
        return buckets.get(new Key(operation, client), key -> Bucket.builder()
                .withCustomTimePrecision(timeMeter)
                .addLimit(bandwidth -> bandwidth.capacity(limit.perMinute()).refillGreedy(limit.perMinute(), MINUTE))
                .addLimit(bandwidth -> bandwidth.capacity(limit.perDay()).refillIntervally(limit.perDay(), DAY))
                .build())
                .tryConsumeAndReturnRemaining(1);
    }
}
