package br.com.pousada.gestao.dto.configuracao;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record ValorHospedagemItemDTO(
        @NotBlank(message = "Informe o tipo de acomodação.")
        @Size(max = 100, message = "O tipo deve ter no máximo 100 caracteres.")
        String tipo,

        @Size(max = 150, message = "A descrição deve ter no máximo 150 caracteres.")
        String descricao,

        @NotNull(message = "Informe o valor da diária.")
        @DecimalMin(value = "0.00", message = "O valor da diária não pode ser negativo.")
        BigDecimal valorDiaria
) {
}
