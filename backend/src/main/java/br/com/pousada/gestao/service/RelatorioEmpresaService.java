package br.com.pousada.gestao.service;

import br.com.pousada.gestao.domain.entity.EmpresaConveniada;
import br.com.pousada.gestao.domain.entity.Hospedagem;
import br.com.pousada.gestao.domain.enums.StatusHospedagem;
import br.com.pousada.gestao.domain.enums.StatusPagamentoEmpresa;
import br.com.pousada.gestao.dto.relatorio.ItemRelatorioEmpresaDTO;
import br.com.pousada.gestao.dto.relatorio.RelatorioEmpresaDTO;
import br.com.pousada.gestao.exception.RecursoNaoEncontradoException;
import br.com.pousada.gestao.exception.RegraNegocioException;
import br.com.pousada.gestao.repository.EmpresaConveniadaRepository;
import br.com.pousada.gestao.repository.HospedagemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Service
public class RelatorioEmpresaService {

    private final EmpresaConveniadaRepository empresaRepository;
    private final HospedagemRepository hospedagemRepository;
    private final EmpresaConveniadaService empresaService;

    public RelatorioEmpresaService(EmpresaConveniadaRepository empresaRepository,
                                   HospedagemRepository hospedagemRepository,
                                   EmpresaConveniadaService empresaService) {
        this.empresaRepository = empresaRepository;
        this.hospedagemRepository = hospedagemRepository;
        this.empresaService = empresaService;
    }

    @Transactional(readOnly = true)
    public RelatorioEmpresaDTO gerarRelatorio(Long empresaId,
                                              LocalDate dataInicio,
                                              LocalDate dataFim,
                                              StatusPagamentoEmpresa statusPagamento) {
        if (dataInicio == null || dataFim == null) {
            throw new RegraNegocioException("Informe a data inicial e a data final do período.");
        }
        if (dataFim.isBefore(dataInicio)) {
            throw new RegraNegocioException("A data final não pode ser anterior à data inicial.");
        }

        EmpresaConveniada empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa conveniada não encontrada."));

        List<Hospedagem> hospedagens = hospedagemRepository.buscarFaturadasPorEmpresaEPeriodo(
                empresaId,
                Set.of(StatusHospedagem.ATIVA, StatusHospedagem.FINALIZADA),
                dataInicio,
                dataFim
        );

        List<Hospedagem> filtradas = hospedagens.stream()
                .filter(h -> statusPagamento == null || h.getStatusPagamentoEmpresa() == statusPagamento)
                .toList();

        long totalDiarias = 0;
        BigDecimal totalPendente = BigDecimal.ZERO;
        BigDecimal totalPago = BigDecimal.ZERO;

        List<ItemRelatorioEmpresaDTO> itens = filtradas.stream().map(h -> new ItemRelatorioEmpresaDTO(
                h.getId(),
                h.getQuarto().getNumero(),
                h.getNomeHospede(),
                h.getDataCheckin(),
                h.getDataCheckoutPrevista(),
                h.getDataCheckoutReal(),
                h.getQuantidadeDiarias(),
                Boolean.TRUE.equals(h.getCafeManhaIncluso()),
                h.getValorTotal(),
                h.getStatusHospedagem(),
                h.getStatusPagamentoEmpresa(),
                h.getDataQuitacaoEmpresa()
        )).toList();

        for (Hospedagem h : filtradas) {
            totalDiarias += h.getQuantidadeDiarias() != null ? h.getQuantidadeDiarias() : 0;
            BigDecimal valor = h.getValorTotal() != null ? h.getValorTotal() : BigDecimal.ZERO;
            if (h.getStatusPagamentoEmpresa() == StatusPagamentoEmpresa.PAGO) {
                totalPago = totalPago.add(valor);
            } else if (h.getStatusPagamentoEmpresa() == StatusPagamentoEmpresa.PENDENTE) {
                totalPendente = totalPendente.add(valor);
            }
        }

        BigDecimal valorTotalGeral = totalPendente.add(totalPago);

        return new RelatorioEmpresaDTO(
                empresaService.toResponse(empresa),
                dataInicio,
                dataFim,
                filtradas.size(),
                totalDiarias,
                totalPendente,
                totalPago,
                valorTotalGeral,
                itens
        );
    }
}
