package br.com.pousada.gestao.service;

import br.com.pousada.gestao.domain.entity.ConfiguracaoPousada;
import br.com.pousada.gestao.domain.entity.HistoricoOperacao;
import br.com.pousada.gestao.domain.entity.Usuario;
import br.com.pousada.gestao.dto.configuracao.AtualizarTabelaCafeRequest;
import br.com.pousada.gestao.dto.configuracao.TabelaCafeResponse;
import br.com.pousada.gestao.dto.configuracao.ValorHospedagemItemDTO;
import br.com.pousada.gestao.exception.RecursoNaoEncontradoException;
import br.com.pousada.gestao.repository.ConfiguracaoPousadaRepository;
import br.com.pousada.gestao.repository.HistoricoOperacaoRepository;
import br.com.pousada.gestao.repository.UsuarioRepository;
import br.com.pousada.gestao.security.UsuarioPrincipal;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ConfiguracaoPousadaService {

    private static final Long CONFIG_ID = 1L;
    private static final String DEFAULT_VALORES_JSON =
            "[{\"tipo\":\"Single (Solteiro)\",\"descricao\":\"1 pessoa\",\"valorDiaria\":150.00}," +
            "{\"tipo\":\"Casal\",\"descricao\":\"Até 2 pessoas\",\"valorDiaria\":220.00}," +
            "{\"tipo\":\"Triplo\",\"descricao\":\"Até 3 pessoas\",\"valorDiaria\":290.00}," +
            "{\"tipo\":\"Quádruplo\",\"descricao\":\"Até 4 pessoas\",\"valorDiaria\":350.00}]";

    private final ConfiguracaoPousadaRepository configRepository;
    private final UsuarioRepository usuarioRepository;
    private final HistoricoOperacaoRepository historicoRepository;
    private final ObjectMapper objectMapper;

    public ConfiguracaoPousadaService(ConfiguracaoPousadaRepository configRepository,
                                      UsuarioRepository usuarioRepository,
                                      HistoricoOperacaoRepository historicoRepository,
                                      ObjectMapper objectMapper) {
        this.configRepository = configRepository;
        this.usuarioRepository = usuarioRepository;
        this.historicoRepository = historicoRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public TabelaCafeResponse obterTabelaCafe() {
        ConfiguracaoPousada config = configRepository.findById(CONFIG_ID)
                .orElseGet(this::criarConfiguracaoPadrao);
        return toResponse(config);
    }

    @Transactional
    public TabelaCafeResponse atualizarTabelaCafe(AtualizarTabelaCafeRequest request, UsuarioPrincipal usuarioLogado) {
        Usuario gerente = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        ConfiguracaoPousada config = configRepository.findById(CONFIG_ID)
                .orElseGet(this::criarConfiguracaoPadrao);

        List<ValorHospedagemItemDTO> itensLimpos = request.valoresHospedagem().stream()
                .map(i -> new ValorHospedagemItemDTO(
                        i.tipo().trim(),
                        i.descricao() != null && !i.descricao().isBlank() ? i.descricao().trim() : null,
                        i.valorDiaria()
                ))
                .toList();

        config.setValoresHospedagem(serializarValores(itensLimpos));
        config.setValorCafeIndividual(request.valorCafeIndividual());
        config.setItensCafeManha(request.itensCafeManha().trim());
        config.setObservacoes(
                request.observacoes() != null && !request.observacoes().isBlank()
                        ? request.observacoes().trim()
                        : null
        );
        config.setAtualizadoEm(LocalDateTime.now());
        config.setAtualizadoPor(gerente);

        ConfiguracaoPousada salva = configRepository.save(config);

        HistoricoOperacao hist = new HistoricoOperacao();
        hist.setUsuario(gerente);
        hist.setTipoOperacao("ATUALIZACAO_TABELA_CAFE");
        hist.setDetalhes(String.format(
                "Tabela de diárias e café da manhã atualizada por %s (Café individual: R$ %.2f, %d categoria(s) de diária).",
                gerente.getNome(),
                salva.getValorCafeIndividual(),
                itensLimpos.size()
        ));
        historicoRepository.save(hist);

        return toResponse(salva);
    }

    private ConfiguracaoPousada criarConfiguracaoPadrao() {
        ConfiguracaoPousada config = new ConfiguracaoPousada();
        config.setId(CONFIG_ID);
        config.setValoresHospedagem(DEFAULT_VALORES_JSON);
        config.setValorCafeIndividual(new BigDecimal("25.00"));
        config.setItensCafeManha("Café, leite, suco natural, pão francês, pão de queijo, bolo caseiro, frutas da estação, ovos mexidos, queijo e presunto.");
        config.setObservacoes("Horário do café da manhã: 06h30 às 09h30.");
        config.setAtualizadoEm(LocalDateTime.now());
        return configRepository.save(config);
    }

    private TabelaCafeResponse toResponse(ConfiguracaoPousada config) {
        return new TabelaCafeResponse(
                deserializarValores(config.getValoresHospedagem()),
                config.getValorCafeIndividual(),
                config.getItensCafeManha(),
                config.getObservacoes(),
                config.getAtualizadoEm(),
                config.getAtualizadoPor() != null ? config.getAtualizadoPor().getNome() : null
        );
    }

    private String serializarValores(List<ValorHospedagemItemDTO> itens) {
        try {
            return objectMapper.writeValueAsString(itens);
        } catch (Exception e) {
            throw new IllegalStateException("Erro ao serializar valores de hospedagem.", e);
        }
    }

    private List<ValorHospedagemItemDTO> deserializarValores(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
