package br.com.pousada.gestao.service;

import br.com.pousada.gestao.domain.entity.Hospedagem;
import br.com.pousada.gestao.domain.enums.StatusHospedagem;
import br.com.pousada.gestao.repository.HospedagemRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AlertaReservasSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(AlertaReservasSchedulerService.class);
    private static final ZoneId ZONA_SP = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter FMT_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final HospedagemRepository hospedagemRepository;
    private final ObjectMapper objectMapper;
    private final String webhookUrl;
    private final HttpClient httpClient;

    public AlertaReservasSchedulerService(
            HospedagemRepository hospedagemRepository,
            ObjectMapper objectMapper,
            @Value("${app.alerta-reservas.webhook-url:}") String webhookUrl
    ) {
        this.hospedagemRepository = hospedagemRepository;
        this.objectMapper = objectMapper;
        this.webhookUrl = webhookUrl != null ? webhookUrl.trim() : "";
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Scheduled(cron = "${app.alerta-reservas.cron-manha:0 30 7 * * *}", zone = "America/Sao_Paulo")
    @Transactional(readOnly = true)
    public void notificarReservasDeHoje() {
        LocalDate hoje = LocalDate.now(ZONA_SP);
        processarAlerta("HOJE", "Entradas previstas para HOJE", hoje);
    }

    @Scheduled(cron = "${app.alerta-reservas.cron-noite:0 0 18 * * *}", zone = "America/Sao_Paulo")
    @Transactional(readOnly = true)
    public void notificarReservasDeAmanha() {
        LocalDate amanha = LocalDate.now(ZONA_SP).plusDays(1);
        processarAlerta("AMANHA", "Entradas previstas para AMANHÃ", amanha);
    }

    public void processarAlerta(String tipo, String titulo, LocalDate dataAlvo) {
        List<Hospedagem> reservas = hospedagemRepository.buscarReservasPorDataCheckin(
                dataAlvo, StatusHospedagem.RESERVADA
        );

        String mensagemFormatada = formatarMensagem(titulo, dataAlvo, reservas);

        if (webhookUrl.isBlank()) {
            log.info("\n==================== [ALERTA RESERVAS {}] ====================\n{}\n==============================================================",
                    tipo, mensagemFormatada);
            return;
        }

        try {
            List<Map<String, Object>> itens = reservas.stream().map(r -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("hospedagemId", r.getId());
                m.put("quarto", r.getQuarto().getNumero());
                m.put("nomeHospede", r.getNomeHospede());
                m.put("quantidadePessoas", r.getQuantidadePessoas());
                m.put("quantidadeDiarias", r.getQuantidadeDiarias());
                m.put("cafeManhaIncluso", Boolean.TRUE.equals(r.getCafeManhaIncluso()));
                m.put("faturadoEmpresa", Boolean.TRUE.equals(r.getFaturadoEmpresa()));
                m.put("nomeEmpresa", r.getEmpresa() != null ? r.getEmpresa().getNome() : null);
                return m;
            }).toList();

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tipo", tipo);
            payload.put("data", dataAlvo.toString());
            payload.put("quantidade", reservas.size());
            payload.put("mensagem", mensagemFormatada);
            payload.put("reservas", itens);

            String json = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Alerta de reservas ({}) enviado com sucesso ao webhook ({} reserva(s)).", tipo, reservas.size());
            } else {
                log.warn("Webhook de alerta de reservas ({}) respondeu com status {}.", tipo, response.statusCode());
            }
        } catch (Exception e) {
            log.error("Erro ao enviar alerta de reservas ({}) para webhook: {}", tipo, e.getMessage());
        }
    }

    private String formatarMensagem(String titulo, LocalDate dataAlvo, List<Hospedagem> reservas) {
        StringBuilder sb = new StringBuilder();
        sb.append("📅 *").append(titulo).append("* (").append(dataAlvo.format(FMT_DATA)).append(")\n");

        if (reservas.isEmpty()) {
            sb.append("Nenhuma chegada prevista para esta data.");
            return sb.toString();
        }

        for (Hospedagem r : reservas) {
            sb.append("• Quarto *").append(r.getQuarto().getNumero()).append("* — ")
              .append(r.getNomeHospede())
              .append(" (").append(r.getQuantidadePessoas()).append(" pessoa(s), ")
              .append(r.getQuantidadeDiarias()).append("d)");
            if (Boolean.TRUE.equals(r.getCafeManhaIncluso())) {
                sb.append(" [Café incluso]");
            }
            if (Boolean.TRUE.equals(r.getFaturadoEmpresa()) && r.getEmpresa() != null) {
                sb.append(" [Empresa: ").append(r.getEmpresa().getNome()).append("]");
            }
            sb.append("\n");
        }
        return sb.toString().trim();
    }
}
