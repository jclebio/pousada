package br.com.pousada.gestao.dto.hospedagem;

import br.com.pousada.gestao.domain.enums.StatusQuarto;

import java.math.BigDecimal;

public record DisponibilidadeQuartoDTO(
        Long quartoId,
        String numero,
        String descricao,
        Integer capacidadeMaxima,
        BigDecimal valorDiaria,
        StatusQuarto statusAtual,
        boolean disponivelNoPeriodo,
        String motivoIndisponibilidade
) {
}
