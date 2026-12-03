import React, { useCallback, useEffect, useState } from 'react';
import { CalendarClock, Coffee, Plus } from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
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
      registradoPor: reserva.registradoPor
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

  const handleConfirmarCheckin = async (payload: CheckinPayload) => {
    const res = await api.realizarCheckin(payload);
    setQuartoCheckin(null);
    setReservaCheckin(null);
    // Voltar ao mapa geral após check-in a partir da lista de reservas
    if (filtro === 'RESERVADO') setFiltro('TODOS');
    exibirToast('Check-in realizado com sucesso!');
    if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
    await carregarDados();
  };

  const handleConfirmarReserva = async (payload: ReservaPayload) => {
    const res = await api.registrarReserva(payload);
    setQuartoReserva(null);
    exibirToast('Reserva registrada!');
    if (res.mensagemWhatsapp) onNotificarMensagemWhatsapp?.(res.mensagemWhatsapp);
    await carregarDados();
  };

  const handleConfirmarCheckout = async (valorPagoCheckout: number, obs?: string) => {
    if (!quartoCheckout) return;
    const res = await api.realizarCheckout(quartoCheckout.id, valorPagoCheckout, obs);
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
