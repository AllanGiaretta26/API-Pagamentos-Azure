package com.pagamentos.api.filter;

import com.pagamentos.api.entity.User;
import com.pagamentos.api.repository.UserRepository;
import com.pagamentos.api.security.ContaAutenticada;
import com.pagamentos.api.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

// OncePerRequestFilter garante que esse filtro roda exatamente
// uma vez por requisição — nunca duas vezes
@Component
public class JwtFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    // Direto no repositório: o UserService depende do SecurityConfig, que depende deste filtro
    private final UserRepository userRepository;
    // Leva ao GlobalExceptionHandler, que não enxerga exceções lançadas em filtros
    private final HandlerExceptionResolver tratadorDeErros;

    public JwtFilter(JwtUtil jwtUtil, UserRepository userRepository,
                     @Qualifier("handlerExceptionResolver") HandlerExceptionResolver tratadorDeErros) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
        this.tratadorDeErros = tratadorDeErros;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        // Pega o header "Authorization" da requisição
        // Ex: "Bearer eyJhbGciOiJIUzI1NiJ9..."
        String authHeader = request.getHeader("Authorization");

        // Se não tem header ou não começa com "Bearer ", deixa passar
        // O Spring Security vai bloquear depois se o endpoint for protegido
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        // Remove o prefixo "Bearer " e fica só com o token
        String token = authHeader.substring(7);

        // Token inválido ou conta sem acesso: segue sem autenticação,
        // e as rotas protegidas respondem 403
        Optional<User> usuario;
        try {
            usuario = jwtUtil.isTokenValid(token) ? buscarContaAtiva(token) : Optional.empty();
        } catch (DataAccessException e) {
            // Banco fora do ar é 500: um 403 diria que a conta perdeu o acesso
            tratadorDeErros.resolveException(request, response, null, e);
            return;
        }
        if (usuario.isPresent()) {
            User user = usuario.get();

            // Cria o objeto de autenticação com o usuário e sua role
            // "ROLE_" é o prefixo que o Spring Security espera
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            new ContaAutenticada(user.getId(), user.getUsername()),
                            null, // credenciais — null porque já validamos o token
                            List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
                    );

            // Guarda a autenticação no SecurityContext
            // A partir daqui o Spring sabe quem está logado nessa requisição
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }

        // Passa para o próximo filtro da cadeia
        filterChain.doFilter(request, response);
    }

    // Consulta o banco a cada requisição: desativar a conta ou trocar a role vale
    // na hora, sem esperar o token expirar (decisão 0002)
    private Optional<User> buscarContaAtiva(String token) {
        String userId = jwtUtil.extractUserId(token);
        return userRepository.findByUsername(jwtUtil.extractUsername(token))
                .filter(User::isActive)
                // Conta apagada e recriada com o mesmo nome não herda o token antigo
                .filter(user -> user.getId().toString().equals(userId));
    }
}