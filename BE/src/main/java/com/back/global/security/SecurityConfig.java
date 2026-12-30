package com.back.global.security;

import com.back.global.security.handler.JwtAccessDeniedHandler;
import com.back.global.security.handler.JwtAuthenticationEntryPoint;
import com.back.global.security.jwt.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private static final String USER = Role.USER.name();
    private static final String ADMIN = Role.ADMIN.name();
    private static final String ONBOARDING = AccessTokenAuthenticator.ONBOARDING_ROLE;

    private final AccessTokenAuthenticator authenticator;
    private final JwtAuthenticationEntryPoint authenticationEntryPoint;
    private final JwtAccessDeniedHandler accessDeniedHandler;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers("/ws/**").permitAll()
                        // 컨테이너 헬스체크와 지표 수집용. 서버 안에서만 닿는 관리 포트에만 있다(application.yaml).
                        // 노출하는 것을 늘려도 뚫리지 않게 경로를 하나씩 적는다.
                        .requestMatchers("/actuator/health", "/actuator/prometheus").permitAll()
                        // 비인증 읽기 전용 경로. 이 아래에는 쓰기 엔드포인트를 두지 않는다
                        // (DOMAIN-NOTICE-STATUTE §6 — 공개 조회 규칙).
                        .requestMatchers("/api/public/**", "/api/v1/public/**").permitAll()
                        .requestMatchers("/api/admin/**", "/api/v1/admin/**").hasRole(ADMIN)
                        // 가입을 마치지 않은 회원은 아래 둘만 쓸 수 있다(DOMAIN-MEMBER-STATUTE §3.1).
                        .requestMatchers(HttpMethod.GET, "/api/members/me")
                                .hasAnyRole(USER, ADMIN, ONBOARDING)
                        .requestMatchers(HttpMethod.POST, "/api/members/me/onboarding")
                                .hasRole(ONBOARDING)
                        .anyRequest().hasAnyRole(USER, ADMIN))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .addFilterBefore(new JwtAuthenticationFilter(authenticator),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
