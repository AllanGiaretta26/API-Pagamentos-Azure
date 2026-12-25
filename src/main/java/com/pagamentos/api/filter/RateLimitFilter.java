package com.pagamentos.api.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import com.pagamentos.api.dto.response.ErrorResponse;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;

@Component
// Garante que o filtro de rate limit seja o primeiro a ser executado
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int LIMITE_GERAL = 60;
    // Login e cadastro: menor, contra tentativa de senhas em massa
    private static final int LIMITE_AUTENTICACAO = 10;

    // Um balde parado por 1 minuto já está cheio, então descartá-lo depois
    // de 2 não devolve requisições a ninguém
    private static final Duration EXPIRACAO = Duration.ofMinutes(2);
    private static final long MAXIMO_DE_CLIENTES = 100_000;

    // Compara a rota já decodificada: /%61uth/login também conta
    private final RequestMatcher rotaDeAutenticacao =
            PathPatternRequestMatcher.withDefaults().matcher("/auth/**");

    // Chave = IP do cliente, valor = balde de tokens dele
    private final Cache<String, Bucket> geral;
    private final Cache<String, Bucket> autenticacao;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Autowired
    public RateLimitFilter() {
        this(Ticker.systemTicker(), MAXIMO_DE_CLIENTES);
    }

    RateLimitFilter(Ticker relogio, long maximoDeClientes) {
        this.geral = novoCache(relogio, maximoDeClientes);
        this.autenticacao = novoCache(relogio, maximoDeClientes);
    }

    private static Cache<String, Bucket> novoCache(Ticker relogio, long maximoDeClientes) {
        return Caffeine.newBuilder()
                .ticker(relogio)
                .expireAfterAccess(EXPIRACAO)
                .maximumSize(maximoDeClientes)
                .build();
    }

    private static Bucket novoBalde(int porMinuto) {
        return Bucket.builder()
                .addLimit(Bandwidth.builder()
                        .capacity(porMinuto)
                        .refillGreedy(porMinuto, Duration.ofMinutes(1))
                        .build())
                .build();
    }

    long clientesGuardados() {
        geral.cleanUp();
        return geral.estimatedSize();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        // Atrás de um proxy, o Tomcat troca este endereço pelo do cliente, mas só
        // se o proxy for confiável (server.tomcat.remoteip.internal-proxies)
        String clientIp = request.getRemoteAddr();

        // O balde de autenticação vem primeiro: tentativa barrada nele não gasta o geral
        boolean liberado = (!rotaDeAutenticacao.matches(request)
                        || autenticacao.get(clientIp, ip -> novoBalde(LIMITE_AUTENTICACAO)).tryConsume(1))
                && geral.get(clientIp, ip -> novoBalde(LIMITE_GERAL)).tryConsume(1);

        if (liberado) {
            filterChain.doFilter(request, response);
        } else {
            // Sem tokens — bloqueia com 429 Too Many Requests
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");

            ErrorResponse error = ErrorResponse.builder()
                    .status(429)
                    .error("Too Many Requests")
                    .message("Limite de requisições excedido. Tente novamente em 1 minuto.")
                    .timestamp(LocalDateTime.now())
                    .build();

            objectMapper.writeValue(response.getWriter(), error);
        }
    }
}
