package br.com.pousada.gestao.service;

import br.com.pousada.gestao.domain.entity.EmpresaConveniada;
import br.com.pousada.gestao.dto.empresa.EmpresaConveniadaRequest;
import br.com.pousada.gestao.dto.empresa.EmpresaConveniadaResponse;
import br.com.pousada.gestao.exception.RecursoNaoEncontradoException;
import br.com.pousada.gestao.exception.RegraNegocioException;
import br.com.pousada.gestao.repository.EmpresaConveniadaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class EmpresaConveniadaService {

    private final EmpresaConveniadaRepository empresaRepository;

    public EmpresaConveniadaService(EmpresaConveniadaRepository empresaRepository) {
        this.empresaRepository = empresaRepository;
    }

    @Transactional(readOnly = true)
    public List<EmpresaConveniadaResponse> listar(boolean apenasAtivas) {
        List<EmpresaConveniada> lista = apenasAtivas
                ? empresaRepository.findByAtivoTrueOrderByNomeAsc()
                : empresaRepository.findAllByOrderByNomeAsc();
        return lista.stream().map(this::toResponse).toList();
    }

    @Transactional
    public EmpresaConveniadaResponse criar(EmpresaConveniadaRequest request) {
        String nome = request.nome().trim();
        if (empresaRepository.existsByNomeIgnoreCase(nome)) {
            throw new RegraNegocioException("Já existe uma empresa conveniada cadastrada com o nome '" + nome + "'.");
        }

        EmpresaConveniada empresa = new EmpresaConveniada();
        empresa.setNome(nome);
        empresa.setCnpj(limparTexto(request.cnpj()));
        empresa.setContato(limparTexto(request.contato()));
        empresa.setAtivo(request.ativo() != null ? request.ativo() : true);

        return toResponse(empresaRepository.save(empresa));
    }

    @Transactional
    public EmpresaConveniadaResponse atualizar(Long id, EmpresaConveniadaRequest request) {
        EmpresaConveniada empresa = empresaRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa conveniada não encontrada."));

        String nome = request.nome().trim();
        empresaRepository.findByNomeIgnoreCase(nome).ifPresent(existente -> {
            if (!existente.getId().equals(id)) {
                throw new RegraNegocioException("Já existe outra empresa conveniada com o nome '" + nome + "'.");
            }
        });

        empresa.setNome(nome);
        empresa.setCnpj(limparTexto(request.cnpj()));
        empresa.setContato(limparTexto(request.contato()));
        if (request.ativo() != null) {
            empresa.setAtivo(request.ativo());
        }

        return toResponse(empresaRepository.save(empresa));
    }

    public EmpresaConveniadaResponse toResponse(EmpresaConveniada e) {
        return new EmpresaConveniadaResponse(
                e.getId(),
                e.getNome(),
                e.getCnpj(),
                e.getContato(),
                e.getAtivo()
        );
    }

    private String limparTexto(String valor) {
        if (valor == null || valor.isBlank()) return null;
        return valor.trim();
    }
}
