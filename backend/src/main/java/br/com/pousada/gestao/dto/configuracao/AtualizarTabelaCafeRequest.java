package br.com.pousada.gestao.dto.configuracao;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

public record AtualizarTabelaCafeRequest(
        @NotEmpty(message = "Informe ao menos um valor de hospedagem.")
        @Valid
        List<ValorHospedagemItemDTO> valoresHospedagem,

        @NotNull(message = "Informe o valor do café da manhã individual.")
        @DecimalMin(value = "0.00", message = "O valor do café individual não pode ser negativo.")
        BigDecimal valorCafeIndividual,

        @NotBlank(message = "Informe os itens do café da manhã.")
        String itensCafeManha,

        String observacoes
) {
}
