package gal.usc.etse.es.shitRun.ratelimit;

import gal.usc.etse.es.shitRun.exception.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class RateLimitingInterceptor implements HandlerInterceptor {
    private final RateLimitingService rateLimitingService;
    private final AuthenticationTrustResolverImpl trustResolver = new AuthenticationTrustResolverImpl();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RateLimited limit = method.getMethodAnnotation(RateLimited.class);
        if (limit == null) {
            return true;
        }

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        String client = !limit.byIp() && trustResolver.isAuthenticated(authentication)
                ? "user:" + authentication.getName()
                : "ip:" + request.getRemoteAddr();
        var probe = rateLimitingService.consume(method.getMethod(), client, limit);
        if (!probe.isConsumed()) {
            throw new RateLimitExceededException(Math.ceilDiv(probe.getNanosToWaitForRefill(), TimeUnit.SECONDS.toNanos(1)));
        }
        response.setHeader("X-Rate-Limit-Remaining", Long.toString(probe.getRemainingTokens()));
        return true;
    }
}
