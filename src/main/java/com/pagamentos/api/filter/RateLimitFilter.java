package com.pagamentos.api.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pagamentos.api.dto.response.ErrorResponse;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
// Garante que o filtro de rate limit seja o primeiro a ser executado
@Order(Ordered.HIGHEST_PRECEDENCE) 
public class RateLimitFilter extends OncePerRequestFilter {

    // ConcurrentHashMap é thread-safe — importante porque várias requisições
    // podem chegar ao mesmo tempo em threads diferentes
    // Chave = IP do cliente, Valor = balde de tokens dele
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    private final ObjectMapper objectMapper = new ObjectMapper();

    // Cria ou reutiliza o balde de um cliente
    private Bucket resolveBucket(String clientId) {
        return buckets.computeIfAbsent(clientId, key -> criarBalde());
    }

    // Define as regras do balde:
    // 60 requisições por minuto por cliente
    private Bucket criarBalde() {
        Bandwidth limite = Bandwidth.builder()
                .capacity(60)
                .refillGreedy(60, Duration.ofMinutes(1))
                .build();

        return Bucket.builder()
                .addLimit(limite)
                .build();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        //System.out.println("RateLimitFilter chamado para: " + request.getRequestURI());

        // Identifica o cliente pelo IP
        // Em produção você poderia usar o username do token JWT
        String clientIp = request.getRemoteAddr();

        Bucket bucket = resolveBucket(clientIp);

        // tryConsume(1) tenta consumir 1 token do balde
        // Retorna true se tinha token, false se estava vazio
        if (bucket.tryConsume(1)) {
            // Tem token — libera a requisição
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