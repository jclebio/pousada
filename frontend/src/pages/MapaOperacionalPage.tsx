import React, { useCallback, useEffect, useState } from 'react';
import { Bell, Building2, CalendarClock, ChevronDown, ChevronUp, Coffee, Plus } from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { hojeISO, somarDiasISO } from '../utils/formatters';
import { formatarMensagemCheckinWhatsApp } from '../utils/whatsappFormatter';
import type {
  CheckinPayload,
  EditarHospedagemPayload,
  HospedagemResumoMapa,
  QuartoMapa,
  QuartoRequest,
  RenovarDiariaPayload,
  ReservaItem,
  ReservaPayload,
  StatusQuarto
} from '../types';
import { ResumoStatusBar, type FiltroStatusMapa } from '../components/mapa/ResumoStatusBar';
import { QuartoCard } from '../components/mapa/QuartoCard';
import { ListaReservasFuturas } from '../components/mapa/ListaReservasFuturas';
import { CheckinModal } from '../components/mapa/CheckinModal';
import { ReservaModal } from '../components/mapa/ReservaModal';
import { CheckoutModal } from '../components/mapa/CheckoutModal';
import { ManutencaoObservacaoModal } from '../components/mapa/ManutencaoObservacaoModal';
import { EstornoModal } from '../components/mapa/EstornoModal';
import { QuartoFormModal } from '../components/mapa/QuartoFormModal';
import { RenovarDiariaModal } from '../components/mapa/RenovarDiariaModal';
import { EditarHospedagemModal } from '../components/mapa/EditarHospedagemModal';
import ModalCancelamentoReserva, { type DadosCancelamento } from '../components/mapa/ModalCancelamentoReserva';
import { ModalTabelaCafe } from '../components/mapa/ModalTabelaCafe';

interface MapaOperacionalPageProps {
  sinalAtualizacao: number;
  onMudarEstadoCarregamento: (carregando: boolean) => void;
  onNotificarMensagemWhatsapp?: (msg: string | null | undefined) => void;
}

export const MapaOperacionalPage: React.FC<MapaOperacionalPageProps> = ({
  sinalAtualizacao,
  onMudarEstadoCarregamento,
  onNotificarMensagemWhatsapp
}) => {
  const { isGerente, isVisualizador } = useAuth();
  const [quartos, setQuartos] = useState<QuartoMapa[]>([]);
  const [reservas, setReservas] = useState<ReservaItem[]>([]);
  const [filtro, setFiltro] = useState<FiltroStatusMapa>('TODOS');
  const [mostrarInativos, setMostrarInativos] = useState(false);
  const [erroBanner, setErroBanner] = useState<string | null>(null);
  const [toastSucesso, setToastSucesso] = useState<string | null>(null);

  // Modais
  const [quartoCheckin, setQuartoCheckin] = useState<QuartoMapa | null>(null);
  const [reservaCheckin, setReservaCheckin] = useState<HospedagemResumoMapa | null>(null);
  // quartoReserva: null = modal fechado | QuartoMapa = pré-selecionado | 'global' = sem pré-seleção
  const [quartoReserva, setQuartoReserva] = useState<QuartoMapa | 'global' | null>(null);
  const [quartoCheckout, setQuartoCheckout] = useState<QuartoMapa | null>(null);
  const [modalTexto, setModalTexto] = useState<{
    quarto: QuartoMapa;
    modo: 'manutencao' | 'observacao';
  } | null>(null);
  const [quartoEstorno, setQuartoEstorno] = useState<QuartoMapa | null>(null);
  const [quartoRenovacao, setQuartoRenovacao] = useState<QuartoMapa | null>(null);
  const [quartoEdicaoHosp, setQuartoEdicaoHosp] = useState<QuartoMapa | null>(null);
  const [modalQuartoForm, setModalQuartoForm] = useState<{
    aberto: boolean;
    quarto?: QuartoMapa | null;
  }>({ aberto: false, quarto: null });
  const [dadosCancelamento, setDadosCancelamento] = useState<DadosCancelamento | null>(null);
  const [modalTabelaCafeAberto, setModalTabelaCafeAberto] = useState(false);
  const [alertasAberto, setAlertasAberto] = useState(false);

  const exibirToast = (msg: string) => {
    setToastSucesso(msg);
    window.setTimeout(() => {
      setToastSucesso((atual) => (atual === msg ? null : atual));
    }, 3000);
  };

  const carregarDados = useCallback(async (silencioso = false) => {
    try {
      if (!silencioso) onMudarEstadoCarregamento(true);
      const [lista, listaReservas] = await Promise.all([
        api.listarQuartos(isGerente && mostrarInativos),
        isVisualizador ? Promise.resolve([] as ReservaItem[]) : api.listarReservas()
      ]);
      setQuartos(lista);
      setReservas(listaReservas);
      setErroBanner(null);
    } catch (err) {
      if (!silencioso) {
        setErroBanner(err instanceof Error ? err.message : 'Erro ao carregar dados do mapa.');
      }
    } finally {
      if (!silencioso) onMudarEstadoCarregamento(false);
    }
  }, [isGerente, isVisualizador, mostrarInativos, onMudarEstadoCarregamento]);

  useEffect(() => {
    void carregarDados();
  }, [carregarDados, sinalAtualizacao]);

  // Atualização em tempo real (polling leve quando visível)
  // VISUALIZADOR: polling silencioso a cada 30s; demais perfis: 10s
  useEffect(() => {
    const intervaloMs = isVisualizador ? 30_000 : 10_000;
    const id = window.setInterval(() => {
      if (document.visibilityState === 'visible') {
        void carregarDados(true);
      }
    }, intervaloMs);
    return () => window.clearInterval(id);
  }, [carregarDados, isVisualizador]);

  const handleStatusDireto = async (quarto: QuartoMapa, novoStatus: StatusQuarto) => {
    try {
      const res = await api.alterarStatusQuarto(quarto.id, novoStatus);
      exibirToast(`Quarto ${quarto.numero} atualizado.`);
      if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
      await carregarDados();
    } catch (err) {
      setErroBanner(err instanceof Error ? err.message : 'Falha ao mudar status do quarto.');
    }
  };

  const handleAbrirCheckin = (quarto: QuartoMapa, reserva?: HospedagemResumoMapa | null) => {
    setQuartoCheckin(quarto);
    setReservaCheckin(reserva ?? null);
  };

  // Handler para check-in a partir da lista de reservas
  const handleCheckinDeReserva = (reserva: ReservaItem, quarto: QuartoMapa) => {
    // Converte ReservaItem → HospedagemResumoMapa para o modal de check-in
    const resumo: HospedagemResumoMapa = {
      id: reserva.id,
      nomeHospede: reserva.nomeHospede,
      quantidadePessoas: reserva.quantidadePessoas,
      dataCheckin: reserva.dataCheckin,
      quantidadeDiarias: reserva.quantidadeDiarias,
      dataCheckoutPrevista: reserva.dataCheckoutPrevista,
      statusHospedagem: reserva.statusHospedagem,
      valorTotal: reserva.valorTotal,
      valorAntecipado: reserva.valorAntecipado,
      valorPagoCheckin: reserva.valorPagoCheckin,
      saldoAReceber: reserva.saldoAReceber,
      registradoPor: reserva.registradoPor,
      cafeManhaIncluso: reserva.cafeManhaIncluso,
      faturadoEmpresa: reserva.faturadoEmpresa,
      empresaId: reserva.empresaId,
      nomeEmpresa: reserva.nomeEmpresa,
      statusPagamentoEmpresa: reserva.statusPagamentoEmpresa
    };
    setQuartoCheckin(quarto);
    setReservaCheckin(resumo);
  };

  const obterDadosCancelamento = (reservaId: number): DadosCancelamento => {
    const reservaEncontrada = reservas.find((r) => r.id === reservaId);
    if (reservaEncontrada) {
      return {
        reservaId,
        quartoNumero: reservaEncontrada.numeroQuarto,
        nomeHospede: reservaEncontrada.nomeHospede,
        dataCheckin: reservaEncontrada.dataCheckin,
        dataCheckoutPrevista: reservaEncontrada.dataCheckoutPrevista
      };
    }

    for (const q of quartos) {
      if (q.hospedagemAtual && q.hospedagemAtual.id === reservaId) {
        return {
          reservaId,
          quartoNumero: q.numero,
          nomeHospede: q.hospedagemAtual.nomeHospede,
          dataCheckin: q.hospedagemAtual.dataCheckin,
          dataCheckoutPrevista: q.hospedagemAtual.dataCheckoutPrevista
        };
      }
      if (q.proximaReserva && q.proximaReserva.id === reservaId) {
        return {
          reservaId,
          quartoNumero: q.numero,
          nomeHospede: q.proximaReserva.nomeHospede,
          dataCheckin: q.proximaReserva.dataCheckin,
          dataCheckoutPrevista: q.proximaReserva.dataCheckoutPrevista
        };
      }
    }

    return {
      reservaId,
      quartoNumero: '-',
      nomeHospede: `Reserva #${reservaId}`,
      dataCheckin: '',
      dataCheckoutPrevista: ''
    };
  };

  const handleCancelarReserva = (reservaId: number) => {
    setDadosCancelamento(obterDadosCancelamento(reservaId));
  };

  const handleConfirmarCancelamento = async (reservaId: number, motivo: string) => {
    try {
      const res = await api.cancelarReserva(reservaId, motivo);
      setDadosCancelamento(null);
      exibirToast('Reserva cancelada com sucesso.');
      if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
      await carregarDados();
    } catch (err) {
      setErroBanner(err instanceof Error ? err.message : 'Falha ao cancelar reserva.');
      throw err;
    }
  };

  const handleCopiarWhatsappHospedagem = (quarto: QuartoMapa, origem: 'ATUAL' | 'PROXIMA') => {
    const alvo = origem === 'ATUAL' ? quarto.hospedagemAtual : quarto.proximaReserva;
    if (!alvo) return;
    const isReserva = alvo.statusHospedagem === 'RESERVADA' || origem === 'PROXIMA';
    const valorPago = isReserva
      ? alvo.valorAntecipado
      : (alvo.valorAntecipado ?? 0) + (alvo.valorPagoCheckin ?? 0);
    const msg = formatarMensagemCheckinWhatsApp({
      tipo: isReserva ? 'RESERVA' : 'CHECKIN',
      numeroQuarto: quarto.numero,
      nomeHospede: alvo.nomeHospede,
      quantidadePessoas: alvo.quantidadePessoas,
      dataCheckin: alvo.dataCheckin,
      quantidadeDiarias: alvo.quantidadeDiarias,
      dataCheckoutPrevista: alvo.dataCheckoutPrevista,
      valorTotal: alvo.valorTotal,
      valorPago,
      saldoAReceber: alvo.saldoAReceber,
      cafeManhaIncluso: alvo.cafeManhaIncluso,
      faturadoEmpresa: alvo.faturadoEmpresa,
      nomeEmpresa: alvo.nomeEmpresa,
      observacoes: origem === 'ATUAL' ? quarto.observacaoAtual : null,
      registradoPor: alvo.registradoPor
    });
    onNotificarMensagemWhatsapp?.(msg);
  };

  const handleConfirmarCheckin = async (payload: CheckinPayload) => {
    const res = await api.realizarCheckin(payload);
    setQuartoCheckin(null);
    setReservaCheckin(null);
    // Voltar ao mapa geral após check-in a partir da lista de reservas
    if (filtro === 'RESERVADO') setFiltro('TODOS');
    exibirToast('Check-in realizado com sucesso!');
    const msg =
      res.mensagemWhatsapp ||
      formatarMensagemCheckinWhatsApp({
        tipo: 'CHECKIN',
        numeroQuarto: res.numeroQuarto,
        nomeHospede: res.nomeHospede,
        quantidadePessoas: res.quantidadePessoas,
        dataCheckin: res.dataCheckin,
        quantidadeDiarias: res.quantidadeDiarias,
        dataCheckoutPrevista: res.dataCheckoutPrevista,
        valorTotal: res.valorTotal,
        valorPago: res.totalRecebido,
        saldoAReceber: res.saldoAReceber,
        cafeManhaIncluso: res.cafeManhaIncluso,
        faturadoEmpresa: res.faturadoEmpresa,
        nomeEmpresa: res.nomeEmpresa,
        observacoes: payload.observacaoQuarto,
        registradoPor: res.registradoPor
      });
    onNotificarMensagemWhatsapp?.(msg);
    await carregarDados();
  };

  const handleConfirmarReserva = async (payload: ReservaPayload) => {
    const res = await api.registrarReserva(payload);
    setQuartoReserva(null);
    exibirToast('Reserva registrada!');
    const msg =
      res.mensagemWhatsapp ||
      formatarMensagemCheckinWhatsApp({
        tipo: 'RESERVA',
        numeroQuarto: res.numeroQuarto,
        nomeHospede: res.nomeHospede,
        quantidadePessoas: res.quantidadePessoas,
        dataCheckin: res.dataCheckin,
        quantidadeDiarias: res.quantidadeDiarias,
        dataCheckoutPrevista: res.dataCheckoutPrevista,
        valorTotal: res.valorTotal,
        valorPago: res.valorAntecipado,
        saldoAReceber: res.saldoAReceber,
        cafeManhaIncluso: res.cafeManhaIncluso,
        faturadoEmpresa: res.faturadoEmpresa,
        nomeEmpresa: res.nomeEmpresa,
        observacoes: payload.observacaoQuarto,
        registradoPor: res.registradoPor
      });
    onNotificarMensagemWhatsapp?.(msg);
    await carregarDados();
  };

  const handleConfirmarCheckout = async (
    valorPagoCheckout: number,
    obs?: string,
    formaPagamento?: string
  ) => {
    if (!quartoCheckout) return;
    const res = await api.realizarCheckout(
      quartoCheckout.id,
      valorPagoCheckout,
      obs,
      formaPagamento
    );
    setQuartoCheckout(null);
    exibirToast('Check-out concluído! Quarto aguardando limpeza.');
    if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
    await carregarDados();
  };

  const handleConfirmarModalTexto = async (texto: string) => {
    if (!modalTexto) return;
    if (modalTexto.modo === 'manutencao') {
      const res = await api.alterarStatusQuarto(modalTexto.quarto.id, 'EM_MANUTENCAO', texto);
      exibirToast(`Quarto ${modalTexto.quarto.numero} em manutenção.`);
      if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
    } else {
      await api.atualizarObservacaoQuarto(modalTexto.quarto.id, texto || null);
      exibirToast('Observação atualizada.');
    }
    setModalTexto(null);
    await carregarDados();
  };

  const handleConfirmarEstorno = async (motivo: string) => {
    if (!quartoEstorno?.hospedagemAtual) return;
    const res = await api.estornarHospedagem(quartoEstorno.hospedagemAtual.id, motivo);
    setQuartoEstorno(null);
    exibirToast('Check-in estornado com sucesso.');
    if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
    await carregarDados();
  };

  const handleConfirmarRenovacao = async (payload: RenovarDiariaPayload) => {
    if (!quartoRenovacao?.hospedagemAtual) return;
    const res = await api.renovarDiarias(quartoRenovacao.hospedagemAtual.id, payload);
    setQuartoRenovacao(null);
    exibirToast('Diária renovada com sucesso!');
    if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
    await carregarDados();
  };

  const handleConfirmarEdicaoHospedagem = async (
    hospedagemId: number,
    payload: EditarHospedagemPayload
  ) => {
    const res = await api.editarHospedagem(hospedagemId, payload);
    setQuartoEdicaoHosp(null);
    exibirToast('Hospedagem atualizada com sucesso!');
    if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
    await carregarDados();
  };

  const handleSalvarQuarto = async (payload: QuartoRequest) => {
    if (modalQuartoForm.quarto) {
      await api.atualizarQuarto(modalQuartoForm.quarto.id, payload);
      exibirToast(`Quarto ${payload.numero} atualizado!`);
    } else {
      await api.criarQuarto(payload);
      exibirToast(`Quarto ${payload.numero} cadastrado!`);
    }
    setModalQuartoForm({ aberto: false, quarto: null });
    await carregarDados();
  };

  // Quando o filtro é RESERVADO, mostra a lista de reservas futuras em vez dos cards
  const modoListaReservas = filtro === 'RESERVADO';

  const quartosVisiveis = quartos.filter((q) => {
    if (modoListaReservas || filtro === 'TODOS') return true;
    return q.status === filtro;
  });

  const hojeStr = hojeISO();
  const amanhaStr = somarDiasISO(hojeStr, 1);
  const reservasHoje = reservas.filter((r) => r.dataCheckin === hojeStr);
  const reservasAmanha = reservas.filter((r) => r.dataCheckin === amanhaStr);
  const totalAlertasProximas = reservasHoje.length + reservasAmanha.length;

  return (
    <div className="mx-auto max-w-4xl px-4 py-4 pb-24 space-y-4">
      {/* Banner de Modo Visualização */}
      {isVisualizador && (
        <div className="flex items-center gap-2 rounded-xl bg-sky-50 border border-sky-200 px-4 py-2.5 text-xs font-semibold text-sky-700">
          <span className="inline-block h-2 w-2 rounded-full bg-sky-500 animate-pulse" />
          Modo Visualização — Atualização automática ativa a cada 30 segundos
        </div>
      )}

      {/* Barra Superior Unificada de Ações */}
      <div className="flex flex-wrap items-center justify-between gap-2.5 rounded-2xl bg-white border border-slate-200 px-3.5 py-2.5 shadow-sm">
        {isGerente ? (
          <label className="flex items-center gap-2 text-xs font-semibold text-slate-700 select-none cursor-pointer">
            <input
              type="checkbox"
              checked={mostrarInativos}
              onChange={(e) => setMostrarInativos(e.target.checked)}
              className="h-4 w-4 rounded border-slate-300 text-slate-900"
            />
            <span>Mostrar inativos</span>
          </label>
        ) : (
          <span className="text-xs font-bold uppercase tracking-wide text-slate-500">
            Mapa de Quartos
          </span>
        )}

        <div className="flex flex-wrap items-center justify-end gap-2 ml-auto">
          <button
            type="button"
            onClick={() => setModalTabelaCafeAberto(true)}
            title="Consultar valores de diárias e café da manhã"
            className="flex min-h-[38px] items-center gap-1.5 rounded-xl border border-amber-300 bg-amber-50 px-3 py-1.5 text-xs font-bold text-amber-800 shadow-sm hover:bg-amber-100 active:scale-95 transition"
          >
            <Coffee className="h-4 w-4 text-amber-600" />
            <span>Valores e Café</span>
          </button>

          {!isVisualizador && (
            <button
              type="button"
              onClick={() => setQuartoReserva('global')}
              className="flex min-h-[38px] items-center gap-1.5 rounded-xl border border-sky-300 bg-white px-3 py-1.5 text-xs font-bold text-sky-700 shadow-sm active:scale-95 hover:bg-sky-50 transition"
            >
              <CalendarClock className="h-4 w-4" />
              <span>+ Nova Reserva</span>
            </button>
          )}

          {isGerente && (
            <button
              type="button"
              onClick={() => setModalQuartoForm({ aberto: true, quarto: null })}
              className="flex min-h-[38px] items-center gap-1.5 rounded-xl bg-slate-900 px-3 py-1.5 text-xs font-bold text-white shadow-sm active:scale-95 hover:bg-slate-800 transition"
            >
              <Plus className="h-4 w-4" />
              <span>+ Quarto</span>
            </button>
          )}
        </div>
      </div>

      {toastSucesso && (
        <div className="rounded-xl bg-emerald-600 px-4 py-2.5 text-xs font-bold text-white shadow-md">
          {toastSucesso}
        </div>
      )}

      {erroBanner && (
        <div className="rounded-xl bg-rose-50 border border-rose-200 px-4 py-3 text-xs font-semibold text-rose-700">
          {erroBanner}
        </div>
      )}

      {/* Faixa Compacta Recolhível: Lembretes de Chegada (Hoje e Amanhã) */}
      {!isVisualizador && totalAlertasProximas > 0 && (
        <div className="rounded-2xl border border-sky-200 bg-sky-50/80 shadow-sm overflow-hidden">
          <button
            type="button"
            onClick={() => setAlertasAberto((v) => !v)}
            className="w-full flex items-center justify-between gap-3 px-3.5 py-2.5 text-left hover:bg-sky-100/60 transition"
          >
            <div className="flex items-center gap-2 min-w-0">
              <div className="flex h-7 w-7 shrink-0 items-center justify-center rounded-lg bg-sky-600 text-white">
                <Bell className="h-3.5 w-3.5" />
              </div>
              <div className="min-w-0">
                <span className="text-xs font-extrabold text-sky-950">
                  Lembretes de Chegada
                </span>
                <span className="ml-2 text-[11px] font-semibold text-sky-800">
                  {reservasHoje.length > 0 && `${reservasHoje.length} hoje`}
                  {reservasHoje.length > 0 && reservasAmanha.length > 0 && ' • '}
                  {reservasAmanha.length > 0 && `${reservasAmanha.length} amanhã`}
                </span>
              </div>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              <span className="rounded-full bg-sky-600 px-2 py-0.5 text-[11px] font-bold text-white">
                {totalAlertasProximas}
              </span>
              {alertasAberto ? (
                <ChevronUp className="h-4 w-4 text-sky-700" />
              ) : (
                <ChevronDown className="h-4 w-4 text-sky-700" />
              )}
            </div>
          </button>

          {alertasAberto && (
            <div className="border-t border-sky-200 bg-white/90 px-3.5 py-3 space-y-3">
              {reservasHoje.length > 0 && (
                <div className="space-y-1.5">
                  <div className="text-[11px] font-extrabold uppercase tracking-wide text-emerald-700">
                    Entradas de Hoje ({reservasHoje.length})
                  </div>
                  <div className="space-y-1.5">
                    {reservasHoje.map((r) => {
                      const quartoAlvo = quartos.find((q) => q.id === r.quartoId);
                      return (
                        <div
                          key={r.id}
                          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-emerald-200 bg-emerald-50/50 px-3 py-2 text-xs"
                        >
                          <div className="min-w-0 flex-1 space-y-0.5">
                            <div className="font-bold text-slate-900 truncate">
                              Quarto {r.numeroQuarto} • {r.nomeHospede}{' '}
                              <span className="font-normal text-slate-600">
                                ({r.quantidadePessoas}p • {r.quantidadeDiarias}d)
                              </span>
                            </div>
                            {(r.cafeManhaIncluso || r.faturadoEmpresa) && (
                              <div className="flex flex-wrap gap-1">
                                {r.cafeManhaIncluso && (
                                  <span className="inline-flex items-center gap-1 rounded bg-amber-50 border border-amber-200 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800">
                                    <Coffee className="h-2.5 w-2.5" /> Café incluso
                                  </span>
                                )}
                                {r.faturadoEmpresa && (
                                  <span className="inline-flex items-center gap-1 rounded bg-indigo-50 border border-indigo-200 px-1.5 py-0.5 text-[10px] font-bold text-indigo-800">
                                    <Building2 className="h-2.5 w-2.5" /> {r.nomeEmpresa || 'Empresa'}
                                  </span>
                                )}
                              </div>
                            )}
                          </div>
                          {quartoAlvo && (
                            <button
                              type="button"
                              onClick={() => handleCheckinDeReserva(r, quartoAlvo)}
                              className="shrink-0 rounded-lg bg-emerald-600 px-2.5 py-1.5 text-[11px] font-bold text-white hover:bg-emerald-700 active:scale-95"
                            >
                              Dar Entrada
                            </button>
                          )}
                        </div>
                      );
                    })}
                  </div>
                </div>
              )}

              {reservasAmanha.length > 0 && (
                <div className="space-y-1.5">
                  <div className="text-[11px] font-extrabold uppercase tracking-wide text-sky-700">
                    Entradas de Amanhã — Faltando 1 dia ({reservasAmanha.length})
                  </div>
                  <div className="space-y-1.5">
                    {reservasAmanha.map((r) => (
                      <div
                        key={r.id}
                        className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-sky-200 bg-sky-50/50 px-3 py-2 text-xs"
                      >
                        <div className="min-w-0 flex-1 space-y-0.5">
                          <div className="font-bold text-slate-900 truncate">
                            Quarto {r.numeroQuarto} • {r.nomeHospede}{' '}
                            <span className="font-normal text-slate-600">
                              ({r.quantidadePessoas}p • {r.quantidadeDiarias}d)
                            </span>
                          </div>
                          {(r.cafeManhaIncluso || r.faturadoEmpresa) && (
                            <div className="flex flex-wrap gap-1">
                              {r.cafeManhaIncluso && (
                                <span className="inline-flex items-center gap-1 rounded bg-amber-50 border border-amber-200 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800">
                                  <Coffee className="h-2.5 w-2.5" /> Café incluso
                                </span>
                              )}
                              {r.faturadoEmpresa && (
                                <span className="inline-flex items-center gap-1 rounded bg-indigo-50 border border-indigo-200 px-1.5 py-0.5 text-[10px] font-bold text-indigo-800">
                                  <Building2 className="h-2.5 w-2.5" /> {r.nomeEmpresa || 'Empresa'}
                                </span>
                              )}
                            </div>
                          )}
                        </div>
                        <span className="rounded-md bg-sky-100 px-2 py-0.5 text-[10px] font-bold text-sky-800">
                          Preparar quarto
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      )}

      <ResumoStatusBar
        quartos={quartos}
        totalReservas={reservas.length}
        filtroAtual={filtro}
        onAlterarFiltro={setFiltro}
      />

      {/* Vista: Lista de reservas futuras (filtro RESERVADO) — oculta para VISUALIZADOR */}
      {modoListaReservas && !isVisualizador ? (
        <ListaReservasFuturas
          reservas={reservas}
          quartos={quartos}
          onConfirmarCheckin={handleCheckinDeReserva}
          onCancelarReserva={handleCancelarReserva}
        />
      ) : quartosVisiveis.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500">
          Nenhum quarto encontrado para o filtro selecionado.
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
          {quartosVisiveis.map((quarto) => (
            <QuartoCard
              key={quarto.id}
              quarto={quarto}
              isGerente={isGerente}
              ocultarFinanceiro={isVisualizador}
              onAbrirCheckin={isVisualizador ? undefined : handleAbrirCheckin}
              onAbrirReserva={isVisualizador ? undefined : setQuartoReserva}
              onAbrirCheckout={isVisualizador ? undefined : setQuartoCheckout}
              onAbrirManutencao={isVisualizador ? undefined : (q) => setModalTexto({ quarto: q, modo: 'manutencao' })}
              onAbrirObservacao={isVisualizador ? undefined : (q) => setModalTexto({ quarto: q, modo: 'observacao' })}
              onAbrirEstorno={isVisualizador ? undefined : setQuartoEstorno}
              onAbrirRenovacao={isVisualizador ? undefined : setQuartoRenovacao}
              onAbrirEdicaoHospedagem={isVisualizador ? undefined : setQuartoEdicaoHosp}
              onAbrirEdicaoQuarto={isVisualizador ? undefined : (q) => setModalQuartoForm({ aberto: true, quarto: q })}
              onAlterarStatusDireto={isVisualizador ? undefined : handleStatusDireto}
              onCancelarReserva={isVisualizador ? undefined : handleCancelarReserva}
              onCopiarWhatsappHospedagem={isVisualizador ? undefined : handleCopiarWhatsappHospedagem}
            />
          ))}
        </div>
      )}

      {quartoCheckin && (
        <CheckinModal
          quarto={quartoCheckin}
          reservaPreviaProp={reservaCheckin}
          onFechar={() => {
            setQuartoCheckin(null);
            setReservaCheckin(null);
          }}
          onConfirmar={handleConfirmarCheckin}
        />
      )}

      {quartoReserva && (
        <ReservaModal
          quarto={quartoReserva === 'global' ? null : quartoReserva}
          quartosDisponiveis={quartos.filter((q) => q.ativo)}
          onFechar={() => setQuartoReserva(null)}
          onConfirmar={handleConfirmarReserva}
        />
      )}

      {quartoCheckout && (
        <CheckoutModal
          quarto={quartoCheckout}
          onFechar={() => setQuartoCheckout(null)}
          onConfirmar={handleConfirmarCheckout}
        />
      )}

      {modalTexto && (
        <ManutencaoObservacaoModal
          quarto={modalTexto.quarto}
          modo={modalTexto.modo}
          onFechar={() => setModalTexto(null)}
          onConfirmar={handleConfirmarModalTexto}
        />
      )}

      {quartoEstorno && (
        <EstornoModal
          quarto={quartoEstorno}
          onFechar={() => setQuartoEstorno(null)}
          onConfirmar={handleConfirmarEstorno}
        />
      )}

      {quartoRenovacao && (
        <RenovarDiariaModal
          quarto={quartoRenovacao}
          onFechar={() => setQuartoRenovacao(null)}
          onConfirmar={handleConfirmarRenovacao}
        />
      )}

      {quartoEdicaoHosp && (
        <EditarHospedagemModal
          quarto={quartoEdicaoHosp}
          isGerente={isGerente}
          onFechar={() => setQuartoEdicaoHosp(null)}
          onConfirmar={handleConfirmarEdicaoHospedagem}
        />
      )}

      {modalQuartoForm.aberto && (
        <QuartoFormModal
          quartoExistente={modalQuartoForm.quarto}
          onFechar={() => setModalQuartoForm({ aberto: false, quarto: null })}
          onSalvar={handleSalvarQuarto}
        />
      )}

      <ModalCancelamentoReserva
        aberto={Boolean(dadosCancelamento)}
        dados={dadosCancelamento}
        onFechar={() => setDadosCancelamento(null)}
        onConfirmar={handleConfirmarCancelamento}
      />

      <ModalTabelaCafe
        aberto={modalTabelaCafeAberto}
        onFechar={() => setModalTabelaCafeAberto(false)}
      />
    </div>
  );
};
