package br.com.pousada.gestao;

import br.com.pousada.gestao.domain.entity.EmpresaConveniada;
import br.com.pousada.gestao.domain.entity.Hospedagem;
import br.com.pousada.gestao.domain.entity.Quarto;
import br.com.pousada.gestao.domain.entity.Usuario;
import br.com.pousada.gestao.domain.enums.PerfilUsuario;
import br.com.pousada.gestao.domain.enums.StatusHospedagem;
import br.com.pousada.gestao.domain.enums.StatusQuarto;
import br.com.pousada.gestao.repository.ConfiguracaoPousadaRepository;
import br.com.pousada.gestao.repository.EmpresaConveniadaRepository;
import br.com.pousada.gestao.repository.HistoricoOperacaoRepository;
import br.com.pousada.gestao.repository.HospedagemRepository;
import br.com.pousada.gestao.repository.QuartoRepository;
import br.com.pousada.gestao.repository.UsuarioRepository;
import br.com.pousada.gestao.service.AlertaReservasSchedulerService;
import br.com.pousada.gestao.service.whatsapp.NotificacaoWhatsAppService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PousadaFluxoOperacionalERelatorioTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private QuartoRepository quartoRepository;

    @Autowired
    private HospedagemRepository hospedagemRepository;

    @Autowired
    private HistoricoOperacaoRepository historicoRepository;

    @Autowired
    private EmpresaConveniadaRepository empresaRepository;

    @Autowired
    private ConfiguracaoPousadaRepository configuracaoPousadaRepository;

    @Autowired
    private AlertaReservasSchedulerService alertaReservasSchedulerService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoSpyBean
    private NotificacaoWhatsAppService notificacaoWhatsAppService;

    private String tokenGerente;
    private String tokenAtendente;
    private Usuario gerente;
    private Quarto quarto01;
    private Quarto quarto02;

    @BeforeEach
    void setUp() throws Exception {
        historicoRepository.deleteAll();
        hospedagemRepository.deleteAll();
        configuracaoPousadaRepository.deleteAll();
        empresaRepository.deleteAll();
        quartoRepository.deleteAll();
        usuarioRepository.deleteAll();
        clearInvocations(notificacaoWhatsAppService);

        gerente = criarUsuario("Gerente Geral", "gerente", "gerente123", PerfilUsuario.GERENTE);
        criarUsuario("Atendente 1", "atendente1", "atendente123", PerfilUsuario.ATENDENTE);

        quarto01 = criarQuarto("01", LocalDate.of(2026, 1, 1));
        quarto02 = criarQuarto("02", LocalDate.of(2026, 5, 6));

        tokenGerente = login("gerente", "gerente123");
        tokenAtendente = login("atendente1", "atendente123");
    }

    @Test
    void deveLiberarCorsParaRedeLocalNoPerfilDev() throws Exception {
        mockMvc.perform(options("/api/quartos")
                        .header("Origin", "http://192.168.1.45:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://192.168.1.45:5173"));
    }

    @Test
    void deveCumprirFluxoCheckinCheckoutLimpezaManutencaoRBACEWhatsApp() throws Exception {
        // 1. Check-in sem valorTotal separado -> valorTotal = valorPagoCheckin e dataCheckoutPrevista calculada
        String payloadCheckin = """
                {
                  "quartoId": %d,
                  "nomeHospede": "Carlos Silva",
                  "quantidadePessoas": 2,
                  "dataCheckin": "2026-05-10",
                  "quantidadeDiarias": 3,
                  "valorPagoCheckin": 540.00
                }
                """.formatted(quarto01.getId());

        MvcResult resCheckin = mockMvc.perform(post("/api/hospedagens/checkin")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadCheckin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dataCheckoutPrevista").value("2026-05-13"))
                .andExpect(jsonPath("$.valorTotal").value(540.00))
                .andExpect(jsonPath("$.saldoAReceber").value(0.00))
                .andReturn();

        Long hospedagemId = objectMapper.readTree(resCheckin.getResponse().getContentAsString()).get("id").asLong();
        verify(notificacaoWhatsAppService, timeout(2000)).notificarCheckin(any());

        // 2. Atendente NÃO pode estornar check-in nem acessar relatório nem criar quarto
        mockMvc.perform(post("/api/hospedagens/" + hospedagemId + "/estornar")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Engano\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/relatorios/vacancia?dataInicio=2026-05-01&dataFim=2026-05-10")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/quartos")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"numero\":\"06\"}"))
                .andExpect(status().isForbidden());

        // 3. Check-out -> quarto vai para AGUARDANDO_LIMPEZA e notifica WhatsApp
        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusHospedagem").value("FINALIZADA"));

        verify(notificacaoWhatsAppService, timeout(2000)).notificarCheckoutPedidoLimpeza(any());
        clearInvocations(notificacaoWhatsAppService);

        // 4. Transição AGUARDANDO_LIMPEZA -> EM_LIMPEZA NÃO deve disparar WhatsApp
        mockMvc.perform(patch("/api/quartos/" + quarto01.getId() + "/status")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novoStatus\":\"EM_LIMPEZA\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_LIMPEZA"));

        verify(notificacaoWhatsAppService, never()).notificarQuartoDisponivel(any(), any());
        verify(notificacaoWhatsAppService, never()).notificarEntradaManutencao(any(), any(), any());

        // 5. EM_LIMPEZA -> DISPONIVEL dispara WhatsApp de quarto disponível
        mockMvc.perform(patch("/api/quartos/" + quarto01.getId() + "/status")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novoStatus\":\"DISPONIVEL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPONIVEL"));

        verify(notificacaoWhatsAppService, timeout(2000)).notificarQuartoDisponivel(eq("01"), any());

        // 6. EM_MANUTENCAO sem observação falha (400), com observação funciona
        mockMvc.perform(patch("/api/quartos/" + quarto01.getId() + "/status")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novoStatus\":\"EM_MANUTENCAO\",\"observacaoAtual\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/quartos/" + quarto01.getId() + "/status")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novoStatus\":\"EM_MANUTENCAO\",\"observacaoAtual\":\"Troca de chuveiro\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EM_MANUTENCAO"));

        verify(notificacaoWhatsAppService, timeout(2000))
                .notificarEntradaManutencao(eq("01"), eq("Troca de chuveiro"), any());
    }

    @Test
    void deveCalcularVacanciaEFaturamentoRespeitandoDataCriacaoCheckoutEfetivoEDeduplicacaoNoMesmoDia() throws Exception {
        // Janela consultada: 2026-05-01 a 2026-05-10 (10 dias)
        // quarto01 criado em 2026-01-01 -> 10 diárias disponíveis
        // quarto02 criado em 2026-05-06 -> 5 diárias disponíveis (06, 07, 08, 09, 10)
        // Total disponível = 15 diárias.

        // Hospedagem 1 (quarto01): Check-in 01/05 para 3 diárias (previsto 04/05), mas saiu antecipado em 01/05 às 19h!
        // Regra: max(dataCheckin.plusDays(1), dataCheckoutReal.toLocalDate()) = max(02/05, 01/05) = 02/05 (1 pernoite: 01/05)
        salvarHospedagem(quarto01, "Hóspede Saída Mesmo Dia", LocalDate.of(2026, 5, 1), 3,
                LocalDateTime.of(2026, 5, 1, 19, 0), StatusHospedagem.FINALIZADA,
                new BigDecimal("200.00"), BigDecimal.ZERO, new BigDecimal("200.00"), BigDecimal.ZERO);

        // Hospedagem 2 (quarto01): Novo check-in no MESMO dia 01/05 por 2 diárias (01/05 e 02/05 -> saída 03/05), ATIVA, pago parcial
        // Pernoite 01/05 NÃO pode contar em dobro! Pernoites únicos ocupados em quarto01 até aqui: {01/05, 02/05} = 2
        salvarHospedagem(quarto01, "Hóspede Novo Mesmo Dia", LocalDate.of(2026, 5, 1), 2,
                null, StatusHospedagem.ATIVA,
                new BigDecimal("400.00"), BigDecimal.ZERO, new BigDecimal("150.00"), BigDecimal.ZERO);

        // Hospedagem 3 (quarto02): RESERVADA cruzando o fim da janela: 09/05 por 4 diárias (09, 10, 11, 12 -> saída 13/05)
        // Apenas 2 de 4 diárias (50%) caem em [01/05, 10/05]. Total=800, Sinal=200 -> no período: Recebido=100, A Receber=300
        salvarHospedagem(quarto02, "Hóspede Reserva Futura", LocalDate.of(2026, 5, 9), 4,
                null, StatusHospedagem.RESERVADA,
                new BigDecimal("800.00"), new BigDecimal("200.00"), BigDecimal.ZERO, BigDecimal.ZERO);

        // Hospedagens ESTORNADA e CANCELADA devem ser ignoradas
        salvarHospedagem(quarto01, "Estornado", LocalDate.of(2026, 5, 5), 2,
                null, StatusHospedagem.ESTORNADA,
                new BigDecimal("500.00"), BigDecimal.ZERO, new BigDecimal("500.00"), BigDecimal.ZERO);
        salvarHospedagem(quarto02, "Cancelado", LocalDate.of(2026, 5, 7), 1,
                null, StatusHospedagem.CANCELADA,
                new BigDecimal("300.00"), new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO);

        MvcResult res = mockMvc.perform(get("/api/relatorios/vacancia")
                        .param("dataInicio", "2026-05-01")
                        .param("dataFim", "2026-05-10")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());

        assertThat(json.get("totalDiariasDisponiveis").asLong()).isEqualTo(15L);
        // Ocupadas: quarto01 = 2 (01/05 deduplicado + 02/05), quarto02 = 2 (09/05 + 10/05) => total = 4
        assertThat(json.get("totalDiariasOcupadas").asLong()).isEqualTo(4L);
        assertThat(json.get("totalDiariasVagas").asLong()).isEqualTo(11L);

        // Recebido: 200 (H1) + 150 (H2) + 100 (50% de H3) = 450.00
        // A Receber: 0 (H1) + 250 (H2) + 300 (50% de H3) = 550.00
        // Total = 1000.00 | Diária Média = 1000.00 / 4 = 250.00
        assertThat(new BigDecimal(json.get("faturamentoRecebido").asText())).isEqualByComparingTo("450.00");
        assertThat(new BigDecimal(json.get("faturamentoAReceber").asText())).isEqualByComparingTo("550.00");
        assertThat(new BigDecimal(json.get("faturamentoTotal").asText())).isEqualByComparingTo("1000.00");
        assertThat(new BigDecimal(json.get("diariaMedia").asText())).isEqualByComparingTo("250.00");

        // No dia 01/05, apenas quarto01 existia e estava ocupado -> 1 elegível, 1 ocupado, 0 vagos (ocupação nunca > 100%)
        JsonNode dia01 = json.get("disponibilidadeDiaria").get(0);
        assertThat(dia01.get("data").asText()).isEqualTo("2026-05-01");
        assertThat(dia01.get("totalQuartosElegiveis").asInt()).isEqualTo(1);
        assertThat(dia01.get("totalOcupados").asInt()).isEqualTo(1);
        assertThat(dia01.get("totalVagos").asInt()).isEqualTo(0);
    }

    @Test
    void deveGerenciarReservasFuturasConflitoDeDatasECancelamento() throws Exception {
        LocalDate hoje = LocalDate.now();
        LocalDate futura = hoje.plusDays(5);

        // 1. Agendar reserva futura não altera o status do quarto hoje (permanece DISPONIVEL)
        String payloadReservaFutura = """
                {
                  "quartoId": %d,
                  "nomeHospede": "Fernanda Lima",
                  "quantidadePessoas": 2,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 3,
                  "valorTotal": 600.00,
                  "valorAntecipado": 100.00
                }
                """.formatted(quarto01.getId(), futura.toString());

        MvcResult resReserva = mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadReservaFutura))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusHospedagem").value("RESERVADA"))
                .andReturn();

        Long reservaId = objectMapper.readTree(resReserva.getResponse().getContentAsString()).get("id").asLong();

        // O quarto continua DISPONÍVEL no banco
        Quarto q01Banco = quartoRepository.findById(quarto01.getId()).orElseThrow();
        assertThat(q01Banco.getStatus()).isEqualTo(StatusQuarto.DISPONIVEL);

        // GET /api/quartos deve retornar quarto DISPONIVEL com proximaReserva preenchida
        mockMvc.perform(get("/api/quartos")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("DISPONIVEL"))
                .andExpect(jsonPath("$[0].hospedagemAtual").doesNotExist())
                .andExpect(jsonPath("$[0].proximaReserva.nomeHospede").value("Fernanda Lima"))
                .andExpect(jsonPath("$[0].proximaReserva.dataCheckin").value(futura.toString()));

        // 2. Conflito de datas ao tentar nova reserva sobreposta (futura + 1 até futura + 4)
        String payloadConflito = """
                {
                  "quartoId": %d,
                  "nomeHospede": "Outro Cliente",
                  "quantidadePessoas": 1,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 3,
                  "valorTotal": 500.00
                }
                """.formatted(quarto01.getId(), futura.plusDays(1).toString());

        mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadConflito))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("Conflito de datas no Quarto 01")));

        // 3. Reserva para HOJE no quarto02 deve colocar o quarto como RESERVADO
        String payloadHoje = """
                {
                  "quartoId": %d,
                  "nomeHospede": "Chegada Hoje",
                  "quantidadePessoas": 2,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 2,
                  "valorTotal": 400.00
                }
                """.formatted(quarto02.getId(), hoje.toString());

        mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadHoje))
                .andExpect(status().isCreated());

        Quarto q02Banco = quartoRepository.findById(quarto02.getId()).orElseThrow();
        assertThat(q02Banco.getStatus()).isEqualTo(StatusQuarto.RESERVADO);

        // 3.1 Listagem de reservas ativas (GET /api/hospedagens/reservas)
        mockMvc.perform(get("/api/hospedagens/reservas")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nomeHospede").value("Chegada Hoje"))
                .andExpect(jsonPath("$[1].nomeHospede").value("Fernanda Lima"));

        // 4. Cancelamento de reserva (com motivo obrigatório)
        mockMvc.perform(post("/api/hospedagens/" + reservaId + "/cancelar")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\": \"Desistência do hóspede\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusHospedagem").value("CANCELADA"));

        // Verifica que o histórico registrou o cancelamento com o motivo
        List<br.com.pousada.gestao.domain.entity.HistoricoOperacao> historicos = historicoRepository.findAll();
        assertThat(historicos).anyMatch(h ->
                h.getTipoOperacao().equals("CANCELAMENTO_RESERVA") &&
                h.getDetalhes().contains("Desistência do hóspede")
        );

        // Após cancelamento, proximaReserva no quarto01 volta a ser nula
        mockMvc.perform(get("/api/quartos")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].proximaReserva").doesNotExist());
    }

    @Test
    void deveRenovarDiariasValidandoConflitosEEditarComAuditoria() throws Exception {
        LocalDate hoje = LocalDate.now();

        // Checkin de 2 diárias no quarto01 (de hoje até hoje + 2)
        Hospedagem ativa = salvarHospedagem(quarto01, "Lucas Hóspede", hoje, 2,
                null, StatusHospedagem.ATIVA,
                new BigDecimal("400.00"), BigDecimal.ZERO, new BigDecimal("400.00"), BigDecimal.ZERO);
        quarto01.setStatus(StatusQuarto.OCUPADO);
        quartoRepository.save(quarto01);

        // Reserva futura agendada para hoje + 3 até hoje + 5
        salvarHospedagem(quarto01, "Próximo Hóspede", hoje.plusDays(3), 2,
                null, StatusHospedagem.RESERVADA,
                new BigDecimal("400.00"), new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO);

        // 1. Tentar renovar por +2 diárias (de hoje+2 até hoje+4) -> conflito com reserva de hoje+3!
        mockMvc.perform(patch("/api/hospedagens/" + ativa.getId() + "/renovar")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "diariasAdicionais": 2,
                                  "valorAdicional": 400.00,
                                  "valorPagoAgora": 0.00,
                                  "observacao": "Quer esticar a viagem"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("Conflito de datas no Quarto 01")));

        // 2. Renovar por +1 diária (de hoje+2 até hoje+3) -> sem sobreposição, deve funcionar!
        mockMvc.perform(patch("/api/hospedagens/" + ativa.getId() + "/renovar")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "diariasAdicionais": 1,
                                  "valorAdicional": 200.00,
                                  "valorPagoAgora": 200.00,
                                  "observacao": "Fica mais 1 dia"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadeDiarias").value(3))
                .andExpect(jsonPath("$.valorTotal").value(600.00))
                .andExpect(jsonPath("$.totalRecebido").value(600.00))
                .andExpect(jsonPath("$.saldoAReceber").value(0.00))
                .andExpect(jsonPath("$.mensagemWhatsapp").isNotEmpty());

        // 3. Finalizar hospedagem para testar regras de edição pós-checkout
        ativa = hospedagemRepository.findById(ativa.getId()).orElseThrow();
        ativa.setStatusHospedagem(StatusHospedagem.FINALIZADA);
        ativa.setDataCheckoutReal(LocalDateTime.now());
        hospedagemRepository.save(ativa);

        // 4. Atendente tenta editar hospedagem finalizada -> bloqueado
        mockMvc.perform(put("/api/hospedagens/" + ativa.getId())
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nomeHospede": "Lucas Alterado",
                                  "quantidadePessoas": 2,
                                  "valorTotal": 600.00,
                                  "valorPagoCheckin": 600.00,
                                  "motivo": "Correção de grafia"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("Apenas usuários com perfil GERENTE podem editar hospedagens já finalizadas")));

        // 5. Gerente edita hospedagem finalizada -> permitido com motivo e auditoria registrada
        mockMvc.perform(put("/api/hospedagens/" + ativa.getId())
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nomeHospede": "Lucas Corrigido",
                                  "quantidadePessoas": 2,
                                  "valorTotal": 650.00,
                                  "valorPagoCheckin": 600.00,
                                  "motivo": "Ajuste de consumo pós-fechamento"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeHospede").value("Lucas Corrigido"))
                .andExpect(jsonPath("$.valorTotal").value(650.00));
    }

    // ─── Item 4: Histórico de hospedagens ─────────────────────────────────────

    @Test
    void deveListarHistoricoPaginadoComFiltros() throws Exception {
        LocalDate hoje = LocalDate.now();

        // Cria hospedagens com status variados
        salvarHospedagem(quarto01, "Carlos Silva", hoje.minusDays(10), 3,
                hoje.minusDays(7).atStartOfDay(), StatusHospedagem.FINALIZADA,
                new BigDecimal("600.00"), BigDecimal.ZERO, new BigDecimal("600.00"), BigDecimal.ZERO);
        salvarHospedagem(quarto01, "Ana Beatriz", hoje.minusDays(5), 2,
                null, StatusHospedagem.ATIVA,
                new BigDecimal("400.00"), BigDecimal.ZERO, new BigDecimal("400.00"), BigDecimal.ZERO);
        salvarHospedagem(quarto02, "Carlos Pereira", hoje.minusDays(20), 5,
                hoje.minusDays(15).atStartOfDay(), StatusHospedagem.FINALIZADA,
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"), BigDecimal.ZERO);
        salvarHospedagem(quarto02, "Fernanda Oliveira", hoje.plusDays(5), 3,
                null, StatusHospedagem.RESERVADA,
                new BigDecimal("900.00"), new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO);
        salvarHospedagem(quarto01, "Maria Santos", hoje.minusDays(30), 2,
                null, StatusHospedagem.CANCELADA,
                new BigDecimal("400.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        // 1. Sem filtros: retorna todos os 5 registros (paginados, 20 por página)
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content").isArray());

        // 2. Filtro por status=FINALIZADA: deve retornar 2
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("status", "FINALIZADA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // 3. Filtro por status=RESERVADA: deve retornar 1
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("status", "RESERVADA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].nomeHospede").value("Fernanda Oliveira"));

        // 4. Filtro por nomeHospede=Carlos: deve retornar 2 (Carlos Silva e Carlos Pereira)
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("nomeHospede", "Carlos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // 5. Filtro por quartoId
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .param("quartoId", String.valueOf(quarto02.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        // 6. Filtro por dataInicio e dataFim abrangendo apenas os últimos 7 dias
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("dataInicio", hoje.minusDays(7).toString())
                        .param("dataFim", hoje.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)); // Ana Beatriz: checkin hoje-5

        // 7. Ordenação padrão DESC: o primeiro resultado deve ter dataCheckin mais recente
        MvcResult resultOrdem = mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("status", "FINALIZADA"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(resultOrdem.getResponse().getContentAsString());
        JsonNode content = body.get("content");
        assertThat(content).isNotNull();
        String primeiroCheckin = content.get(0).get("dataCheckin").asText();
        String segundoCheckin = content.get(1).get("dataCheckin").asText();
        assertThat(primeiroCheckin).isGreaterThan(segundoCheckin);

        // 8. Paginação: size=2 → page 0 tem 2 itens, totalElements=5, last=false
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.last").value(false));
    }

    @Test
    void deveExportarCsvDoHistoricoComFiltros() throws Exception {
        LocalDate hoje = LocalDate.now();
        salvarHospedagem(quarto01, "Carlos Export", hoje.minusDays(3), 2,
                hoje.minusDays(1).atStartOfDay(), StatusHospedagem.FINALIZADA,
                new BigDecimal("500.00"), BigDecimal.ZERO, new BigDecimal("500.00"), BigDecimal.ZERO);

        MvcResult result = mockMvc.perform(get("/api/hospedagens/exportar/csv")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .param("status", "FINALIZADA"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andExpect(header().exists("Content-Disposition"))
                .andReturn();

        String csv = result.getResponse().getContentAsString();
        assertThat(csv).contains("Quarto;Hóspede;Status;Pessoas;Check-in;Saída Prevista;Check-out Real;Diárias;Valor Total;Valor Antecipado;Valor Check-in;Valor Check-out;Total Recebido;Saldo a Receber;Registrado Por");
        assertThat(csv).contains("Carlos Export");
        assertThat(csv).contains("FINALIZADA");
        assertThat(csv).contains("500,00");
    }

    // ─── Item 5: Alteração de nome e senha de usuários ────────────────────────

    @Test
    void devePermitirUsuarioAtualizarProprioNomeESenhaComSenhaAtualCorreta() throws Exception {
        // 1. Tentar alterar senha fornecendo senha atual errada -> deve retornar 400
        mockMvc.perform(put("/api/usuarios/meu-perfil")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nome": "Atendente Modificado",
                                  "senhaAtual": "senhaErrada123",
                                  "novaSenha": "novaSenhaValida123"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Senha atual incorreta."));

        // 2. Tentar nova senha curta (< 8 chars) -> deve retornar 400
        mockMvc.perform(put("/api/usuarios/meu-perfil")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nome": "Atendente Modificado",
                                  "senhaAtual": "atendente123",
                                  "novaSenha": "123"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // 3. Atualizar com sucesso nome e senha
        mockMvc.perform(put("/api/usuarios/meu-perfil")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nome": "Atendente Renomeado",
                                  "senhaAtual": "atendente123",
                                  "novaSenha": "novaSenhaValida123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Atendente Renomeado"))
                .andExpect(jsonPath("$.login").value("atendente1"));

        // 4. Nova senha funciona para login
        String novoToken = login("atendente1", "novaSenhaValida123");
        assertThat(novoToken).isNotBlank();

        // 5. Senha antiga não funciona mais
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"atendente1\",\"senha\":\"atendente123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void devePermitirGerenteListarCriarEAtualizarUsuariosERedefinirSenhaSemSenhaAntiga() throws Exception {
        Usuario atendente = usuarioRepository.findByLogin("atendente1").orElseThrow();

        // 1. Atendente comum não pode acessar GET /api/usuarios -> 403 Forbidden
        mockMvc.perform(get("/api/usuarios")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isForbidden());

        // 2. Gerente lista todos os usuários -> 200 OK
        mockMvc.perform(get("/api/usuarios")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        // 3. Gerente cadastra novo atendente
        mockMvc.perform(post("/api/usuarios")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nome": "Novo Atendente Teste",
                                  "login": "atendente_novo",
                                  "senha": "senhaInicial123",
                                  "perfil": "ATENDENTE"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Novo Atendente Teste"))
                .andExpect(jsonPath("$.login").value("atendente_novo"))
                .andExpect(jsonPath("$.ativo").value(true));

        // Novo atendente consegue logar
        String tokenNovo = login("atendente_novo", "senhaInicial123");
        assertThat(tokenNovo).isNotBlank();

        // 4. Gerente redefine senha de atendente existente sem precisar da senha antiga
        mockMvc.perform(put("/api/usuarios/" + atendente.getId())
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nome": "Atendente Atualizado Pelo Gerente",
                                  "perfil": "ATENDENTE",
                                  "ativo": true,
                                  "novaSenha": "senhaResetadaPeloGerente123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Atendente Atualizado Pelo Gerente"));

        // Atendente consegue logar com a senha redefinida pelo gerente
        String tokenResetado = login("atendente1", "senhaResetadaPeloGerente123");
        assertThat(tokenResetado).isNotBlank();

        // 5. Gerente não pode inativar a si próprio
        mockMvc.perform(put("/api/usuarios/" + gerente.getId())
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "nome": "Gerente Geral",
                                  "perfil": "GERENTE",
                                  "ativo": false
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("Você não pode inativar seu próprio usuário."));
    }

    private String login(String login, String senha) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"" + login + "\",\"senha\":\"" + senha + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private Usuario criarUsuario(String nome, String login, String senha, PerfilUsuario perfil) {
        Usuario u = new Usuario();
        u.setNome(nome);
        u.setLogin(login);
        u.setSenhaHash(passwordEncoder.encode(senha));
        u.setPerfil(perfil);
        u.setAtivo(true);
        return usuarioRepository.save(u);
    }

    private Quarto criarQuarto(String numero, LocalDate dataCriacao) {
        Quarto q = new Quarto();
        q.setNumero(numero);
        q.setDescricao("Quarto " + numero);
        q.setCapacidadeMaxima(3);
        q.setDiariaPadrao(new BigDecimal("200.00"));
        q.setStatus(StatusQuarto.DISPONIVEL);
        q.setAtivo(true);
        q.setDataCriacao(dataCriacao);
        return quartoRepository.save(q);
    }

    private Hospedagem salvarHospedagem(Quarto quarto,
                                        String hospede,
                                        LocalDate checkin,
                                        int diarias,
                                        LocalDateTime checkoutReal,
                                        StatusHospedagem status,
                                        BigDecimal valorTotal,
                                        BigDecimal valorAntecipado,
                                        BigDecimal valorPagoCheckin,
                                        BigDecimal valorPagoCheckout) {
        Hospedagem h = new Hospedagem();
        h.setQuarto(quarto);
        h.setUsuarioRegistro(gerente);
        h.setNomeHospede(hospede);
        h.setQuantidadePessoas(2);
        h.setDataCheckin(checkin);
        h.setQuantidadeDiarias(diarias);
        h.setDataCheckoutPrevista(checkin.plusDays(diarias));
        h.setDataCheckoutReal(checkoutReal);
        h.setStatusHospedagem(status);
        h.setValorTotal(valorTotal);
        h.setValorAntecipado(valorAntecipado);
        h.setValorPagoCheckin(valorPagoCheckin);
        h.setValorPagoCheckout(valorPagoCheckout);
        return hospedagemRepository.save(h);
    }

    @Test
    void deveFalharAoCancelarReservaSemMotivo() throws Exception {
        LocalDate amanha = LocalDate.now().plusDays(1);
        Hospedagem reserva = salvarHospedagem(quarto01, "Hóspede Sem Motivo", amanha, 2,
                null, StatusHospedagem.RESERVADA,
                new BigDecimal("200.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        // Sem body → 400
        mockMvc.perform(post("/api/hospedagens/" + reserva.getId() + "/cancelar")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        // Motivo em branco → 400
        mockMvc.perform(post("/api/hospedagens/" + reserva.getId() + "/cancelar")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\": \"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deveCancelarReservaComMotivoERegistrarHistorico() throws Exception {
        LocalDate amanha = LocalDate.now().plusDays(1);
        Hospedagem reserva = salvarHospedagem(quarto01, "Hóspede Auditado", amanha, 2,
                null, StatusHospedagem.RESERVADA,
                new BigDecimal("300.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        quarto01.setStatus(StatusQuarto.RESERVADO);
        quartoRepository.save(quarto01);

        mockMvc.perform(post("/api/hospedagens/" + reserva.getId() + "/cancelar")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\": \"Erro de lançamento\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusHospedagem").value("CANCELADA"));

        List<br.com.pousada.gestao.domain.entity.HistoricoOperacao> historicos = historicoRepository.findAll();
        assertThat(historicos).anyMatch(h ->
                h.getTipoOperacao().equals("CANCELAMENTO_RESERVA") &&
                h.getDetalhes().contains("Erro de lançamento") &&
                h.getDetalhes().contains("Hóspede Auditado")
        );
    }

    // ─────────────────────────────────────────────────────────────────
    //  Testes de permissões do perfil VISUALIZADOR
    // ─────────────────────────────────────────────────────────────────

    @Test
    void visualizadorDeveConseguirListarQuartosESerBloqueadoEmMutacoes() throws Exception {
        // Cria uma hospedagem ativa no quarto01 para testar omissão de valores financeiros
        salvarHospedagem(quarto01, "Hóspede Visível", LocalDate.now(), 2,
                null, StatusHospedagem.ATIVA,
                new BigDecimal("400.00"), BigDecimal.ZERO, new BigDecimal("200.00"), BigDecimal.ZERO);
        quarto01.setStatus(StatusQuarto.OCUPADO);
        quartoRepository.save(quarto01);

        // Gerente cria usuário VISUALIZADOR via endpoint
        mockMvc.perform(post("/api/usuarios")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Painel TV\",\"login\":\"visualizador_test\",\"senha\":\"senha12345\",\"perfil\":\"VISUALIZADOR\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.perfil").value("VISUALIZADOR"));

        String tokenVisualizador = login("visualizador_test", "senha12345");

        // GET /api/quartos → 200 OK com valores financeiros omitidos
        mockMvc.perform(get("/api/quartos")
                        .header("Authorization", "Bearer " + tokenVisualizador))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numero").value("01"))
                .andExpect(jsonPath("$[0].status").value("OCUPADO"))
                .andExpect(jsonPath("$[0].diariaPadrao").doesNotExist())
                .andExpect(jsonPath("$[0].hospedagemAtual.nomeHospede").value("Hóspede Visível"))
                .andExpect(jsonPath("$[0].hospedagemAtual.valorTotal").doesNotExist())
                .andExpect(jsonPath("$[0].hospedagemAtual.saldoAReceber").doesNotExist());

        // POST /api/hospedagens/checkin → 403 Forbidden
        mockMvc.perform(post("/api/hospedagens/checkin")
                        .header("Authorization", "Bearer " + tokenVisualizador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quartoId\":1,\"nomeHospede\":\"Teste\",\"quantidadePessoas\":1," +
                                 "\"dataCheckin\":\"2026-12-01\",\"quantidadeDiarias\":2,\"valorPagoCheckin\":200}"))
                .andExpect(status().isForbidden());

        // POST /api/hospedagens/reserva → 403 Forbidden
        mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenVisualizador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quartoId\":1,\"nomeHospede\":\"Teste\",\"quantidadePessoas\":1," +
                                 "\"dataCheckin\":\"2026-12-01\",\"quantidadeDiarias\":2,\"valorTotal\":200}"))
                .andExpect(status().isForbidden());

        // PATCH /api/quartos/{id}/status → 403 Forbidden
        mockMvc.perform(patch("/api/quartos/" + quarto01.getId() + "/status")
                        .header("Authorization", "Bearer " + tokenVisualizador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"novoStatus\":\"EM_MANUTENCAO\",\"observacao\":\"Teste\"}"))
                .andExpect(status().isForbidden());

        // POST /api/quartos/{id}/checkout → 403 Forbidden
        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenVisualizador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        // GET /api/hospedagens (histórico financeiro) → 403 Forbidden
        mockMvc.perform(get("/api/hospedagens")
                        .header("Authorization", "Bearer " + tokenVisualizador))
                .andExpect(status().isForbidden());

        // GET /api/hospedagens/reservas → 403 Forbidden
        mockMvc.perform(get("/api/hospedagens/reservas")
                        .header("Authorization", "Bearer " + tokenVisualizador))
                .andExpect(status().isForbidden());

        // GET /api/relatorios/ocupacao → 403 Forbidden
        mockMvc.perform(get("/api/relatorios/ocupacao")
                        .header("Authorization", "Bearer " + tokenVisualizador))
                .andExpect(status().isForbidden());

        // GET /api/usuarios → 403 Forbidden
        mockMvc.perform(get("/api/usuarios")
                        .header("Authorization", "Bearer " + tokenVisualizador))
                .andExpect(status().isForbidden());

        // PUT /api/usuarios/meu-perfil → 403 Forbidden
        mockMvc.perform(put("/api/usuarios/meu-perfil")
                        .header("Authorization", "Bearer " + tokenVisualizador)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Hack\",\"senhaAtual\":\"senha12345\",\"novaSenha\":\"novaSenha9\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void deveRegistrarCafeDaManhaEFaturamentoParaEmpresaConveniadaComRelatorioEQuitacao() throws Exception {
        EmpresaConveniada lima = new EmpresaConveniada();
        lima.setNome("Lima Transportes");
        lima.setAtivo(true);
        lima = empresaRepository.save(lima);

        EmpresaConveniada clc = new EmpresaConveniada();
        clc.setNome("CLC");
        clc.setAtivo(true);
        empresaRepository.save(clc);

        // 1. Atendente lista empresas ativas
        mockMvc.perform(get("/api/empresas?apenasAtivas=true")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 2. Atendente não pode cadastrar empresa (403); Gerente pode (201)
        mockMvc.perform(post("/api/empresas")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Nova Empresa\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/empresas")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Transportadora Sul\",\"ativo\":true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nome").value("Transportadora Sul"));

        // 3. Check-in com café da manhã incluso e faturado para Lima Transportes
        LocalDate hoje = LocalDate.now();
        String payloadCheckin = """
                {
                  "quartoId": %d,
                  "nomeHospede": "João Motorista",
                  "quantidadePessoas": 1,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 3,
                  "valorPagoCheckin": 0.00,
                  "valorTotal": 540.00,
                  "cafeManhaIncluso": true,
                  "faturadoEmpresa": true,
                  "empresaId": %d
                }
                """.formatted(quarto01.getId(), hoje, lima.getId());

        MvcResult resCheckin = mockMvc.perform(post("/api/hospedagens/checkin")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadCheckin))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cafeManhaIncluso").value(true))
                .andExpect(jsonPath("$.faturadoEmpresa").value(true))
                .andExpect(jsonPath("$.nomeEmpresa").value("Lima Transportes"))
                .andExpect(jsonPath("$.statusPagamentoEmpresa").value("PENDENTE"))
                .andExpect(jsonPath("$.totalRecebido").value(0))
                .andReturn();

        Long hospId = objectMapper.readTree(resCheckin.getResponse().getContentAsString()).get("id").asLong();

        // 4. Mapa de quartos reflete café da manhã e empresa
        mockMvc.perform(get("/api/quartos")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hospedagemAtual.cafeManhaIncluso").value(true))
                .andExpect(jsonPath("$[0].hospedagemAtual.faturadoEmpresa").value(true))
                .andExpect(jsonPath("$[0].hospedagemAtual.nomeEmpresa").value("Lima Transportes"));

        // 5. Check-out tentando cobrar valor no balcão deve falhar; check-out com 0 funciona
        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valorPagoCheckout\": 100.00}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valorPagoCheckout\": 0.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusHospedagem").value("FINALIZADA"))
                .andExpect(jsonPath("$.totalRecebido").value(0));

        // 6. Relatório por empresa e período (antes da quitação)
        mockMvc.perform(get("/api/relatorios/empresas")
                        .param("empresaId", String.valueOf(lima.getId()))
                        .param("dataInicio", hoje.minusDays(1).toString())
                        .param("dataFim", hoje.plusDays(1).toString())
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.empresa.nome").value("Lima Transportes"))
                .andExpect(jsonPath("$.totalHospedagens").value(1))
                .andExpect(jsonPath("$.totalDiarias").value(3))
                .andExpect(jsonPath("$.totalPendente").value(540.00))
                .andExpect(jsonPath("$.totalPago").value(0))
                .andExpect(jsonPath("$.valorTotalGeral").value(540.00))
                .andExpect(jsonPath("$.itens[0].cafeManhaIncluso").value(true));

        // 7. Quitar hospedagem da empresa e verificar histórico + relatório atualizado
        mockMvc.perform(patch("/api/hospedagens/" + hospId + "/quitar-empresa")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusPagamentoEmpresa").value("PAGO"));

        assertThat(historicoRepository.findAll()).anyMatch(h ->
                "QUITACAO_EMPRESA".equals(h.getTipoOperacao()) &&
                h.getDetalhes().contains("Lima Transportes")
        );

        mockMvc.perform(get("/api/relatorios/empresas")
                        .param("empresaId", String.valueOf(lima.getId()))
                        .param("dataInicio", hoje.minusDays(1).toString())
                        .param("dataFim", hoje.plusDays(1).toString())
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPendente").value(0))
                .andExpect(jsonPath("$.totalPago").value(540.00));
    }

    @Test
    void deveConsultarTabelaCafeParaTodosPerfisEAtualizarApenasComoGerente() throws Exception {
        criarUsuario("Visualizador Cafe", "vis_cafe", "senha12345", PerfilUsuario.VISUALIZADOR);
        String tokenVis = login("vis_cafe", "senha12345");

        // 1. GERENTE, ATENDENTE e VISUALIZADOR conseguem consultar (200 OK)
        mockMvc.perform(get("/api/configuracoes/tabela-cafe")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valoresHospedagem").isArray())
                .andExpect(jsonPath("$.valorCafeIndividual").isNumber());

        mockMvc.perform(get("/api/configuracoes/tabela-cafe")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/configuracoes/tabela-cafe")
                        .header("Authorization", "Bearer " + tokenVis))
                .andExpect(status().isOk());

        String payloadUpdate = """
                {
                  "valoresHospedagem": [
                    { "tipo": "Single", "descricao": "1 pessoa", "valorDiaria": 165.00 },
                    { "tipo": "Casal", "descricao": "2 pessoas", "valorDiaria": 240.00 }
                  ],
                  "valorCafeIndividual": 30.00,
                  "itensCafeManha": "Café, leite, suco, pães, bolo e frutas.",
                  "observacoes": "Servido das 07h às 09h30."
                }
                """;

        // 2. ATENDENTE e VISUALIZADOR recebem 403 Forbidden no PUT
        mockMvc.perform(put("/api/configuracoes/tabela-cafe")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUpdate))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/configuracoes/tabela-cafe")
                        .header("Authorization", "Bearer " + tokenVis)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUpdate))
                .andExpect(status().isForbidden());

        // 3. GERENTE consegue atualizar (200 OK) e grava auditoria em historico_operacoes
        mockMvc.perform(put("/api/configuracoes/tabela-cafe")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadUpdate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorCafeIndividual").value(30.00))
                .andExpect(jsonPath("$.valoresHospedagem[0].tipo").value("Single"))
                .andExpect(jsonPath("$.valoresHospedagem[0].valorDiaria").value(165.00))
                .andExpect(jsonPath("$.itensCafeManha").value("Café, leite, suco, pães, bolo e frutas."));

        assertThat(historicoRepository.findAll()).anyMatch(h ->
                "ATUALIZACAO_TABELA_CAFE".equals(h.getTipoOperacao()) &&
                h.getUsuario().getId().equals(gerente.getId())
        );

        // 4. Endpoint de auditoria não quebra com quarto nulo
        mockMvc.perform(get("/api/auditoria")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk());
    }

    @Test
    void devePermitirReservaParaHojeEmLimpezaComCafeEEmpresaEHerdarNoCheckin() throws Exception {
        LocalDate hoje = LocalDate.now();
        quarto01.setStatus(StatusQuarto.AGUARDANDO_LIMPEZA);
        quartoRepository.save(quarto01);

        EmpresaConveniada lima = new EmpresaConveniada();
        lima.setNome("Lima Transportes");
        lima.setAtivo(true);
        lima = empresaRepository.save(lima);

        EmpresaConveniada inativa = new EmpresaConveniada();
        inativa.setNome("Empresa Inativa");
        inativa.setAtivo(false);
        inativa = empresaRepository.save(inativa);

        // 1. Tentativa com empresa inativa -> 400 Bad Request
        String payloadInvalido = """
                {
                  "quartoId": %d,
                  "nomeHospede": "Teste Inativo",
                  "quantidadePessoas": 1,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 2,
                  "valorTotal": 300.00,
                  "cafeManhaIncluso": true,
                  "faturadoEmpresa": true,
                  "empresaId": %d
                }
                """.formatted(quarto01.getId(), hoje, inativa.getId());

        mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadInvalido))
                .andExpect(status().isBadRequest());

        // 2. Reserva para hoje em quarto AGUARDANDO_LIMPEZA com café e Lima Transportes -> 201 Created
        String payloadReserva = """
                {
                  "quartoId": %d,
                  "nomeHospede": "Roberto Conveniado",
                  "quantidadePessoas": 2,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 2,
                  "valorTotal": 440.00,
                  "cafeManhaIncluso": true,
                  "faturadoEmpresa": true,
                  "empresaId": %d
                }
                """.formatted(quarto01.getId(), hoje, lima.getId());

        MvcResult resReserva = mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadReserva))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cafeManhaIncluso").value(true))
                .andExpect(jsonPath("$.faturadoEmpresa").value(true))
                .andExpect(jsonPath("$.nomeEmpresa").value("Lima Transportes"))
                .andExpect(jsonPath("$.statusPagamentoEmpresa").value("PENDENTE"))
                .andReturn();

        Long reservaId = objectMapper.readTree(resReserva.getResponse().getContentAsString()).get("id").asLong();

        // Quarto continua em AGUARDANDO_LIMPEZA até a equipe liberar
        Quarto q01Atual = quartoRepository.findById(quarto01.getId()).orElseThrow();
        assertThat(q01Atual.getStatus()).isEqualTo(StatusQuarto.AGUARDANDO_LIMPEZA);

        // 3. Quarto em EM_LIMPEZA também aceita reserva para hoje
        quarto02.setStatus(StatusQuarto.EM_LIMPEZA);
        quartoRepository.save(quarto02);
        String payloadLimpeza = """
                {
                  "quartoId": %d,
                  "nomeHospede": "Ana Limpeza",
                  "quantidadePessoas": 1,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 1,
                  "valorTotal": 180.00
                }
                """.formatted(quarto02.getId(), hoje);

        mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadLimpeza))
                .andExpect(status().isCreated());

        // 4. Check-in a partir da reserva sem reenviar empresa/café herda automaticamente da reserva
        String payloadCheckinHeranca = """
                {
                  "quartoId": %d,
                  "reservaId": %d,
                  "nomeHospede": "Roberto Conveniado",
                  "quantidadePessoas": 2,
                  "dataCheckin": "%s",
                  "quantidadeDiarias": 2,
                  "valorPagoCheckin": 0.00,
                  "valorTotal": 440.00
                }
                """.formatted(quarto01.getId(), reservaId, hoje);

        mockMvc.perform(post("/api/hospedagens/checkin")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadCheckinHeranca))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cafeManhaIncluso").value(true))
                .andExpect(jsonPath("$.faturadoEmpresa").value(true))
                .andExpect(jsonPath("$.nomeEmpresa").value("Lima Transportes"));

        // 5. Execução do scheduler diário (hoje e amanhã) sem webhook configurado não gera erro
        alertaReservasSchedulerService.notificarReservasDeHoje();
        alertaReservasSchedulerService.notificarReservasDeAmanha();
    }

    @Test
    void deveConsultarDisponibilidadePorPeriodoConsistenteComValidacaoDeConflito() throws Exception {
        LocalDate hoje = LocalDate.now();
        // Quarto 01 tem reserva de hoje+2 até hoje+5
        salvarHospedagem(quarto01, "Maria Conflito", hoje.plusDays(2), 3,
                null, StatusHospedagem.RESERVADA,
                new BigDecimal("600.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        // Quarto 02 está em AGUARDANDO_LIMPEZA hoje -> disponível para reserva hoje e datas futuras
        quarto02.setStatus(StatusQuarto.AGUARDANDO_LIMPEZA);
        quartoRepository.save(quarto02);

        // Consulta para período hoje+3 por 2 diárias (invade reserva do quarto 01, livre no quarto 02)
        mockMvc.perform(get("/api/hospedagens/disponibilidade")
                        .param("dataEntrada", hoje.plusDays(3).toString())
                        .param("diarias", "2")
                        .header("Authorization", "Bearer " + tokenAtendente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].numero").value("01"))
                .andExpect(jsonPath("$[0].disponivelNoPeriodo").value(false))
                .andExpect(jsonPath("$[0].motivoIndisponibilidade").value(org.hamcrest.Matchers.containsString("Maria Conflito")))
                .andExpect(jsonPath("$[1].numero").value("02"))
                .andExpect(jsonPath("$[1].disponivelNoPeriodo").value(true))
                .andExpect(jsonPath("$[1].motivoIndisponibilidade").doesNotExist());

        // Consistência: tentar criar reserva no quarto 01 para hoje+3 (2 diárias) deve retornar 400
        mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "quartoId": %d,
                                  "nomeHospede": "Outro Hospede",
                                  "quantidadePessoas": 2,
                                  "dataCheckin": "%s",
                                  "quantidadeDiarias": 2,
                                  "valorTotal": 400.00
                                }
                                """.formatted(quarto01.getId(), hoje.plusDays(3))))
                .andExpect(status().isBadRequest());

        // Quarto 02 em EM_MANUTENCAO hoje -> indisponível para hoje, mas disponível para hoje+5
        quarto02.setStatus(StatusQuarto.EM_MANUTENCAO);
        quartoRepository.save(quarto02);

        mockMvc.perform(get("/api/hospedagens/disponibilidade")
                        .param("dataEntrada", hoje.toString())
                        .param("diarias", "1")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].disponivelNoPeriodo").value(false))
                .andExpect(jsonPath("$[1].motivoIndisponibilidade").value("Quarto em manutenção hoje"));

        mockMvc.perform(get("/api/hospedagens/disponibilidade")
                        .param("dataEntrada", hoje.plusDays(5).toString())
                        .param("diarias", "2")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].disponivelNoPeriodo").value(true))
                .andExpect(jsonPath("$[1].disponivelNoPeriodo").value(true));
    }

    @Test
    void deveBloquearCheckoutParticularComSaldoPendenteELiberarAposQuitacaoIntegral() throws Exception {
        LocalDate hoje = LocalDate.now();
        Hospedagem ativa = salvarHospedagem(quarto01, "Cliente Parcial", hoje, 2,
                null, StatusHospedagem.ATIVA,
                new BigDecimal("400.00"), BigDecimal.ZERO, new BigDecimal("220.00"), BigDecimal.ZERO);
        quarto01.setStatus(StatusQuarto.OCUPADO);
        quartoRepository.save(quarto01);

        // 1. Tentar check-out com 0,00 -> 400 Bad Request, quarto permanece OCUPADO
        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valorPagoCheckout\": 0.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("Falta receber")))
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("180,00")));

        assertThat(quartoRepository.findById(quarto01.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusQuarto.OCUPADO);
        assertThat(hospedagemRepository.findById(ativa.getId()).orElseThrow().getStatusHospedagem())
                .isEqualTo(StatusHospedagem.ATIVA);

        // 2. Tentar check-out com pagamento parcial (80,00 de 180,00) -> 400 Bad Request
        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valorPagoCheckout\": 80.00, \"formaPagamento\": \"PIX\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value(org.hamcrest.Matchers.containsString("100,00")));

        assertThat(quartoRepository.findById(quarto01.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusQuarto.OCUPADO);

        // 3. Check-out com quitação integral (180,00 via PIX) -> 200 OK e quarto AGUARDANDO_LIMPEZA
        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valorPagoCheckout\": 180.00, \"formaPagamento\": \"PIX\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusHospedagem").value("FINALIZADA"))
                .andExpect(jsonPath("$.saldoAReceber").value(0));

        assertThat(quartoRepository.findById(quarto01.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusQuarto.AGUARDANDO_LIMPEZA);
    }

    @Test
    void deveRegistrarERetornarTrilhaCompletaDeResponsaveisNoHistorico() throws Exception {
        criarUsuario("Atendente 2", "atendente2", "atendente123", PerfilUsuario.ATENDENTE);
        String tokenAtendente2 = login("atendente2", "atendente123");
        LocalDate hoje = LocalDate.now();

        // 1. Fluxo A -> B -> C: Reserva (Atendente 1) -> Check-in (Atendente 2) -> Check-out (Gerente Geral)
        MvcResult resReserva = mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "quartoId": %d,
                                  "nomeHospede": "Hospede Trilha",
                                  "quantidadePessoas": 2,
                                  "dataCheckin": "%s",
                                  "quantidadeDiarias": 2,
                                  "valorTotal": 400.00,
                                  "valorAntecipado": 100.00
                                }
                                """.formatted(quarto01.getId(), hoje)))
                .andExpect(status().isCreated())
                .andReturn();
        Long reservaId = objectMapper.readTree(resReserva.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/hospedagens/checkin")
                        .header("Authorization", "Bearer " + tokenAtendente2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "quartoId": %d,
                                  "reservaId": %d,
                                  "nomeHospede": "Hospede Trilha",
                                  "quantidadePessoas": 2,
                                  "dataCheckin": "%s",
                                  "quantidadeDiarias": 2,
                                  "valorPagoCheckin": 300.00,
                                  "valorAntecipado": 100.00,
                                  "valorTotal": 400.00
                                }
                                """.formatted(quarto01.getId(), reservaId, hoje)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/quartos/" + quarto01.getId() + "/checkout")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valorPagoCheckout\": 0.00}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/hospedagens")
                        .param("status", "FINALIZADA")
                        .param("nomeHospede", "Hospede Trilha")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reservadoPorNome").value("Atendente 1"))
                .andExpect(jsonPath("$.content[0].checkinPorNome").value("Atendente 2"))
                .andExpect(jsonPath("$.content[0].checkoutPorNome").value("Gerente Geral"));

        // 2. Cancelamento: Reserva (Atendente 1) -> Cancelada (Atendente 2)
        MvcResult resCancel = mockMvc.perform(post("/api/hospedagens/reserva")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "quartoId": %d,
                                  "nomeHospede": "Hospede Cancelado",
                                  "quantidadePessoas": 1,
                                  "dataCheckin": "%s",
                                  "quantidadeDiarias": 1,
                                  "valorTotal": 200.00
                                }
                                """.formatted(quarto02.getId(), hoje.plusDays(3))))
                .andExpect(status().isCreated())
                .andReturn();
        Long idCancel = objectMapper.readTree(resCancel.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/hospedagens/" + idCancel + "/cancelar")
                        .header("Authorization", "Bearer " + tokenAtendente2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\": \"Desistência do hóspede\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/hospedagens")
                        .param("status", "CANCELADA")
                        .param("nomeHospede", "Hospede Cancelado")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reservadoPorNome").value("Atendente 1"))
                .andExpect(jsonPath("$.content[0].canceladoPorNome").value("Atendente 2"))
                .andExpect(jsonPath("$.content[0].motivoCancelamento").value("Desistência do hóspede"));

        // 3. Estorno: Check-in direto (Atendente 1) -> Estornado (Gerente Geral)
        MvcResult resEstorno = mockMvc.perform(post("/api/hospedagens/checkin")
                        .header("Authorization", "Bearer " + tokenAtendente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "quartoId": %d,
                                  "nomeHospede": "Hospede Estornado",
                                  "quantidadePessoas": 1,
                                  "dataCheckin": "%s",
                                  "quantidadeDiarias": 1,
                                  "valorPagoCheckin": 200.00
                                }
                                """.formatted(quarto02.getId(), hoje)))
                .andExpect(status().isCreated())
                .andReturn();
        Long idEstorno = objectMapper.readTree(resEstorno.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/hospedagens/" + idEstorno + "/estornar")
                        .header("Authorization", "Bearer " + tokenGerente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\": \"Lançamento em quarto errado\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/hospedagens")
                        .param("status", "ESTORNADA")
                        .param("nomeHospede", "Hospede Estornado")
                        .header("Authorization", "Bearer " + tokenGerente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].checkinPorNome").value("Atendente 1"))
                .andExpect(jsonPath("$.content[0].estornadoPorNome").value("Gerente Geral"))
                .andExpect(jsonPath("$.content[0].motivoEstorno").value("Lançamento em quarto errado"));
    }
}
