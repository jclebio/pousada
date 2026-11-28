package br.com.pousada.gestao.dto.relatorio;

import br.com.pousada.gestao.domain.enums.StatusHospedagem;
import br.com.pousada.gestao.domain.enums.StatusPagamentoEmpresa;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ItemRelatorioEmpresaDTO(
        Long hospedagemId,
        String numeroQuarto,
        String nomeHospede,
        LocalDate dataCheckin,
        LocalDate dataCheckoutPrevista,
        LocalDateTime dataCheckoutReal,
        Integer quantidadeDiarias,
        Boolean cafeManhaIncluso,
        BigDecimal valorTotal,
        StatusHospedagem statusHospedagem,
        StatusPagamentoEmpresa statusPagamentoEmpresa,
        LocalDateTime dataQuitacaoEmpresa
) {
}
