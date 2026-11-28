package br.com.pousada.gestao.controller;

import br.com.pousada.gestao.domain.enums.StatusPagamentoEmpresa;
import br.com.pousada.gestao.dto.relatorio.AuditoriaItemDTO;
import br.com.pousada.gestao.dto.relatorio.RelatorioEmpresaDTO;
import br.com.pousada.gestao.dto.relatorio.RelatorioVacanciaDTO;
import br.com.pousada.gestao.service.RelatorioEmpresaService;
import br.com.pousada.gestao.service.RelatorioVacanciaService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class RelatorioController {

    private final RelatorioVacanciaService relatorioVacanciaService;
    private final RelatorioEmpresaService relatorioEmpresaService;

    public RelatorioController(RelatorioVacanciaService relatorioVacanciaService,
                               RelatorioEmpresaService relatorioEmpresaService) {
        this.relatorioVacanciaService = relatorioVacanciaService;
        this.relatorioEmpresaService = relatorioEmpresaService;
    }

    @GetMapping("/relatorios/vacancia")
    @PreAuthorize("hasRole('GERENTE')")
    public ResponseEntity<RelatorioVacanciaDTO> vacancia(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim
    ) {
        return ResponseEntity.ok(relatorioVacanciaService.gerarRelatorio(dataInicio, dataFim));
    }

    @GetMapping("/relatorios/empresas")
    @PreAuthorize("hasAnyRole('GERENTE', 'ATENDENTE')")
    public ResponseEntity<RelatorioEmpresaDTO> relatorioEmpresas(
            @RequestParam Long empresaId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
            @RequestParam(required = false) StatusPagamentoEmpresa statusPagamento
    ) {
        return ResponseEntity.ok(relatorioEmpresaService.gerarRelatorio(empresaId, dataInicio, dataFim, statusPagamento));
    }

    @GetMapping("/auditoria")
    @PreAuthorize("hasRole('GERENTE')")
    public ResponseEntity<List<AuditoriaItemDTO>> auditoria(
            @RequestParam(defaultValue = "50") int limite
    ) {
        return ResponseEntity.ok(relatorioVacanciaService.listarAuditoriaRecente(limite));
    }
}
