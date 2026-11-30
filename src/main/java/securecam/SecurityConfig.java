package securecam;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Configuration
public class SecurityConfig {

    private final Map<String, Integer> failedAttempts = new ConcurrentHashMap<>();
    private final Map<String, Long> blockedUntil = new ConcurrentHashMap<>();

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .addFilterBefore(new RateLimitFilter(), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/stream").permitAll()
                        .anyRequest().authenticated()
                )
                .formLogin(Customizer.withDefaults())
                .httpBasic(Customizer.withDefaults());

        return http.build();
    }

    @EventListener
    public void onLoginFailure(AuthenticationFailureBadCredentialsEvent event) {
        if (event.getAuthentication().getDetails() instanceof WebAuthenticationDetails details) {
            String ip = details.getRemoteAddress();
            int count = failedAttempts.getOrDefault(ip, 0) + 1;
            failedAttempts.put(ip, count);

            if (count >= 5) {
                blockedUntil.put(ip, System.currentTimeMillis() + 60_000L); // blocat 60 secunde
            }
        }
    }

    @EventListener
    public void onLoginSuccess(AuthenticationSuccessEvent event) {
        if (event.getAuthentication().getDetails() instanceof WebAuthenticationDetails details) {
            String ip = details.getRemoteAddress();
            failedAttempts.remove(ip);
            blockedUntil.remove(ip);
        }
    }

    private class RateLimitFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request,
                                        HttpServletResponse response,
                                        FilterChain filterChain) throws ServletException, IOException {
            String ip = request.getRemoteAddr();
            Long unblockTime = blockedUntil.get(ip);

            if (unblockTime != null) {
                if (System.currentTimeMillis() < unblockTime) {
                    response.setStatus(429);
                    response.setContentType("text/plain;charset=UTF-8");
                    response.getWriter().write("Prea multe incercari gresite. IP blocat pentru 60 de secunde.");
                    return;
                } else {
                    blockedUntil.remove(ip);
                    failedAttempts.remove(ip);
                }
            }

            filterChain.doFilter(request, response);
        }
    }
}