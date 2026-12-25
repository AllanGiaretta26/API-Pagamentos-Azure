package com.pagamentos.api.dto.request;

import com.pagamentos.api.entity.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PaymentRequest {

    @NotNull(message = "Valor é obrigatório")
    @DecimalMin(value = "0.01", message = "Valor mínimo é R$ 0,01")
    @Digits(integer = 17, fraction = 2, message = "Valor deve ter no máximo 17 dígitos inteiros e 2 casas decimais")
    private java.math.BigDecimal amount;

    @NotNull(message = "Método de pagamento é obrigatório")
    private PaymentMethod paymentMethod;

    // Campos opcionais
    @Pattern(regexp = SemCaractereNulo.REGEX, message = SemCaractereNulo.MENSAGEM)
    @Size(max = 500, message = "Descrição deve ter no máximo 500 caracteres")
    private String description;

    @Size(max = 255, message = "callbackUrl deve ter no máximo 255 caracteres")
    private String callbackUrl;

    // Zeros à direita não mudam o valor: 150.0000 vira 150.00 em vez de ser recusado.
    // Só mexe em quem tem mais de 2 casas; 10.999 continua como veio e a validação recusa
    public void setAmount(java.math.BigDecimal amount) {
        if (amount != null && amount.scale() > 2) {
            amount = amount.stripTrailingZeros();
            if (amount.scale() < 2) {
                amount = amount.setScale(2);
            }
        }
        this.amount = amount;
    }
}