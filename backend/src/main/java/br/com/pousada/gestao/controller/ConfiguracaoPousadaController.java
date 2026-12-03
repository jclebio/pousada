package br.com.pousada.gestao.controller;

import br.com.pousada.gestao.dto.configuracao.AtualizarTabelaCafeRequest;
import br.com.pousada.gestao.dto.configuracao.TabelaCafeResponse;
import br.com.pousada.gestao.security.UsuarioPrincipal;
import br.com.pousada.gestao.service.ConfiguracaoPousadaService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/configuracoes")
public class ConfiguracaoPousadaController {

    private final ConfiguracaoPousadaService configService;

    public ConfiguracaoPousadaController(ConfiguracaoPousadaService configService) {
        this.configService = configService;
    }

    @GetMapping("/tabela-cafe")
    @PreAuthorize("hasAnyRole('GERENTE', 'ATENDENTE', 'VISUALIZADOR')")
    public ResponseEntity<TabelaCafeResponse> obterTabelaCafe() {
        return ResponseEntity.ok(configService.obterTabelaCafe());
    }

    @PutMapping("/tabela-cafe")
    @PreAuthorize("hasRole('GERENTE')")
    public ResponseEntity<TabelaCafeResponse> atualizarTabelaCafe(
            @Valid @RequestBody AtualizarTabelaCafeRequest request,
            @AuthenticationPrincipal UsuarioPrincipal principal
    ) {
        return ResponseEntity.ok(configService.atualizarTabelaCafe(request, principal));
    }
}
