package br.com.pousada.gestao.controller;

import br.com.pousada.gestao.dto.empresa.EmpresaConveniadaRequest;
import br.com.pousada.gestao.dto.empresa.EmpresaConveniadaResponse;
import br.com.pousada.gestao.service.EmpresaConveniadaService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/empresas")
public class EmpresaConveniadaController {

    private final EmpresaConveniadaService empresaService;

    public EmpresaConveniadaController(EmpresaConveniadaService empresaService) {
        this.empresaService = empresaService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('GERENTE', 'ATENDENTE')")
    public ResponseEntity<List<EmpresaConveniadaResponse>> listar(
            @RequestParam(defaultValue = "false") boolean apenasAtivas
    ) {
        return ResponseEntity.ok(empresaService.listar(apenasAtivas));
    }

    @PostMapping
    @PreAuthorize("hasRole('GERENTE')")
    public ResponseEntity<EmpresaConveniadaResponse> criar(
            @Valid @RequestBody EmpresaConveniadaRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(empresaService.criar(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('GERENTE')")
    public ResponseEntity<EmpresaConveniadaResponse> atualizar(
            @PathVariable Long id,
            @Valid @RequestBody EmpresaConveniadaRequest request
    ) {
        return ResponseEntity.ok(empresaService.atualizar(id, request));
    }
}
