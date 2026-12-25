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
import java.util.concurrent.atomic.AtomicLong;

@Component
// Garante que o filtro de rate limit seja o primeiro a ser executado
@Order(Ordered.HIGHEST_PRECEDENCE) 
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int LIMITE_GERAL = 60;
    // Login e cadastro: menos tentativas, para dificultar adivinhar senhas
    private static final int LIMITE_AUTH = 10;

    private final Baldes geral;
    private final Baldes auth;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule())
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    public RateLimitFilter() {
        this.geral = new Baldes(LIMITE_GERAL, Duration.ofMinutes(1));
        this.auth = new Baldes(LIMITE_AUTH, Duration.ofMinutes(1));
    }

    // Um balde de tokens por cliente: cada requisição gasta um token,
    // e o balde volta a encher aos poucos durante o período
    static class Baldes {

        // ConcurrentHashMap é thread-safe — importante porque várias requisições
        // podem chegar ao mesmo tempo em threads diferentes
        private final Map<String, Bucket> porCliente = new ConcurrentHashMap<>();
        private final AtomicLong proximaLimpeza;
        private final int capacidade;
        private final Duration periodo;

        Baldes(int capacidade, Duration periodo) {
            this.capacidade = capacidade;
            this.periodo = periodo;
            this.proximaLimpeza = new AtomicLong(System.nanoTime() + periodo.toNanos());
        }

        // true se o cliente ainda tinha token
        boolean consumir(String cliente) {
            limpar();
            return porCliente.computeIfAbsent(cliente, chave -> criarBalde()).tryConsume(1);
        }

        int tamanho() {
            return porCliente.size();
        }

        private Bucket criarBalde() {
            return Bucket.builder()
                    .addLimit(Bandwidth.builder()
                            .capacity(capacidade)
                            .refillGreedy(capacidade, periodo)
                            .build())
                    .build();
        }

        // Uma vez por período, esquece quem está com o balde cheio: vale o mesmo que um balde novo.
        // Sem isso o mapa guardaria para sempre todo IP que já passou por aqui
        private void limpar() {
            long agora = System.nanoTime();
            long prevista = proximaLimpeza.get();
            if (agora - prevista >= 0 && proximaLimpeza.compareAndSet(prevista, agora + periodo.toNanos())) {
                porCliente.values().removeIf(balde -> balde.getAvailableTokens() >= capacidade);
            }
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        // Identifica o cliente pelo IP da conexão. Atrás de um proxy, é preciso
        // configurar server.forward-headers-strategy (ver README)
        String clientIp = request.getRemoteAddr();

        // getServletPath já vem decodificado: /%61uth/login também conta como /auth/login
        boolean rotaDeAuth = request.getServletPath().startsWith("/auth/");

        if (geral.consumir(clientIp) && (!rotaDeAuth || auth.consumir(clientIp))) {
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