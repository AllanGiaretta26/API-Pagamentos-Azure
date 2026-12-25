package com.pagamentos.api.config;

import com.pagamentos.api.filter.JwtFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

// @Configuration = essa classe define beans do Spring
// @EnableWebSecurity = ativa a configuração customizada do Spring Security
// @EnableMethodSecurity = permite usar @PreAuthorize nos controllers
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtFilter jwtFilter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // Desativa CSRF — não precisamos para APIs REST stateless
            // CSRF é necessário apenas para aplicações com formulários HTML
            .csrf(AbstractHttpConfigurer::disable)

            // Configura as regras de acesso por endpoint
            .authorizeHttpRequests(auth -> auth
                // Endpoints públicos — qualquer um pode acessar sem token
                .requestMatchers("/auth/**").permitAll()
                // Operações de escrita: READ_ONLY não pode
                .requestMatchers(HttpMethod.POST, "/payments", "/payments/**", "/webhook-secret")
                    .hasAnyRole("MERCHANT", "ADMIN")
                // Todo o resto exige autenticação
                .anyRequest().authenticated()
            )

            // STATELESS = sem sessão no servidor
            // Cada requisição é independente — a identidade vem pelo token JWT
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            // Registra nosso JwtFilter ANTES do filtro padrão do Spring Security
            // Assim nosso filtro valida o token antes de qualquer verificação
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    // BCrypt é o algoritmo recomendado para hash de senhas
    // É lento por design — dificulta ataques de força bruta
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // AuthenticationManager é usado no login para verificar usuário e senha
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}