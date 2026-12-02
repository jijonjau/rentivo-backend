package com.rentivo.rental_saas.auth.config;

import com.rentivo.rental_saas.auth.security.CsrfCookieFilter;
import com.rentivo.rental_saas.auth.security.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CsrfCookieFilter csrfCookieFilter;

    @Value("${rentivo.cors.allowed-origins}")
    private List<String> allowedOrigins;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of(
                "GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"
        ));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {

        http
                .cors(Customizer.withDefaults())
                .csrf(csrf -> csrf
                        .csrfTokenRepository(
                                CookieCsrfTokenRepository.withHttpOnlyFalse()
                        )
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .ignoringRequestMatchers(
                                "/api/v1/auth/login",
                                "/api/v1/auth/register",
                                "/api/v1/auth/forgot-password",
                                "/api/v1/auth/verify-otp",
                                "/api/v1/auth/resend-otp",
                                "/api/v1/properties/public",
                                "/api/v1/properties/public/**",
                                "/api/v1/reference-data/**"
                        )
                )
//                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/error").permitAll()

                        // Allow CORS preflight requests
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                        // Public endpoints
                        .requestMatchers(
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/forgot-password",
                                "/api/v1/properties/public",
                                "/api/v1/properties/public/**",
                                "/api/v1/properties/public/images/**",
                                "/api/v1/reference-data/**"
                        ).permitAll()

                        // Refresh token only
                        .requestMatchers("/api/v1/auth/refresh")
                        .hasAuthority("REFRESH")

                        // OTP token only
                        .requestMatchers(
                                "/api/v1/auth/verify-otp",
                                "/api/v1/auth/resend-otp"
                        ).hasAnyAuthority(
                                "REGISTER_OTP",
                                "LOGIN_OTP",
                                "PASSWORD_RESET_OTP"
                        )

                        // Password reset token only
                        .requestMatchers("/api/v1/auth/reset-password")
                        .hasAuthority("PASSWORD_RESET")

                        // Role CRUD APIs
                        .requestMatchers(HttpMethod.GET, "/api/v1/roles/**")
                        .hasAuthority("ROLE_READ")

                        .requestMatchers(HttpMethod.POST, "/api/v1/roles")
                        .hasAuthority("ROLE_CREATE")

                        .requestMatchers(
                                HttpMethod.PUT, "/api/v1/roles/**"
                        ).hasAuthority("ROLE_UPDATE")

                        .requestMatchers(
                                HttpMethod.PATCH, "/api/v1/roles/*/status"
                        ).hasAuthority("ROLE_ENABLE_DISABLE")

                        // Agencies CRUD APIs
                        .requestMatchers(HttpMethod.GET, "/api/v1/agencies/**")
                        .hasAuthority("AGENCY_READ")

                        .requestMatchers(HttpMethod.POST, "/api/v1/agencies/**")
                        .hasAuthority("AGENCY_CREATE")

                        .requestMatchers(
                                HttpMethod.PATCH, "/api/v1/agencies/*/status"
                        ).hasAuthority("AGENCY_ENABLE_DISABLE")

                        // Properties CRUD APIs
                        .requestMatchers(HttpMethod.GET, "/api/v1/properties/**")
                        .hasAuthority("PROPERTY_READ")

                        .requestMatchers(HttpMethod.POST, "/api/v1/agencies/**")
                        .hasAuthority("PROPERTY_CREATE")

                        .requestMatchers(
                                HttpMethod.PATCH, "/api/v1/properties/*/status"
                        ).hasAuthority("PROPERTY_ENABLE_DISABLE")

                        // Remaining endpoints require ACCESS
                        .anyRequest().hasAuthority("ACCESS")
                )

                .addFilterAfter(
                        csrfCookieFilter,
                        BasicAuthenticationFilter.class
                )
                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }
}