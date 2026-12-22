package com.bahrdar_university.incident_reporting_system.security;

import com.bahrdar_university.incident_reporting_system.business.enums.Role;
import com.bahrdar_university.incident_reporting_system.business.repository.UserRepository;
import com.bahrdar_university.incident_reporting_system.business.service.interfaces.IAuditLogService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);
    private static final Set<String> SAFE_GOOGLE_ERROR_CODES = Set.of(
            "account_inactive",
            "unverified_email",
            "missing_email",
            "missing_subject",
            "staff_link_not_allowed",
            "google_account_conflict",
            "access_denied"
    );

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider(UserDetailsService userDetailsService,
                                                             PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    /** SPA mode: the browser sends the raw XSRF-TOKEN cookie value back in the X-XSRF-TOKEN header. */
    private static org.springframework.security.web.csrf.CsrfTokenRequestHandler spaRequestHandler() {
        CsrfTokenRequestAttributeHandler handler = new CsrfTokenRequestAttributeHandler();
        // null request attribute name = resolve the token directly (no XOR encoding)
        handler.setCsrfRequestAttributeName(null);
        return handler;
    }

    @Bean
    public OncePerRequestFilter csrfCookieFilter() {
        // Forces the deferred CSRF token to load, which makes CookieCsrfTokenRepository
        // write the readable XSRF-TOKEN cookie on the response (SPA handshake).
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain chain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
                if (csrfToken == null) {
                    csrfToken = (CsrfToken) request.getAttribute("_csrf");
                }
                if (csrfToken != null) {
                    csrfToken.getToken();
                }
                chain.doFilter(request, response);
            }
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${ucsirs.cors.allowed-origins:http://localhost:5173,http://localhost:3000}") String allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Content-Disposition"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public LoginRateLimiter loginRateLimiter(
            @Value("${ucsirs.security.login-max-attempts:5}") int maxAttempts,
            @Value("${ucsirs.security.login-window-minutes:15}") long windowMinutes) {
        return new LoginRateLimiter(maxAttempts, Duration.ofMinutes(windowMinutes));
    }

    @Bean
    public GoogleOAuth2UserService googleOAuth2UserService(UserRepository users,
                                                           ObjectProvider<IAuditLogService> auditLogProvider) {
        return new GoogleOAuth2UserService(users, auditLogProvider.getIfAvailable());
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   UserRepository users,
                                                   ObjectMapper mapper,
                                                   LoginRateLimiter rateLimiter,
                                                   GoogleOAuth2UserService googleOAuth2UserService,
                                                   ObjectProvider<ClientRegistrationRepository> clientRegistrationProvider,
                                                   @Value("${ucsirs.oauth2.google.client-id:}") String googleClientId,
                                                   @Value("${ucsirs.oauth2.google.client-secret:}") String googleClientSecret) throws Exception {
        ClientRegistrationRepository clientRegistrations = clientRegistrationProvider.getIfAvailable();
        if (clientRegistrations == null && !googleClientId.isBlank() && !googleClientSecret.isBlank()) {
            ClientRegistration google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                    .clientId(googleClientId.trim())
                    .clientSecret(googleClientSecret.trim())
                    .scope("openid", "profile", "email")
                    .build();
            clientRegistrations = new InMemoryClientRegistrationRepository(google);
        }

        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(spaRequestHandler()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET,
                                "/",
                                "/index.html",
                                "/login.html",
                                "/register.html",
                                "/forgot-password.html",
                                "/profile.html",
                                "/notifications.html",
                                "/safety.html",
                                "/favicon.svg",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/user/**",
                                "/officer/**",
                                "/admin/**"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/categories",
                                "/api/campus-locations",
                                "/api/campus-locations/nearest",
                                "/api/emergency-contacts",
                                "/api/announcements"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/incidents/anonymous").permitAll()
                        .requestMatchers(
                                "/api/auth/csrf",
                                "/api/auth/register",
                                "/api/auth/forgot-password",
                                "/api/auth/reset-password",
                                "/oauth2/**",
                                "/login/oauth2/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/error"
                        ).permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                JsonResponses.error(response, mapper, HttpStatus.UNAUTHORIZED.value(),
                                        "Authentication required."))
                        .accessDeniedHandler((request, response, accessDeniedException) ->
                                JsonResponses.error(response, mapper, HttpStatus.FORBIDDEN.value(),
                                        "Access denied.")))
                .httpBasic(basic -> basic
                        .authenticationEntryPoint((request, response, authException) ->
                                JsonResponses.error(response, mapper, HttpStatus.UNAUTHORIZED.value(),
                                        "Authentication required.")))
                .formLogin(form -> form
                        .loginPage("/login.html")
                        .loginProcessingUrl("/api/auth/login")
                        .usernameParameter("email")
                        .successHandler((request, response, authentication) -> {
                            rateLimiter.recordSuccess(request, request.getParameter("email"));
                            String role = "";
                            boolean googleLinked = false;
                            if (authentication.getPrincipal() instanceof UserPrincipal principal) {
                                role = principal.getRole().name();
                                googleLinked = googleOAuth2UserService.completePendingLink(request, principal);
                            }
                            Map<String, Object> body = new LinkedHashMap<>();
                            body.put("authenticated", true);
                            body.put("role", role);
                            if (googleLinked) {
                                body.put("googleLinked", true);
                            }
                            response.setStatus(HttpStatus.OK.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding("UTF-8");
                            mapper.writeValue(response.getWriter(), body);
                        })
                        .failureHandler((request, response, exception) -> {
                            String email = request.getParameter("email");
                            rateLimiter.recordFailure(request, email);
                            long waitSec = rateLimiter.retryAfterSeconds(request, email);
                            if (waitSec > 0) {
                                response.setHeader("Retry-After", String.valueOf(waitSec));
                                long mins = Math.max(1, (waitSec + 59) / 60);
                                JsonResponses.error(response, mapper, HttpStatus.TOO_MANY_REQUESTS.value(),
                                        "Too many failed login attempts. Try again in " + mins + " minute(s).");
                                return;
                            }
                            JsonResponses.error(response, mapper, HttpStatus.UNAUTHORIZED.value(),
                                    "Invalid email or password.");
                        }))
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(HttpStatus.OK.value())))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .addFilterBefore(loginRateLimitFilter(rateLimiter, mapper), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(anonymousReportRateLimitFilter(mapper), UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new ActiveAccountFilter(users, mapper), UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(csrfCookieFilter(), org.springframework.security.web.csrf.CsrfFilter.class);

        if (clientRegistrations != null) {
            final ClientRegistrationRepository registrations = clientRegistrations;
            http.oauth2Login(oauth2 -> oauth2
                    .clientRegistrationRepository(registrations)
                    .loginPage("/login.html")
                    .userInfoEndpoint(userInfo -> userInfo.oidcUserService(googleOAuth2UserService))
                    .successHandler((request, response, authentication) -> {
                        String target = "/";
                        if (authentication.getPrincipal() instanceof UserPrincipal principal) {
                            target = dashboardPathFor(principal.getRole());
                        }
                        response.sendRedirect(target);
                    })
                    .failureHandler((request, response, exception) -> {
                        if (exception instanceof GoogleOAuth2UserService.PendingGoogleLinkException pendingEx) {
                            request.getSession(true).setAttribute(
                                    GoogleOAuth2UserService.PENDING_LINK_SESSION_ATTR,
                                    pendingEx.getPendingLink());
                            response.sendRedirect("/login.html?googleLink=required");
                            return;
                        }
                        String code = "oauth2_failed";
                        if (exception instanceof OAuth2AuthenticationException oauthEx
                                && oauthEx.getError() != null
                                && SAFE_GOOGLE_ERROR_CODES.contains(oauthEx.getError().getErrorCode())) {
                            code = oauthEx.getError().getErrorCode();
                        }
                        log.warn("Google OAuth2 sign-in failed with code={}", code);
                        response.sendRedirect("/login.html?googleError=" + code);
                    }));
        } else {
            log.warn("Google OAuth2 login is disabled: set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET environment variables to enable it.");
            http.addFilterBefore(googleNotConfiguredFilter(), UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }

    private static String dashboardPathFor(Role role) {
        return switch (role) {
            case ADMIN -> "/admin/dashboard.html";
            case OFFICER -> "/officer/dashboard.html";
            case USER -> "/user/dashboard.html";
        };
    }

    private static OncePerRequestFilter googleNotConfiguredFilter() {
        var matcher = new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/oauth2/authorization/google", "GET");
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain chain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                if (matcher.matches(request)) {
                    response.sendRedirect("/login.html?googleError=not_configured");
                    return;
                }
                chain.doFilter(request, response);
            }
        };
    }

    private static OncePerRequestFilter loginRateLimitFilter(LoginRateLimiter rateLimiter, ObjectMapper mapper) {
        var loginMatcher = new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/auth/login", "POST");
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain chain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                if (loginMatcher.matches(request)) {
                    String email = request.getParameter("email");
                    long waitSec = rateLimiter.retryAfterSeconds(request, email);
                    if (waitSec > 0) {
                        response.setHeader("Retry-After", String.valueOf(waitSec));
                        long mins = Math.max(1, (waitSec + 59) / 60);
                        JsonResponses.error(response, mapper, HttpStatus.TOO_MANY_REQUESTS.value(),
                                "Too many failed login attempts. Try again in " + mins + " minute(s).");
                        return;
                    }
                }
                chain.doFilter(request, response);
            }
        };
    }

    private static OncePerRequestFilter anonymousReportRateLimitFilter(ObjectMapper mapper) {
        var anonMatcher = new org.springframework.security.web.util.matcher.AntPathRequestMatcher("/api/incidents/anonymous", "POST");
        LoginRateLimiter anonLimiter = new LoginRateLimiter(10, Duration.ofMinutes(15));
        return new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest request,
                                            jakarta.servlet.http.HttpServletResponse response,
                                            jakarta.servlet.FilterChain chain)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                if (anonMatcher.matches(request)) {
                    long waitSec = anonLimiter.retryAfterSeconds(request, "anon");
                    if (waitSec > 0) {
                        response.setHeader("Retry-After", String.valueOf(waitSec));
                        long mins = Math.max(1, (waitSec + 59) / 60);
                        JsonResponses.error(response, mapper, HttpStatus.TOO_MANY_REQUESTS.value(),
                                "Too many anonymous reports submitted from this network. Try again in " + mins + " minute(s).");
                        return;
                    }
                    anonLimiter.recordFailure(request, "anon");
                }
                chain.doFilter(request, response);
            }
        };
    }
}
