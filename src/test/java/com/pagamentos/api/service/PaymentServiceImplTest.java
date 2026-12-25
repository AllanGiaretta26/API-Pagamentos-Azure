package com.pagamentos.api.service;

import com.pagamentos.api.entity.Payment;
import com.pagamentos.api.entity.PaymentMethod;
import com.pagamentos.api.entity.PaymentStatus;
import com.pagamentos.api.repository.PaymentRepository;
import com.pagamentos.api.security.CallbackUrlPolicy;
import com.pagamentos.api.service.impl.PaymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// @ExtendWith(MockitoExtension.class) ativa o Mockito nessa classe de teste
// sem precisar subir o Spring — testes muito mais rápidos
@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    // @Mock cria um "dublê" do repository — não acessa o banco de verdade
    @Mock
    private PaymentRepository paymentRepository;

    // @Mock cria um dublê do WebhookService — não envia webhook de verdade
    @Mock
    private WebhookService webhookService;

    @Mock
    private CallbackUrlPolicy callbackUrlPolicy;

    // @InjectMocks cria o PaymentServiceImpl e injeta os @Mocks acima
    @InjectMocks
    private PaymentServiceImpl paymentService;

    private Payment pagamentoTeste;
    private UUID idTeste;
    private final UUID donoTeste = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        idTeste = UUID.randomUUID();

        pagamentoTeste = Payment.builder()
                .id(idTeste)
                .ownerId(donoTeste)
                .merchantId("lojista1")
                .amount(new BigDecimal("100.00"))
                .paymentMethod(PaymentMethod.PIX)
                .status(PaymentStatus.PENDING)
                .build();
    }

    @Test
    void deveBuscarPagamentoPorId() {
        // Arrange — quando chamar findById, retorna o pagamento de teste
        when(paymentRepository.findByIdAndOwnerId(idTeste, donoTeste))
                .thenReturn(Optional.of(pagamentoTeste));

        // Act
        Payment resultado = paymentService.findById(idTeste, donoTeste, false);

        // Assert
        assertNotNull(resultado);
        assertEquals(idTeste, resultado.getId());
        assertEquals("lojista1", resultado.getMerchantId());

        // Verifica que o repository foi chamado exatamente 1 vez
        verify(paymentRepository, times(1)).findByIdAndOwnerId(idTeste, donoTeste);
    }

    @Test
    void deveLancarExcecaoQuandoPagamentoNaoEncontrado() {
        // Arrange — simula pagamento não encontrado
        when(paymentRepository.findByIdAndOwnerId(any(UUID.class), any(UUID.class)))
                .thenReturn(Optional.empty());

        // Assert — verifica que lança a exceção certa
        RuntimeException excecao = assertThrows(RuntimeException.class,
                () -> paymentService.findById(UUID.randomUUID(), donoTeste, false));

        assertEquals("Pagamento não encontrado", excecao.getMessage());
    }

    @Test
    void deveCancelarPagamentoPendente() {
        // Arrange
        when(paymentRepository.findWithLockByIdAndOwnerId(idTeste, donoTeste))
                .thenReturn(Optional.of(pagamentoTeste));
        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        Payment resultado = paymentService.cancel(idTeste, donoTeste, false);

        // Assert
        assertEquals(PaymentStatus.CANCELLED, resultado.getStatus());
        verify(paymentRepository, times(1)).save(any(Payment.class));
    }

    @Test
    void deveLancarExcecaoAoCancelarPagamentoNaoPendente() {
        // Arrange — pagamento já aprovado não pode ser cancelado
        pagamentoTeste.setStatus(PaymentStatus.APPROVED);
        when(paymentRepository.findWithLockByIdAndOwnerId(idTeste, donoTeste))
                .thenReturn(Optional.of(pagamentoTeste));

        // Assert
        RuntimeException excecao = assertThrows(RuntimeException.class,
                () -> paymentService.cancel(idTeste, donoTeste, false));

        assertEquals("Apenas pagamentos pendentes podem ser cancelados",
                excecao.getMessage());
    }

    @Test
    void deveEstornarPagamentoAprovado() {
        // Arrange — pagamento aprovado pode ser estornado
        pagamentoTeste.setStatus(PaymentStatus.APPROVED);
        when(paymentRepository.findWithLockByIdAndOwnerId(idTeste, donoTeste))
                .thenReturn(Optional.of(pagamentoTeste));
        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        // Act
        Payment resultado = paymentService.refund(idTeste, donoTeste, false);

        // Assert
        assertEquals(PaymentStatus.REFUNDED, resultado.getStatus());
        assertNotNull(resultado.getProcessedAt());
    }

    @Test
    void deveLancarExcecaoAoEstornarPagamentoNaoAprovado() {
        // Arrange — pagamento pendente não pode ser estornado
        when(paymentRepository.findWithLockByIdAndOwnerId(idTeste, donoTeste))
                .thenReturn(Optional.of(pagamentoTeste));

        // Assert
        RuntimeException excecao = assertThrows(RuntimeException.class,
                () -> paymentService.refund(idTeste, donoTeste, false));

        assertEquals("Apenas pagamentos aprovados podem ser estornados",
                excecao.getMessage());
    }

    @Test
    void deveBuscarPagamentosPorOwnerId() {
        // Arrange
        when(paymentRepository.findByOwnerId(donoTeste))
                .thenReturn(List.of(pagamentoTeste));

        // Act
        List<Payment> resultado = paymentService.findByOwnerId(donoTeste);

        // Assert
        assertEquals(1, resultado.size());
        assertEquals("lojista1", resultado.get(0).getMerchantId());
    }
}