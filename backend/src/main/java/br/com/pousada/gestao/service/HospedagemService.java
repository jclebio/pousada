package br.com.pousada.gestao.service;

import br.com.pousada.gestao.domain.entity.EmpresaConveniada;
import br.com.pousada.gestao.domain.entity.HistoricoOperacao;
import br.com.pousada.gestao.domain.entity.Hospedagem;
import br.com.pousada.gestao.domain.entity.Quarto;
import br.com.pousada.gestao.domain.entity.Usuario;
import br.com.pousada.gestao.domain.enums.PerfilUsuario;
import br.com.pousada.gestao.domain.enums.StatusHospedagem;
import br.com.pousada.gestao.domain.enums.StatusPagamentoEmpresa;
import br.com.pousada.gestao.domain.enums.StatusQuarto;
import br.com.pousada.gestao.dto.hospedagem.CheckinRequest;
import br.com.pousada.gestao.dto.hospedagem.CheckoutRequest;
import br.com.pousada.gestao.dto.hospedagem.DisponibilidadeQuartoDTO;
import br.com.pousada.gestao.dto.hospedagem.EditarHospedagemRequest;
import br.com.pousada.gestao.dto.hospedagem.EstornoRequest;
import br.com.pousada.gestao.dto.hospedagem.HospedagemResponse;
import br.com.pousada.gestao.dto.hospedagem.RenovarHospedagemRequest;
import br.com.pousada.gestao.dto.hospedagem.ReservaRequest;
import br.com.pousada.gestao.exception.RecursoNaoEncontradoException;
import br.com.pousada.gestao.exception.RegraNegocioException;
import br.com.pousada.gestao.repository.EmpresaConveniadaRepository;
import br.com.pousada.gestao.repository.HistoricoOperacaoRepository;
import br.com.pousada.gestao.repository.HospedagemRepository;
import br.com.pousada.gestao.repository.QuartoRepository;
import br.com.pousada.gestao.repository.UsuarioRepository;
import br.com.pousada.gestao.security.UsuarioPrincipal;
import br.com.pousada.gestao.service.whatsapp.FormatadorComprovanteWhatsApp;
import br.com.pousada.gestao.service.whatsapp.NotificacaoWhatsAppService;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
@Service
public class HospedagemService {

    private final HospedagemRepository hospedagemRepository;
    private final QuartoRepository quartoRepository;
    private final UsuarioRepository usuarioRepository;
    private final HistoricoOperacaoRepository historicoRepository;
    private final EmpresaConveniadaRepository empresaRepository;
    private final NotificacaoWhatsAppService notificacaoWhatsAppService;

    public HospedagemService(HospedagemRepository hospedagemRepository,
                             QuartoRepository quartoRepository,
                             UsuarioRepository usuarioRepository,
                             HistoricoOperacaoRepository historicoRepository,
                             EmpresaConveniadaRepository empresaRepository,
                             NotificacaoWhatsAppService notificacaoWhatsAppService) {
        this.hospedagemRepository = hospedagemRepository;
        this.quartoRepository = quartoRepository;
        this.usuarioRepository = usuarioRepository;
        this.historicoRepository = historicoRepository;
        this.empresaRepository = empresaRepository;
        this.notificacaoWhatsAppService = notificacaoWhatsAppService;
    }

    @Transactional
    public HospedagemResponse realizarCheckin(CheckinRequest request, UsuarioPrincipal usuarioLogado) {
        Quarto quarto = quartoRepository.findById(request.quartoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Quarto não encontrado."));

        if (!Boolean.TRUE.equals(quarto.getAtivo())) {
            throw new RegraNegocioException("Este quarto está inativo e não aceita check-in.");
        }

        LocalDate dataCheckin = request.dataCheckin() != null ? request.dataCheckin() : LocalDate.now();
        int diarias = request.quantidadeDiarias();
        LocalDate dataCheckoutPrevista = dataCheckin.plusDays(diarias);

        Hospedagem hospedagem;
        if (request.reservaId() != null) {
            hospedagem = hospedagemRepository.findById(request.reservaId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Reserva não encontrada."));
            if (hospedagem.getStatusHospedagem() != StatusHospedagem.RESERVADA) {
                throw new RegraNegocioException("Apenas reservas com status RESERVADA podem ser convertidas em check-in.");
            }
            if (!hospedagem.getQuarto().getId().equals(quarto.getId())) {
                throw new RegraNegocioException("A reserva informada não pertence ao quarto selecionado.");
            }
        } else if (quarto.getStatus() == StatusQuarto.RESERVADO) {
            // Se o quarto estava RESERVADO para hoje, converte a reserva de hoje correspondente
            hospedagem = hospedagemRepository.buscarReservadaPorQuarto(quarto.getId()).orElseGet(Hospedagem::new);
        } else {
            hospedagem = new Hospedagem();
        }

        // 2. Validação de conflito de datas: verifica sobreposição com estadias ativas ou reservas
        validarConflitoDatas(quarto, dataCheckin, dataCheckoutPrevista, hospedagem.getId());

        StatusQuarto statusAnterior = quarto.getStatus();
        if (statusAnterior == StatusQuarto.OCUPADO) {
            throw new RegraNegocioException("Quarto " + quarto.getNumero() + " já está OCUPADO.");
        }
        if (statusAnterior == StatusQuarto.EM_MANUTENCAO) {
            throw new RegraNegocioException("Quarto " + quarto.getNumero() + " está em MANUTENÇÃO e não aceita check-in.");
        }

        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        boolean cafeIncluso = request.cafeManhaIncluso() != null
                ? request.cafeManhaIncluso()
                : Boolean.TRUE.equals(hospedagem.getCafeManhaIncluso());

        boolean faturadoEmpresa = request.faturadoEmpresa() != null
                ? request.faturadoEmpresa()
                : Boolean.TRUE.equals(hospedagem.getFaturadoEmpresa());
        Long empresaId = request.empresaId() != null
                ? request.empresaId()
                : (hospedagem.getEmpresa() != null ? hospedagem.getEmpresa().getId() : null);

        BigDecimal valorAntecipado;
        BigDecimal valorPagoCheckin;
        BigDecimal valorTotal;

        if (faturadoEmpresa) {
            // Faturado para empresa: não entra no caixa imediato da recepção
            valorAntecipado = BigDecimal.ZERO;
            valorPagoCheckin = BigDecimal.ZERO;
            valorTotal = request.valorTotal() != null ? request.valorTotal() : BigDecimal.ZERO;
        } else {
            valorAntecipado = request.valorAntecipado() != null
                    ? request.valorAntecipado()
                    : (hospedagem.getId() != null && hospedagem.getValorAntecipado() != null
                    ? hospedagem.getValorAntecipado()
                    : BigDecimal.ZERO);
            valorPagoCheckin = request.valorPagoCheckin();
            BigDecimal somaPagoEntrada = valorAntecipado.add(valorPagoCheckin);

            // Regra: valorTotal = valorPagoCheckin quando não informado separadamente (somado a eventual sinal antecipado)
            valorTotal = request.valorTotal() != null ? request.valorTotal() : somaPagoEntrada;

            if (somaPagoEntrada.compareTo(valorTotal) > 0) {
                throw new RegraNegocioException("A soma do sinal antecipado e do valor pago no check-in não pode superar o valor total.");
            }
        }

        // Se veio de reserva, garante preservação de quem fez a reserva
        if (hospedagem.getId() != null && hospedagem.getReservadoPorUsuario() == null && hospedagem.getUsuarioRegistro() != null) {
            hospedagem.setReservadoPorUsuario(hospedagem.getUsuarioRegistro());
        }

        hospedagem.setQuarto(quarto);
        hospedagem.setUsuarioRegistro(usuario);
        hospedagem.setCheckinPorUsuario(usuario);
        hospedagem.setNomeHospede(request.nomeHospede().trim());
        hospedagem.setQuantidadePessoas(request.quantidadePessoas());
        hospedagem.setDataCheckin(dataCheckin);
        hospedagem.setQuantidadeDiarias(diarias);
        hospedagem.setDataCheckoutPrevista(dataCheckoutPrevista);
        hospedagem.setStatusHospedagem(StatusHospedagem.ATIVA);
        hospedagem.setValorAntecipado(valorAntecipado);
        hospedagem.setValorPagoCheckin(valorPagoCheckin);
        hospedagem.setValorPagoCheckout(BigDecimal.ZERO);
        hospedagem.setValorTotal(valorTotal);
        hospedagem.setCafeManhaIncluso(cafeIncluso);
        aplicarEmpresaConveniada(hospedagem, faturadoEmpresa, empresaId);

        Hospedagem salva = hospedagemRepository.save(hospedagem);

        quarto.setStatus(StatusQuarto.OCUPADO);
        if (request.observacaoQuarto() != null && !request.observacaoQuarto().isBlank()) {
            quarto.setObservacaoAtual(request.observacaoQuarto().trim());
        }
        quartoRepository.save(quarto);

        registrarHistorico(quarto, salva, usuario, "CHECKIN", statusAnterior, StatusQuarto.OCUPADO,
                "Check-in de " + salva.getNomeHospede() + " (" + diarias + " diária(s)).");

        var dadosWhatsApp = new NotificacaoWhatsAppService.DadosCheckinWhatsApp(
                quarto.getNumero(),
                salva.getNomeHospede(),
                salva.getQuantidadePessoas(),
                salva.getDataCheckin(),
                salva.getQuantidadeDiarias(),
                salva.getDataCheckoutPrevista(),
                salva.getValorTotal(),
                salva.getTotalRecebido(),
                salva.getSaldoAReceber(),
                usuario.getNome(),
                Boolean.TRUE.equals(salva.getCafeManhaIncluso()),
                Boolean.TRUE.equals(salva.getFaturadoEmpresa()),
                salva.getEmpresa() != null ? salva.getEmpresa().getNome() : null,
                request.observacaoQuarto()
        );
        String msgWhatsApp = notificacaoWhatsAppService.notificarCheckin(dadosWhatsApp);

        return toResponse(salva, msgWhatsApp);
    }

    @Transactional
    public HospedagemResponse registrarReserva(ReservaRequest request, UsuarioPrincipal usuarioLogado) {
        Quarto quarto = quartoRepository.findById(request.quartoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Quarto não encontrado."));

        if (!Boolean.TRUE.equals(quarto.getAtivo())) {
            throw new RegraNegocioException("Este quarto está inativo e não aceita reservas.");
        }

        LocalDate dataCheckin = request.dataCheckin();
        int diarias = request.quantidadeDiarias();
        LocalDate dataCheckoutPrevista = dataCheckin.plusDays(diarias);

        // 2. Validação de conflito de datas: verifica sobreposição de datas no mesmo quarto
        validarConflitoDatas(quarto, dataCheckin, dataCheckoutPrevista, null);

        LocalDate hoje = LocalDate.now();
        // Item 2 + Melhoria Reservas: para reservas de HOJE, permite DISPONIVEL, RESERVADO, AGUARDANDO_LIMPEZA e EM_LIMPEZA.
        // Bloqueia apenas se o quarto estiver OCUPADO (conflito também coberto acima) ou EM_MANUTENCAO.
        if (!dataCheckin.isAfter(hoje)
                && quarto.getStatus() != StatusQuarto.DISPONIVEL
                && quarto.getStatus() != StatusQuarto.RESERVADO
                && quarto.getStatus() != StatusQuarto.AGUARDANDO_LIMPEZA
                && quarto.getStatus() != StatusQuarto.EM_LIMPEZA) {
            throw new RegraNegocioException("Quarto " + quarto.getNumero()
                    + " não está disponível para reserva na data de hoje (status atual: " + quarto.getStatus() + ").");
        }

        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        boolean faturadoEmpresa = Boolean.TRUE.equals(request.faturadoEmpresa());
        BigDecimal valorAntecipado = faturadoEmpresa
                ? BigDecimal.ZERO
                : (request.valorAntecipado() != null ? request.valorAntecipado() : BigDecimal.ZERO);
        if (valorAntecipado.compareTo(request.valorTotal()) > 0) {
            throw new RegraNegocioException("O sinal antecipado não pode superar o valor total da reserva.");
        }

        Hospedagem reserva = new Hospedagem();
        reserva.setQuarto(quarto);
        reserva.setUsuarioRegistro(usuario);
        reserva.setReservadoPorUsuario(usuario);
        reserva.setNomeHospede(request.nomeHospede().trim());
        reserva.setQuantidadePessoas(request.quantidadePessoas());
        reserva.setDataCheckin(dataCheckin);
        reserva.setQuantidadeDiarias(diarias);
        reserva.setDataCheckoutPrevista(dataCheckoutPrevista);
        reserva.setStatusHospedagem(StatusHospedagem.RESERVADA);
        reserva.setValorTotal(request.valorTotal());
        reserva.setValorAntecipado(valorAntecipado);
        reserva.setValorPagoCheckin(BigDecimal.ZERO);
        reserva.setValorPagoCheckout(BigDecimal.ZERO);
        reserva.setCafeManhaIncluso(Boolean.TRUE.equals(request.cafeManhaIncluso()));
        aplicarEmpresaConveniada(reserva, faturadoEmpresa, request.empresaId());

        Hospedagem salva = hospedagemRepository.save(reserva);

        StatusQuarto statusAnterior = quarto.getStatus();

        // 1. Estado físico do quarto hoje:
        // Agendar uma reserva futura (dataCheckin > hoje) NÃO deixa o quarto como RESERVADO hoje!
        // O quarto só assume RESERVADO hoje se a data de chegada for hoje (ou anterior).
        if (!dataCheckin.isAfter(hoje) && quarto.getStatus() == StatusQuarto.DISPONIVEL) {
            quarto.setStatus(StatusQuarto.RESERVADO);
            if (request.observacaoQuarto() != null && !request.observacaoQuarto().isBlank()) {
                quarto.setObservacaoAtual(request.observacaoQuarto().trim());
            } else {
                quarto.setObservacaoAtual("Reservado para " + salva.getNomeHospede());
            }
            quartoRepository.save(quarto);
        }

        registrarHistorico(quarto, salva, usuario, "RESERVA", statusAnterior, quarto.getStatus(),
                "Reserva registrada para " + salva.getNomeHospede() + " (" + dataCheckin + " a " + dataCheckoutPrevista + ").");

        var dadosReserva = new NotificacaoWhatsAppService.DadosReservaWhatsApp(
                quarto.getNumero(),
                salva.getNomeHospede(),
                salva.getQuantidadePessoas(),
                dataCheckin,
                diarias,
                dataCheckoutPrevista,
                salva.getValorTotal(),
                valorAntecipado,
                usuario.getNome(),
                Boolean.TRUE.equals(salva.getCafeManhaIncluso()),
                Boolean.TRUE.equals(salva.getFaturadoEmpresa()),
                salva.getEmpresa() != null ? salva.getEmpresa().getNome() : null,
                request.observacaoQuarto()
        );
        String msgReserva = notificacaoWhatsAppService.notificarReserva(dadosReserva);

        return toResponse(salva, msgReserva);
    }

    @Transactional(readOnly = true)
    public List<HospedagemResponse> listarReservasAtivas() {
        return hospedagemRepository.buscarTodasPorStatuses(Set.of(StatusHospedagem.RESERVADA))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DisponibilidadeQuartoDTO> consultarDisponibilidade(LocalDate dataEntrada, int diarias) {
        if (dataEntrada == null) {
            throw new RegraNegocioException("Informe a data de entrada para consultar disponibilidade.");
        }
        if (diarias < 1) {
            throw new RegraNegocioException("A quantidade de diárias deve ser no mínimo 1.");
        }

        LocalDate dataSaidaPrevista = dataEntrada.plusDays(diarias);
        LocalDate hoje = LocalDate.now();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM");

        List<Quarto> quartosAtivos = quartoRepository.findByAtivoTrueOrderByNumeroAsc();
        List<Hospedagem> ocupacoes = hospedagemRepository.buscarTodasPorStatuses(
                Set.of(StatusHospedagem.ATIVA, StatusHospedagem.RESERVADA)
        );

        return quartosAtivos.stream().map(q -> {
            String motivo = null;

            // 1. Verifica conflito de datas com hospedagens ativas ou reservas existentes
            for (Hospedagem h : ocupacoes) {
                if (!h.getQuarto().getId().equals(q.getId())) {
                    continue;
                }
                if (dataEntrada.isBefore(h.getDataCheckoutPrevista()) && dataSaidaPrevista.isAfter(h.getDataCheckin())) {
                    String prefixo = h.getStatusHospedagem() == StatusHospedagem.RESERVADA
                            ? "Reservado para "
                            : "Ocupado por ";
                    motivo = prefixo + h.getNomeHospede() + " ("
                            + h.getDataCheckin().format(fmt) + " a "
                            + h.getDataCheckoutPrevista().format(fmt) + ")";
                    break;
                }
            }

            // 2. Mesma regra de status físico para chegadas de hoje (permite DISPONIVEL, RESERVADO, AGUARDANDO_LIMPEZA, EM_LIMPEZA)
            if (motivo == null && !dataEntrada.isAfter(hoje)) {
                if (q.getStatus() == StatusQuarto.EM_MANUTENCAO) {
                    motivo = "Quarto em manutenção hoje";
                } else if (q.getStatus() == StatusQuarto.OCUPADO) {
                    motivo = "Quarto ocupado hoje";
                }
            }

            return new DisponibilidadeQuartoDTO(
                    q.getId(),
                    q.getNumero(),
                    q.getDescricao(),
                    q.getCapacidadeMaxima(),
                    q.getDiariaPadrao(),
                    q.getStatus(),
                    motivo == null,
                    motivo
            );
        }).toList();
    }

    @Transactional(readOnly = true)
    public Page<HospedagemResponse> listarHistorico(
            Set<StatusHospedagem> statuses,
            Long quartoId,
            String nomeHospede,
            LocalDate dataInicio,
            LocalDate dataFim,
            int page,
            int size) {
        int pageSize = Math.min(Math.max(size, 1), 100);
        int pageIndex = Math.max(page, 0);
        Pageable pageable = PageRequest.of(pageIndex, pageSize, Sort.by(Sort.Order.desc("dataCheckin"), Sort.Order.desc("id")));

        Specification<Hospedagem> spec = criarSpecificationHistorico(statuses, quartoId, nomeHospede, dataInicio, dataFim);
        return hospedagemRepository.findAll(spec, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public byte[] exportarCsv(
            Set<StatusHospedagem> statuses,
            Long quartoId,
            String nomeHospede,
            LocalDate dataInicio,
            LocalDate dataFim) {
        Specification<Hospedagem> spec = criarSpecificationHistorico(statuses, quartoId, nomeHospede, dataInicio, dataFim);
        List<Hospedagem> lista = hospedagemRepository.findAll(spec, Sort.by(Sort.Order.desc("dataCheckin"), Sort.Order.desc("id")));

        DateTimeFormatter fmtData = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        DateTimeFormatter fmtHora = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

        StringBuilder sb = new StringBuilder();
        // BOM UTF-8 para garantir acentuação correta no Excel
        sb.append("\uFEFF");
        sb.append("Quarto;Hóspede;Status;Pessoas;Check-in;Saída Prevista;Check-out Real;Diárias;Valor Total;Valor Antecipado;Valor Check-in;Valor Check-out;Total Recebido;Saldo a Receber;Registrado Por\n");

        for (Hospedagem h : lista) {
            String hospedeFormatado = h.getNomeHospede() != null ? "\"" + h.getNomeHospede().replace("\"", "\"\"") + "\"" : "";
            String checkoutReal = h.getDataCheckoutReal() != null ? h.getDataCheckoutReal().format(fmtHora) : "-";
            String registradoPor = h.getUsuarioRegistro() != null ? "\"" + h.getUsuarioRegistro().getNome().replace("\"", "\"\"") + "\"" : "-";

            sb.append(h.getQuarto().getNumero()).append(";")
                    .append(hospedeFormatado).append(";")
                    .append(h.getStatusHospedagem()).append(";")
                    .append(h.getQuantidadePessoas()).append(";")
                    .append(h.getDataCheckin().format(fmtData)).append(";")
                    .append(h.getDataCheckoutPrevista().format(fmtData)).append(";")
                    .append(checkoutReal).append(";")
                    .append(h.getQuantidadeDiarias()).append(";")
                    .append(formatarDecimalCsv(h.getValorTotal())).append(";")
                    .append(formatarDecimalCsv(h.getValorAntecipado())).append(";")
                    .append(formatarDecimalCsv(h.getValorPagoCheckin())).append(";")
                    .append(formatarDecimalCsv(h.getValorPagoCheckout())).append(";")
                    .append(formatarDecimalCsv(h.getTotalRecebido())).append(";")
                    .append(formatarDecimalCsv(h.getSaldoAReceber())).append(";")
                    .append(registradoPor).append("\n");
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String formatarDecimalCsv(BigDecimal valor) {
        if (valor == null) return "0,00";
        return String.format(Locale.of("pt", "BR"), "%.2f", valor);
    }

    private Specification<Hospedagem> criarSpecificationHistorico(
            Set<StatusHospedagem> statuses,
            Long quartoId,
            String nomeHospede,
            LocalDate dataInicio,
            LocalDate dataFim) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (Long.class != query.getResultType() && long.class != query.getResultType()) {
                root.fetch("quarto", JoinType.LEFT);
                root.fetch("usuarioRegistro", JoinType.LEFT);
                root.fetch("empresa", JoinType.LEFT);
                root.fetch("reservadoPorUsuario", JoinType.LEFT);
                root.fetch("checkinPorUsuario", JoinType.LEFT);
                root.fetch("checkoutPorUsuario", JoinType.LEFT);
                root.fetch("canceladoPorUsuario", JoinType.LEFT);
                root.fetch("usuarioEstorno", JoinType.LEFT);
            }

            if (statuses != null && !statuses.isEmpty()) {
                predicates.add(root.get("statusHospedagem").in(statuses));
            }

            if (quartoId != null) {
                predicates.add(cb.equal(root.get("quarto").get("id"), quartoId));
            }

            if (nomeHospede != null && !nomeHospede.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("nomeHospede")), "%" + nomeHospede.trim().toLowerCase() + "%"));
            }

            if (dataInicio != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("dataCheckin"), dataInicio));
            }

            if (dataFim != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("dataCheckin"), dataFim));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    @Transactional
    public HospedagemResponse cancelarReserva(Long hospedagemId, String motivo, UsuarioPrincipal usuarioLogado) {
        Hospedagem hospedagem = hospedagemRepository.findById(hospedagemId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Reserva não encontrada com ID " + hospedagemId + "."));

        if (hospedagem.getStatusHospedagem() != StatusHospedagem.RESERVADA) {
            throw new RegraNegocioException("Apenas reservas com status RESERVADA podem ser canceladas.");
        }

        Quarto quarto = hospedagem.getQuarto();
        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        hospedagem.setStatusHospedagem(StatusHospedagem.CANCELADA);
        hospedagem.setMotivoCancelamento(motivo);
        hospedagem.setCanceladoPorUsuario(usuario);
        hospedagem.setCanceladoEm(LocalDateTime.now());
        Hospedagem salva = hospedagemRepository.save(hospedagem);

        // Se o quarto estava com status RESERVADO hoje, verifica se ainda existe outra reserva para hoje
        if (quarto.getStatus() == StatusQuarto.RESERVADO) {
            LocalDate hoje = LocalDate.now();
            List<Hospedagem> outras = hospedagemRepository.buscarPorQuartoEStatuses(
                    quarto.getId(), Set.of(StatusHospedagem.RESERVADA)
            );
            boolean temOutraHoje = outras.stream().anyMatch(r ->
                    !r.getId().equals(salva.getId()) &&
                    !r.getDataCheckin().isAfter(hoje) &&
                    r.getDataCheckoutPrevista().isAfter(hoje)
            );
            if (!temOutraHoje) {
                quarto.setStatus(StatusQuarto.DISPONIVEL);
                quarto.setObservacaoAtual(null);
                quartoRepository.save(quarto);
            }
        }

        registrarHistorico(quarto, salva, usuario, "CANCELAMENTO_RESERVA", quarto.getStatus(), quarto.getStatus(),
                "Reserva de " + salva.getNomeHospede() + " cancelada. Motivo: " + motivo);

        String msgCancelamento = notificacaoWhatsAppService.notificarCancelamentoReserva(
                quarto.getNumero(),
                salva.getNomeHospede(),
                usuario.getNome()
        );

        return toResponse(salva, msgCancelamento);
    }

    @Transactional
    public HospedagemResponse realizarCheckout(Long quartoId, CheckoutRequest request, UsuarioPrincipal usuarioLogado) {
        Quarto quarto = quartoRepository.findById(quartoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Quarto não encontrado."));

        if (quarto.getStatus() != StatusQuarto.OCUPADO) {
            throw new RegraNegocioException("Somente quartos com status OCUPADO permitem check-out.");
        }

        Hospedagem hospedagem = hospedagemRepository.buscarAtivaPorQuarto(quartoId)
                .orElseThrow(() -> new RegraNegocioException("Nenhuma hospedagem ativa encontrada para o quarto " + quarto.getNumero() + "."));

        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        BigDecimal pagoCheckout = (request != null && request.valorPagoCheckout() != null)
                ? request.valorPagoCheckout()
                : BigDecimal.ZERO;

        if (Boolean.TRUE.equals(hospedagem.getFaturadoEmpresa())) {
            if (pagoCheckout.compareTo(BigDecimal.ZERO) > 0) {
                throw new RegraNegocioException("Hospedagem faturada para empresa não deve ser cobrada no check-out da recepção.");
            }
            pagoCheckout = BigDecimal.ZERO;
        } else {
            BigDecimal saldoRestante = hospedagem.getSaldoAReceber();
            if (pagoCheckout.compareTo(saldoRestante) > 0) {
                throw new RegraNegocioException("O valor pago no check-out não pode exceder o saldo a receber.");
            }
            if (pagoCheckout.compareTo(saldoRestante) < 0) {
                BigDecimal faltaReceber = saldoRestante.subtract(pagoCheckout);
                String faltaFormatada = java.text.NumberFormat
                        .getCurrencyInstance(Locale.of("pt", "BR"))
                        .format(faltaReceber);
                throw new RegraNegocioException(
                        "Não é possível concluir o check-out com saldo pendente. Falta receber " + faltaFormatada + "."
                );
            }
        }

        LocalDateTime agora = LocalDateTime.now();
        hospedagem.setDataCheckoutReal(agora);
        hospedagem.setValorPagoCheckout(pagoCheckout);
        hospedagem.setCheckoutPorUsuario(usuario);
        hospedagem.setStatusHospedagem(StatusHospedagem.FINALIZADA);
        Hospedagem salva = hospedagemRepository.save(hospedagem);

        String obsLimpeza = (request != null && request.observacaoLimpeza() != null && !request.observacaoLimpeza().isBlank())
                ? request.observacaoLimpeza().trim()
                : null;
        String formaPagamento = (request != null && request.formaPagamento() != null && !request.formaPagamento().isBlank())
                ? request.formaPagamento().trim()
                : null;
        quarto.setStatus(StatusQuarto.AGUARDANDO_LIMPEZA);
        quarto.setObservacaoAtual(obsLimpeza);
        quartoRepository.save(quarto);

        String detalheCheckout = "Check-out de " + salva.getNomeHospede() + ".";
        if (pagoCheckout.compareTo(BigDecimal.ZERO) > 0 && formaPagamento != null) {
            detalheCheckout = String.format("Check-out de %s (Recebido R$ %.2f via %s).",
                    salva.getNomeHospede(), pagoCheckout, formaPagamento);
        }
        registrarHistorico(quarto, salva, usuario, "CHECKOUT", StatusQuarto.OCUPADO, StatusQuarto.AGUARDANDO_LIMPEZA,
                detalheCheckout);

        var dadosCheckout = new NotificacaoWhatsAppService.DadosCheckoutWhatsApp(
                quarto.getNumero(),
                salva.getNomeHospede(),
                agora,
                pagoCheckout,
                obsLimpeza,
                usuario.getNome()
        );
        String msgCheckout = notificacaoWhatsAppService.notificarCheckoutPedidoLimpeza(dadosCheckout);

        return toResponse(salva, msgCheckout);
    }

    @Transactional
    public HospedagemResponse estornarCheckin(Long hospedagemId, EstornoRequest request, UsuarioPrincipal usuarioLogado) {
        Hospedagem hospedagem = hospedagemRepository.findById(hospedagemId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Hospedagem não encontrada."));

        if (hospedagem.getStatusHospedagem() != StatusHospedagem.ATIVA) {
            throw new RegraNegocioException("Apenas hospedagens ATIVAS podem ser estornadas.");
        }

        Quarto quarto = hospedagem.getQuarto();
        Usuario gerente = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário gerente não encontrado."));

        String motivo = request.motivo().trim();
        StatusQuarto statusAnterior = quarto.getStatus();

        hospedagem.setStatusHospedagem(StatusHospedagem.ESTORNADA);
        hospedagem.setUsuarioEstorno(gerente);
        hospedagem.setMotivoEstorno(motivo);
        hospedagem.setEstornadoEm(LocalDateTime.now());
        Hospedagem salva = hospedagemRepository.save(hospedagem);

        quarto.setStatus(StatusQuarto.DISPONIVEL);
        quarto.setObservacaoAtual(null);
        quartoRepository.save(quarto);

        registrarHistorico(quarto, salva, gerente, "ESTORNO", statusAnterior, StatusQuarto.DISPONIVEL,
                "Check-in estornado. Motivo: " + motivo);

        String numeroQuarto = quarto.getNumero();
        String nomeHospede = salva.getNomeHospede();
        String nomeGerente = gerente.getNome();
        String msgEstorno = notificacaoWhatsAppService.notificarEstornoCheckin(numeroQuarto, nomeHospede, motivo, nomeGerente);

        return toResponse(salva, msgEstorno);
    }

    @Transactional
    public HospedagemResponse renovarDiarias(Long hospedagemId, RenovarHospedagemRequest request, UsuarioPrincipal usuarioLogado) {
        Hospedagem hospedagem = hospedagemRepository.findById(hospedagemId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Hospedagem não encontrada."));

        if (hospedagem.getStatusHospedagem() != StatusHospedagem.ATIVA) {
            throw new RegraNegocioException("Apenas hospedagens com status ATIVA podem ser renovadas.");
        }

        Quarto quarto = hospedagem.getQuarto();
        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        int adicionais = request.diariasAdicionais();
        LocalDate novaDataCheckoutPrevista = hospedagem.getDataCheckoutPrevista().plusDays(adicionais);

        // Valida se a prorrogação invade alguma reserva futura agendada para o quarto
        validarConflitoDatas(quarto, hospedagem.getDataCheckin(), novaDataCheckoutPrevista, hospedagem.getId());

        int novoTotalDiarias = hospedagem.getQuantidadeDiarias() + adicionais;
        BigDecimal valorAdicional = request.valorAdicional() != null ? request.valorAdicional() : BigDecimal.ZERO;
        BigDecimal novoValorTotal = hospedagem.getValorTotal().add(valorAdicional);

        BigDecimal valorPagoAgora = (request.valorPagoAgora() != null && request.valorPagoAgora().compareTo(BigDecimal.ZERO) > 0)
                ? request.valorPagoAgora()
                : BigDecimal.ZERO;

        hospedagem.setQuantidadeDiarias(novoTotalDiarias);
        hospedagem.setDataCheckoutPrevista(novaDataCheckoutPrevista);
        hospedagem.setValorTotal(novoValorTotal);
        if (valorPagoAgora.compareTo(BigDecimal.ZERO) > 0) {
            hospedagem.setValorPagoCheckin(hospedagem.getValorPagoCheckin().add(valorPagoAgora));
        }

        Hospedagem salva = hospedagemRepository.save(hospedagem);

        String obsDetalhe = (request.observacao() != null && !request.observacao().isBlank())
                ? " Obs: " + request.observacao().trim()
                : "";

        registrarHistorico(quarto, salva, usuario, "RENOVACAO_DIARIA", quarto.getStatus(), quarto.getStatus(),
                String.format("Renovação de +%d diária(s). Nova saída: %s. Acréscimo: R$ %.2f (Pago agora: R$ %.2f).%s",
                        adicionais, novaDataCheckoutPrevista, valorAdicional, valorPagoAgora, obsDetalhe));

        var dadosRenovacao = new NotificacaoWhatsAppService.DadosRenovacaoWhatsApp(
                quarto.getNumero(),
                salva.getNomeHospede(),
                adicionais,
                novoTotalDiarias,
                novaDataCheckoutPrevista,
                valorAdicional,
                novoValorTotal,
                salva.getSaldoAReceber(),
                usuario.getNome()
        );
        String msgWhatsApp = notificacaoWhatsAppService.notificarRenovacao(dadosRenovacao);

        return toResponse(salva, msgWhatsApp);
    }

    @Transactional
    public HospedagemResponse editarHospedagem(Long hospedagemId, EditarHospedagemRequest request, UsuarioPrincipal usuarioLogado) {
        Hospedagem hospedagem = hospedagemRepository.findById(hospedagemId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Hospedagem não encontrada."));

        if (hospedagem.getStatusHospedagem() == StatusHospedagem.ESTORNADA || hospedagem.getStatusHospedagem() == StatusHospedagem.CANCELADA) {
            throw new RegraNegocioException("Hospedagens canceladas ou estornadas não permitem alteração.");
        }

        if (hospedagem.getStatusHospedagem() == StatusHospedagem.FINALIZADA && usuarioLogado.getPerfil() != PerfilUsuario.GERENTE) {
            throw new RegraNegocioException("Apenas usuários com perfil GERENTE podem editar hospedagens já finalizadas.");
        }

        Quarto quarto = hospedagem.getQuarto();
        if (request.quantidadePessoas() > quarto.getCapacidadeMaxima()) {
            throw new RegraNegocioException(String.format("Quantidade de pessoas (%d) excede a capacidade máxima do quarto %s (%d).",
                    request.quantidadePessoas(), quarto.getNumero(), quarto.getCapacidadeMaxima()));
        }

        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        String nomeAnterior = hospedagem.getNomeHospede();
        BigDecimal totalAnterior = hospedagem.getValorTotal();
        BigDecimal pagoCheckinAnterior = hospedagem.getValorPagoCheckin();

        hospedagem.setNomeHospede(request.nomeHospede().trim());
        hospedagem.setQuantidadePessoas(request.quantidadePessoas());
        hospedagem.setValorTotal(request.valorTotal());
        if (request.cafeManhaIncluso() != null) {
            hospedagem.setCafeManhaIncluso(request.cafeManhaIncluso());
        }
        if (request.faturadoEmpresa() != null) {
            aplicarEmpresaConveniada(hospedagem, request.faturadoEmpresa(), request.empresaId());
            if (Boolean.TRUE.equals(request.faturadoEmpresa())) {
                hospedagem.setValorAntecipado(BigDecimal.ZERO);
                hospedagem.setValorPagoCheckin(BigDecimal.ZERO);
            } else if (request.valorPagoCheckin() != null) {
                hospedagem.setValorPagoCheckin(request.valorPagoCheckin());
            }
        } else if (request.valorPagoCheckin() != null && !Boolean.TRUE.equals(hospedagem.getFaturadoEmpresa())) {
            hospedagem.setValorPagoCheckin(request.valorPagoCheckin());
        }

        Hospedagem salva = hospedagemRepository.save(hospedagem);

        String motivo = request.motivo().trim();
        String detalhesAuditoria = String.format("Edição cadastral/financeira por %s (%s). Motivo: %s. Mudanças: [Hóspede: '%s' -> '%s', Total: R$ %.2f -> R$ %.2f, Pago Checkin: R$ %.2f -> R$ %.2f]",
                usuario.getNome(), usuario.getPerfil(), motivo,
                nomeAnterior, salva.getNomeHospede(),
                totalAnterior, salva.getValorTotal(),
                pagoCheckinAnterior, salva.getValorPagoCheckin());

        registrarHistorico(quarto, salva, usuario, "EDICAO_HOSPEDAGEM", quarto.getStatus(), quarto.getStatus(), detalhesAuditoria);

        return toResponse(salva);
    }

    private void validarConflitoDatas(Quarto quarto, LocalDate novaDataCheckin, LocalDate novaDataCheckoutPrevista, Long ignorarHospedagemId) {
        List<Hospedagem> existentes = hospedagemRepository.buscarPorQuartoEStatuses(
                quarto.getId(), Set.of(StatusHospedagem.ATIVA, StatusHospedagem.RESERVADA)
        );

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        for (Hospedagem h : existentes) {
            if (ignorarHospedagemId != null && h.getId().equals(ignorarHospedagemId)) {
                continue;
            }

            LocalDate existenteCheckin = h.getDataCheckin();
            LocalDate existenteCheckout = h.getDataCheckoutPrevista();

            // Sobreposição de intervalos: novaDataCheckin < existente.dataCheckoutPrevista && novaDataCheckoutPrevista > existente.dataCheckin
            if (novaDataCheckin.isBefore(existenteCheckout) && novaDataCheckoutPrevista.isAfter(existenteCheckin)) {
                String tipo = h.getStatusHospedagem() == StatusHospedagem.RESERVADA ? "uma reserva agendada" : "uma hospedagem ativa";
                throw new RegraNegocioException(String.format(
                        "Conflito de datas no Quarto %s: já existe %s para %s no período de %s a %s.",
                        quarto.getNumero(),
                        tipo,
                        h.getNomeHospede(),
                        existenteCheckin.format(fmt),
                        existenteCheckout.format(fmt)
                ));
            }
        }
    }

    private HospedagemResponse toResponse(Hospedagem h) {
        return toResponse(h, null);
    }

    private HospedagemResponse toResponse(Hospedagem h, String mensagemWhatsapp) {
        String usuarioRegistroNome = h.getUsuarioRegistro() != null ? h.getUsuarioRegistro().getNome() : null;
        boolean ehReservaOuCancelada = h.getStatusHospedagem() == StatusHospedagem.RESERVADA
                || h.getStatusHospedagem() == StatusHospedagem.CANCELADA;

        String reservadoPorNome = h.getReservadoPorUsuario() != null
                ? h.getReservadoPorUsuario().getNome()
                : (ehReservaOuCancelada ? usuarioRegistroNome : null);

        String checkinPorNome = h.getCheckinPorUsuario() != null
                ? h.getCheckinPorUsuario().getNome()
                : (!ehReservaOuCancelada ? usuarioRegistroNome : null);

        String checkoutPorNome = h.getCheckoutPorUsuario() != null
                ? h.getCheckoutPorUsuario().getNome()
                : null;

        String canceladoPorNome = h.getCanceladoPorUsuario() != null
                ? h.getCanceladoPorUsuario().getNome()
                : null;

        String estornadoPorNome = h.getUsuarioEstorno() != null
                ? h.getUsuarioEstorno().getNome()
                : null;

        return new HospedagemResponse(
                h.getId(),
                h.getQuarto().getId(),
                h.getQuarto().getNumero(),
                h.getNomeHospede(),
                h.getQuantidadePessoas(),
                h.getDataCheckin(),
                h.getQuantidadeDiarias(),
                h.getDataCheckoutPrevista(),
                h.getDataCheckoutReal(),
                h.getStatusHospedagem(),
                h.getValorTotal(),
                h.getValorAntecipado(),
                h.getValorPagoCheckin(),
                h.getValorPagoCheckout(),
                h.getTotalRecebido(),
                h.getSaldoAReceber(),
                usuarioRegistroNome,
                mensagemWhatsapp,
                Boolean.TRUE.equals(h.getCafeManhaIncluso()),
                Boolean.TRUE.equals(h.getFaturadoEmpresa()),
                h.getEmpresa() != null ? h.getEmpresa().getId() : null,
                h.getEmpresa() != null ? h.getEmpresa().getNome() : null,
                h.getStatusPagamentoEmpresa(),
                h.getDataQuitacaoEmpresa(),
                reservadoPorNome,
                checkinPorNome,
                checkoutPorNome,
                canceladoPorNome,
                h.getMotivoCancelamento(),
                h.getCanceladoEm(),
                estornadoPorNome,
                h.getMotivoEstorno(),
                h.getEstornadoEm()
        );
    }

    @Transactional
    public HospedagemResponse quitarEmpresa(Long hospedagemId, UsuarioPrincipal usuarioLogado) {
        Hospedagem hospedagem = hospedagemRepository.findById(hospedagemId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Hospedagem não encontrada."));
        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        Hospedagem salva = executarQuitacaoEmpresa(hospedagem, usuario);
        return toResponse(salva);
    }

    @Transactional
    public List<HospedagemResponse> quitarEmpresaEmLote(List<Long> hospedagemIds, UsuarioPrincipal usuarioLogado) {
        Usuario usuario = usuarioRepository.findById(usuarioLogado.getId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));

        List<HospedagemResponse> respostas = new ArrayList<>();
        for (Long id : hospedagemIds) {
            Hospedagem hospedagem = hospedagemRepository.findById(id)
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Hospedagem não encontrada (ID " + id + ")."));
            if (Boolean.TRUE.equals(hospedagem.getFaturadoEmpresa())
                    && hospedagem.getStatusPagamentoEmpresa() == StatusPagamentoEmpresa.PENDENTE) {
                respostas.add(toResponse(executarQuitacaoEmpresa(hospedagem, usuario)));
            }
        }
        return respostas;
    }

    private Hospedagem executarQuitacaoEmpresa(Hospedagem hospedagem, Usuario usuario) {
        if (!Boolean.TRUE.equals(hospedagem.getFaturadoEmpresa()) || hospedagem.getEmpresa() == null) {
            throw new RegraNegocioException("Esta hospedagem não está vinculada a faturamento para empresa.");
        }
        if (hospedagem.getStatusPagamentoEmpresa() == StatusPagamentoEmpresa.PAGO) {
            throw new RegraNegocioException("Esta hospedagem já foi quitada pela empresa.");
        }

        hospedagem.setStatusPagamentoEmpresa(StatusPagamentoEmpresa.PAGO);
        hospedagem.setDataQuitacaoEmpresa(LocalDateTime.now());
        Hospedagem salva = hospedagemRepository.save(hospedagem);

        Quarto quarto = salva.getQuarto();
        String detalhes = String.format("Quitação de faturamento da empresa %s para %s (Quarto %s, R$ %.2f) por %s.",
                salva.getEmpresa().getNome(), salva.getNomeHospede(), quarto.getNumero(),
                salva.getValorTotal(), usuario.getNome());
        registrarHistorico(quarto, salva, usuario, "QUITACAO_EMPRESA", quarto.getStatus(), quarto.getStatus(), detalhes);

        return salva;
    }

    private void aplicarEmpresaConveniada(Hospedagem hospedagem, boolean faturadoEmpresa, Long empresaId) {
        if (!faturadoEmpresa) {
            hospedagem.setFaturadoEmpresa(false);
            hospedagem.setEmpresa(null);
            hospedagem.setStatusPagamentoEmpresa(StatusPagamentoEmpresa.NAO_APLICAVEL);
            hospedagem.setDataQuitacaoEmpresa(null);
            return;
        }

        if (empresaId == null) {
            throw new RegraNegocioException("Selecione a empresa conveniada para faturamento posterior.");
        }

        EmpresaConveniada empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Empresa conveniada não encontrada."));

        if (!Boolean.TRUE.equals(empresa.getAtivo())) {
            throw new RegraNegocioException("A empresa '" + empresa.getNome() + "' está inativa e não aceita novos faturamentos.");
        }

        hospedagem.setFaturadoEmpresa(true);
        hospedagem.setEmpresa(empresa);
        if (hospedagem.getStatusPagamentoEmpresa() == null
                || hospedagem.getStatusPagamentoEmpresa() == StatusPagamentoEmpresa.NAO_APLICAVEL) {
            hospedagem.setStatusPagamentoEmpresa(StatusPagamentoEmpresa.PENDENTE);
        }
    }

    private void registrarHistorico(Quarto quarto,
                                    Hospedagem hospedagem,
                                    Usuario usuario,
                                    String tipo,
                                    StatusQuarto statusAnterior,
                                    StatusQuarto statusNovo,
                                    String detalhes) {
        HistoricoOperacao hist = new HistoricoOperacao();
        hist.setQuarto(quarto);
        hist.setHospedagem(hospedagem);
        hist.setUsuario(usuario);
        hist.setTipoOperacao(tipo);
        hist.setStatusAnterior(statusAnterior);
        hist.setStatusNovo(statusNovo);
        hist.setDetalhes(detalhes);
        historicoRepository.save(hist);
    }

    private void executarAposCommit(Runnable acao) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    acao.run();
                }
            });
        } else {
            acao.run();
        }
    }
}
