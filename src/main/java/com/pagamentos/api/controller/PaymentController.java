package com.pagamentos.api.controller;

import com.pagamentos.api.dto.request.PaymentRequest;
import com.pagamentos.api.dto.response.PaymentResponse;
import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentStatus;
import com.pagamentos.api.security.ContaAutenticada;
import com.pagamentos.api.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    // POST /payments — cria um novo pagamento
    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @Valid @RequestBody PaymentRequest request,
            @AuthenticationPrincipal ContaAutenticada conta,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {

        // @AuthenticationPrincipal pega a conta que o JwtFilter
        // guardou no SecurityContext
        Payment payment = Payment.builder()
                .ownerId(conta.id())
                .merchantId(conta.username())
                .amount(request.getAmount())
                .paymentMethod(request.getPaymentMethod())
                .description(request.getDescription())
                .callbackUrl(request.getCallbackUrl())
                .idempotencyKey(idempotencyKey)
                .build();

        Payment created = paymentService.create(payment);

        // 201 Created — padrão REST para criação de recursos
        return ResponseEntity.status(201).body(PaymentResponse.from(created));
    }

    // GET /payments/{id} — consulta um pagamento pelo ID
    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> findById(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContaAutenticada conta, Authentication auth) {
        Payment payment = paymentService.findById(id, conta.id(), isAdmin(auth));
        return ResponseEntity.ok(PaymentResponse.from(payment));
    }

    // GET /payments — lista pagamentos do lojista autenticado
    // Aceita filtro opcional por status: GET /payments?status=APPROVED
    @GetMapping
    public ResponseEntity<List<PaymentResponse>> findAll(
            @AuthenticationPrincipal ContaAutenticada conta,
            @RequestParam(required = false) PaymentStatus status) {

        List<Payment> payments = status != null
                ? paymentService.findByOwnerIdAndStatus(conta.id(), status)
                : paymentService.findByOwnerId(conta.id());

        List<PaymentResponse> response = payments.stream()
                .map(PaymentResponse::from)
                .toList();

        return ResponseEntity.ok(response);
    }

    // POST /payments/{id}/cancel — cancela um pagamento pendente
    @PostMapping("/{id}/cancel")
    public ResponseEntity<PaymentResponse> cancel(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContaAutenticada conta, Authentication auth) {
        Payment payment = paymentService.cancel(id, conta.id(), isAdmin(auth));
        return ResponseEntity.ok(PaymentResponse.from(payment));
    }

    // POST /payments/{id}/refund — estorna um pagamento aprovado
    @PostMapping("/{id}/refund")
    public ResponseEntity<PaymentResponse> refund(
            @PathVariable UUID id,
            @AuthenticationPrincipal ContaAutenticada conta, Authentication auth) {
        Payment payment = paymentService.refund(id, conta.id(), isAdmin(auth));
        return ResponseEntity.ok(PaymentResponse.from(payment));
    }

    private boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
