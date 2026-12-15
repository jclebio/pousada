package br.com.pousada.gestao.service.whatsapp;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class FormatadorComprovanteWhatsApp {

    private static final DateTimeFormatter DATA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Locale PT_BR = Locale.of("pt", "BR");

    private FormatadorComprovanteWhatsApp() {
    }

    public static String formatarCheckin(NotificacaoWhatsAppService.DadosCheckinWhatsApp d) {
        StringBuilder sb = new StringBuilder();
        sb.append("🏨 *COMPROVANTE DE CHECK-IN*\n");
        sb.append("• Quarto: *").append(d.numeroQuarto()).append("*\n");
        sb.append("• Hóspede: ").append(d.nomeHospede()).append(" (").append(d.quantidadePessoas()).append(" pessoa(s))\n");
        sb.append("• Entrada: ").append(d.dataCheckin().format(DATA_FMT))
                .append(" | Diárias: ").append(d.quantidadeDiarias()).append("\n");
        sb.append("• Saída prevista: *").append(d.dataCheckoutPrevista().format(DATA_FMT)).append("*\n");

        if (d.cafeManhaIncluso()) {
            sb.append("☕ *Café da manhã:* Incluso\n");
        }

        if (d.faturadoEmpresa() && d.nomeEmpresa() != null && !d.nomeEmpresa().isBlank()) {
            sb.append("🏢 *Empresa:* ").append(d.nomeEmpresa().trim()).append(" (faturado)\n");
        }

        sb.append("• Valor Total: ").append(moeda(d.valorTotal())).append("\n");

        if (!d.faturadoEmpresa()) {
            sb.append("• Recebido até agora: ").append(moeda(d.totalPago())).append("\n");
            if (d.saldoAReceber() != null && d.saldoAReceber().compareTo(BigDecimal.ZERO) > 0) {
                sb.append("⚠️ *SALDO A RECEBER: ").append(moeda(d.saldoAReceber())).append("*\n");
            }
        }

        if (d.observacoes() != null && !d.observacoes().isBlank()) {
            sb.append("📝 *Obs.:* ").append(d.observacoes().trim()).append("\n");
        }

        sb.append("• Registrado por: ").append(d.atendente());
        return sb.toString();
    }

    public static String formatarCheckout(NotificacaoWhatsAppService.DadosCheckoutWhatsApp d) {
        String obs = (d.observacaoLimpeza() != null && !d.observacaoLimpeza().isBlank())
                ? "\n• Obs. Limpeza: " + d.observacaoLimpeza().trim()
                : "";
        return """
                🧹 *CHECK-OUT REALIZADO / PEDIDO DE LIMPEZA*
                • Quarto: *%s* (Aguardando Limpeza)
                • Hóspede: %s
                • Saída: %s
                • Quitado na saída: %s
                • Responsável: %s%s""".formatted(
                d.numeroQuarto(),
                d.nomeHospede(),
                d.dataCheckoutReal().format(DATA_HORA_FMT),
                moeda(d.valorPagoCheckout()),
                d.atendente(),
                obs
        );
    }

    public static String formatarQuartoDisponivel(String numeroQuarto, String responsavel) {
        return """
                ✅ *QUARTO LIBERADO E DISPONÍVEL*
                • Quarto: *%s* pronto para nova hospedagem
                • Liberado por: %s""".formatted(numeroQuarto, responsavel);
    }

    public static String formatarManutencao(String numeroQuarto, String motivo, String responsavel) {
        return """
                🛠️ *QUARTO EM MANUTENÇÃO*
                • Quarto: *%s*
                • Motivo: %s
                • Registrado por: %s""".formatted(numeroQuarto, motivo, responsavel);
    }

    public static String formatarEstorno(String numeroQuarto, String nomeHospede, String motivo, String gerente) {
        return """
                ↩️ *CHECK-IN ESTORNADO*
                • Quarto: *%s* (retornou para DISPONÍVEL)
                • Hóspede: %s
                • Motivo: %s
                • Gerente: %s""".formatted(numeroQuarto, nomeHospede, motivo, gerente);
    }

    public static String formatarReserva(NotificacaoWhatsAppService.DadosReservaWhatsApp d) {
        StringBuilder sb = new StringBuilder();
        sb.append("📅 *RESERVA REGISTRADA*\n");
        sb.append("• Quarto: *").append(d.numeroQuarto()).append("*\n");
        sb.append("• Hóspede: ").append(d.nomeHospede()).append(" (").append(d.quantidadePessoas()).append(" pessoa(s))\n");
        sb.append("• Entrada: ").append(d.dataCheckin().format(DATA_FMT))
                .append(" | Diárias: ").append(d.quantidadeDiarias()).append("\n");
        sb.append("• Saída prevista: *").append(d.dataCheckoutPrevista().format(DATA_FMT)).append("*\n");

        if (d.cafeManhaIncluso()) {
            sb.append("☕ *Café da manhã:* Incluso\n");
        }

        if (d.faturadoEmpresa() && d.nomeEmpresa() != null && !d.nomeEmpresa().isBlank()) {
            sb.append("🏢 *Empresa:* ").append(d.nomeEmpresa().trim()).append(" (faturado)\n");
        }

        sb.append("• Valor Total: ").append(moeda(d.valorTotal())).append("\n");

        if (!d.faturadoEmpresa()) {
            BigDecimal sinal = d.valorAntecipado() != null ? d.valorAntecipado() : BigDecimal.ZERO;
            sb.append("• Sinal Pago: ").append(moeda(sinal)).append("\n");
            BigDecimal saldo = (d.valorTotal() != null ? d.valorTotal() : BigDecimal.ZERO).subtract(sinal);
            if (saldo.compareTo(BigDecimal.ZERO) > 0) {
                sb.append("⚠️ *SALDO A RECEBER: ").append(moeda(saldo)).append("*\n");
            }
        }

        if (d.observacoes() != null && !d.observacoes().isBlank()) {
            sb.append("📝 *Obs.:* ").append(d.observacoes().trim()).append("\n");
        }

        sb.append("• Registrado por: ").append(d.atendente());
        return sb.toString();
    }

    public static String formatarCancelamentoReserva(String numeroQuarto, String nomeHospede, String atendente) {
        return """
                ❌ *RESERVA CANCELADA*
                • Quarto: *%s*
                • Hóspede: %s
                • Cancelado por: %s""".formatted(numeroQuarto, nomeHospede, atendente);
    }

    public static String formatarRenovacao(String numeroQuarto,
                                           String nomeHospede,
                                           int diariasAdicionais,
                                           int totalDiarias,
                                           java.time.LocalDate novaDataCheckout,
                                           BigDecimal acrescimo,
                                           BigDecimal novoTotal,
                                           BigDecimal saldoRestante,
                                           String atendente) {
        return """
                🔁 *DIÁRIA RENOVADA*
                • Quarto: *%s*
                • Hóspede: %s
                • Diárias adicionais: +%d (Total: %dd)
                • Nova saída prevista: *%s*
                • Acréscimo: %s | Novo Total: %s
                • Saldo a receber: %s
                • Responsável: %s""".formatted(
                numeroQuarto,
                nomeHospede,
                diariasAdicionais,
                totalDiarias,
                novaDataCheckout.format(DATA_FMT),
                moeda(acrescimo),
                moeda(novoTotal),
                moeda(saldoRestante),
                atendente
        );
    }

    private static String moeda(BigDecimal valor) {
        NumberFormat nf = NumberFormat.getCurrencyInstance(PT_BR);
        return nf.format(valor == null ? BigDecimal.ZERO : valor);
    }
}
