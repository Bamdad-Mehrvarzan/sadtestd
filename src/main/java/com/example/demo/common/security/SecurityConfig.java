package com.example.demo.common.security;

import com.example.demo.identity.infrastructure.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfException;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService(UserRepository userRepository) {
        return username -> userRepository.findById(username.toLowerCase().trim())
                .filter(u -> u.isEnabled())
                .map(u -> new PicusUserDetails(u.getUsername(), u.getPassword(), u.getRole(), u.getOrganizationId()))
                .orElseThrow(() -> new UsernameNotFoundException("Utente non trovato: " + username));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/login", "/accedi", "/geo/campania.csv", "/geo/italy-context.json").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/public/chat").permitAll()
                        .requestMatchers("/h2-console/**").permitAll()
                        .requestMatchers("/css/**", "/js/**", "/images/**", "/favicon.ico", "/error").permitAll()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/accedi")
                        .loginProcessingUrl("/login")
                        .defaultSuccessUrl("/requests?section=home", true)
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutSuccessUrl("/accedi?logout")
                        .permitAll()
                )
                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin)
                )
                .csrf(csrf -> csrf
                        .ignoringRequestMatchers("/h2-console/**")
                )
                .exceptionHandling(ex -> ex
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            if (accessDeniedException instanceof CsrfException) {
                                response.sendRedirect(request.getContextPath() + "/accedi?session_expired");
                            } else {
                                response.sendRedirect(request.getContextPath() + "/requests?denied");
                            }
                        })
                );

        return http.build();
    }
}
