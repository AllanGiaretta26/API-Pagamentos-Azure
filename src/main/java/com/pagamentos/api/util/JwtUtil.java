package com.pagamentos.api.util;

import com.pagamentos.api.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

// @Component diz ao Spring para gerenciar essa classe como um bean
// Diferente de @Service, usamos @Component para utilitários gerais
@Component
public class JwtUtil {

    // @Value lê o valor do application.yaml
    // ${app.jwt.secret} busca exatamente esse caminho no arquivo
    @Value("${app.jwt.secret}")
    private String secret;

    @Value("${app.jwt.expiration-ms}")
    private long expirationMs;

    // Gera a chave criptográfica a partir da string secreta do application.yaml
    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    // Gera um token JWT para o usuário
    public String generateToken(User user) {
        return Jwts.builder()
                // "sub" (subject) = identificador principal do token — usamos o username
                .subject(user.getUsername())
                // Role de quando o token foi emitido, só para informação: o JwtFilter usa a do banco
                .claim("role", user.getRole().name())
                // Guardamos o ID do usuário para identificar o lojista nas operações
                .claim("userId", user.getId().toString())
                // Quando o token foi emitido
                .issuedAt(new Date())
                // Quando o token expira (agora + expirationMs do application.yaml)
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                // Assina o token com a chave secreta
                .signWith(getSigningKey())
                .compact();
    }

    // Extrai todas as informações (claims) do token
    private Claims extractClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    // Extrai o username do token
    public String extractUsername(String token) {
        return extractClaims(token).getSubject();
    }

    // Extrai a role do token
    public String extractRole(String token) {
        return extractClaims(token).get("role", String.class);
    }

    // Extrai o ID do usuário do token
    public String extractUserId(String token) {
        return extractClaims(token).get("userId", String.class);
    }

    // Verifica se o token ainda é válido (não expirou e a assinatura é correta)
    public boolean isTokenValid(String token) {
        try {
            Claims claims = extractClaims(token);
            return claims.getExpiration().after(new Date());
        } catch (Exception e) {
            // Se qualquer coisa der errado (token adulterado, expirado, etc.)
            // retorna false — token inválido
            return false;
        }
    }
}
