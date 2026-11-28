package br.com.pousada.gestao.dto.relatorio;

import br.com.pousada.gestao.dto.empresa.EmpresaConveniadaResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RelatorioEmpresaDTO(
        EmpresaConveniadaResponse empresa,
        LocalDate dataInicio,
        LocalDate dataFim,
        long totalHospedagens,
        long totalDiarias,
        BigDecimal totalPendente,
        BigDecimal totalPago,
        BigDecimal valorTotalGeral,
        List<ItemRelatorioEmpresaDTO> itens
) {
}
