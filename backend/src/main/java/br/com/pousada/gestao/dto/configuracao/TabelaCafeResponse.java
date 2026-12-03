package br.com.pousada.gestao.dto.configuracao;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record TabelaCafeResponse(
        List<ValorHospedagemItemDTO> valoresHospedagem,
        BigDecimal valorCafeIndividual,
        String itensCafeManha,
        String observacoes,
        LocalDateTime atualizadoEm,
        String atualizadoPor
) {
}
