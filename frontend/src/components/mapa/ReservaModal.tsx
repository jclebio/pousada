import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertTriangle,
  Building2,
  CalendarClock,
  CheckCircle2,
  Coffee,
  Loader2,
  Minus,
  Plus,
  X
} from 'lucide-react';
import { api } from '../../api/client';
import type {
  DisponibilidadeQuarto,
  EmpresaConveniada,
  QuartoMapa,
  ReservaPayload
} from '../../types';
import {
  formatarDataBR,
  hojeISO,
  parseValorDecimal,
  somarDiasISO
} from '../../utils/formatters';

interface ReservaModalProps {
  /** Quando fornecido, pré-seleciona o quarto (vindo do card). Quando null/undefined, o usuário escolhe. */
  quarto?: QuartoMapa | null;
  /** Lista de todos os quartos ativos — usada para o select quando quarto não está pré-selecionado. */
  quartosDisponiveis?: QuartoMapa[];
  onFechar: () => void;
  onConfirmar: (payload: ReservaPayload) => Promise<void>;
}

export const ReservaModal: React.FC<ReservaModalProps> = ({
  quarto: quartoProp,
  quartosDisponiveis = [],
  onFechar,
  onConfirmar
}) => {
  // Quando aberto globalmente (sem quarto pré-selecionado), o usuário escolhe via select
  const [quartoIdSelecionado, setQuartoIdSelecionado] = useState<number | ''>(
    quartoProp ? quartoProp.id : ''
  );

  const quartoEfetivo = useMemo(() => {
    if (quartoProp) return quartoProp;
    if (quartoIdSelecionado === '') return null;
    return quartosDisponiveis.find((q) => q.id === quartoIdSelecionado) ?? null;
  }, [quartoProp, quartoIdSelecionado, quartosDisponiveis]);

  const [nomeHospede, setNomeHospede] = useState('');
  const [quantidadePessoas, setQuantidadePessoas] = useState(2);
  const [dataCheckin, setDataCheckin] = useState(hojeISO());
  const [quantidadeDiarias, setQuantidadeDiarias] = useState(2);
  const [valorTotalStr, setValorTotalStr] = useState(
    quartoEfetivo?.diariaPadrao != null
      ? String((quartoEfetivo.diariaPadrao * 2).toFixed(2))
      : ''
  );
  const [valorAntecipadoStr, setValorAntecipadoStr] = useState('0');
  const [observacaoQuarto, setObservacaoQuarto] = useState('');
  const [cafeManhaIncluso, setCafeManhaIncluso] = useState(false);
  const [faturadoEmpresa, setFaturadoEmpresa] = useState(false);
  const [empresaId, setEmpresaId] = useState<number | ''>('');
  const [empresas, setEmpresas] = useState<EmpresaConveniada[]>([]);
  const [erroEmpresas, setErroEmpresas] = useState<string | null>(null);

  // Disponibilidade em tempo real por período
  const [disponibilidade, setDisponibilidade] = useState<DisponibilidadeQuarto[]>([]);
  const [carregandoDisp, setCarregandoDisp] = useState(false);

  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);

  useEffect(() => {
    api
      .listarEmpresas(true)
      .then((lista) => {
        setEmpresas(lista);
        setErroEmpresas(null);
      })
      .catch((err) => {
        setEmpresas([]);
        setErroEmpresas(err instanceof Error ? err.message : 'Erro ao carregar empresas.');
      });
  }, []);

  // Consulta disponibilidade com debounce de 250ms ao alterar data de chegada ou diárias
  useEffect(() => {
    if (!dataCheckin || quantidadeDiarias < 1) return;
    let cancelado = false;
    setCarregandoDisp(true);

    const timer = window.setTimeout(() => {
      api
        .consultarDisponibilidade(dataCheckin, quantidadeDiarias)
        .then((lista) => {
          if (!cancelado) {
            setDisponibilidade(lista);
          }
        })
        .catch(() => {
          if (!cancelado) {
            setDisponibilidade([]);
          }
        })
        .finally(() => {
          if (!cancelado) {
            setCarregandoDisp(false);
          }
        });
    }, 250);

    return () => {
      cancelado = true;
      window.clearTimeout(timer);
    };
  }, [dataCheckin, quantidadeDiarias]);

  const dataSaida = useMemo(
    () => somarDiasISO(dataCheckin, quantidadeDiarias),
    [dataCheckin, quantidadeDiarias]
  );

  const dispPorQuartoId = useMemo(() => {
    const map = new Map<number, DisponibilidadeQuarto>();
    for (const d of disponibilidade) {
      map.set(d.quartoId, d);
    }
    return map;
  }, [disponibilidade]);

  const dispQuartoSelecionado = quartoEfetivo
    ? dispPorQuartoId.get(quartoEfetivo.id) ?? null
    : null;

  const quartoIndisponivel = Boolean(
    dispQuartoSelecionado && !dispQuartoSelecionado.disponivelNoPeriodo
  );

  const quartosLivresPeriodo = useMemo(
    () => disponibilidade.filter((d) => d.disponivelNoPeriodo),
    [disponibilidade]
  );

  const atualizarDiarias = (nova: number) => {
    const d = Math.max(1, nova);
    setQuantidadeDiarias(d);
    const diaria = quartoEfetivo?.diariaPadrao ?? null;
    if (diaria != null) {
      setValorTotalStr((diaria * d).toFixed(2));
    }
  };

  // Quando o usuário troca o quarto no select ou clica num atalho, recalcula o valor sugerido
  const handleTrocarQuarto = (id: number | '') => {
    setQuartoIdSelecionado(id);
    setErro(null);
    if (id !== '') {
      const q = quartosDisponiveis.find((x) => x.id === id);
      const diaria = q?.diariaPadrao ?? dispPorQuartoId.get(id)?.valorDiaria ?? null;
      if (diaria != null) {
        setValorTotalStr((diaria * quantidadeDiarias).toFixed(2));
      }
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErro(null);
    if (!quartoEfetivo) {
      setErro('Selecione um quarto para a reserva.');
      return;
    }
    if (quartoIndisponivel) {
      setErro(
        dispQuartoSelecionado?.motivoIndisponibilidade ||
          'O quarto selecionado está indisponível para o período escolhido.'
      );
      return;
    }
    if (faturadoEmpresa && empresaId === '') {
      setErro('Selecione a empresa conveniada para faturamento.');
      return;
    }
    try {
      setSalvando(true);
      await onConfirmar({
        quartoId: quartoEfetivo.id,
        nomeHospede: nomeHospede.trim(),
        quantidadePessoas,
        dataCheckin,
        quantidadeDiarias,
        valorTotal: parseValorDecimal(valorTotalStr),
        valorAntecipado: faturadoEmpresa ? 0 : parseValorDecimal(valorAntecipadoStr),
        observacaoQuarto: observacaoQuarto.trim() || undefined,
        cafeManhaIncluso,
        faturadoEmpresa,
        empresaId: faturadoEmpresa && empresaId !== '' ? empresaId : null
      });
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Falha ao registrar reserva.');
    } finally {
      setSalvando(false);
    }
  };

  const tituloQuarto = quartoEfetivo ? `Quarto ${quartoEfetivo.numero}` : 'Nova Reserva';

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-slate-900/60 p-0 sm:p-4">
      <div className="w-full max-w-lg max-h-[92vh] overflow-y-auto rounded-t-3xl sm:rounded-2xl bg-white p-5 shadow-2xl">
        <div className="flex items-center justify-between pb-3 border-b border-slate-100">
          <div>
            <h2 className="text-lg font-extrabold text-slate-900">
              Reservar • {tituloQuarto}
            </h2>
            <p className="text-xs text-slate-500">
              {quartoProp
                ? 'Verificação automática de disponibilidade para o período'
                : 'Defina chegada e diárias para ver os quartos livres'}
            </p>
          </div>
          <button
            type="button"
            onClick={onFechar}
            className="flex h-10 w-10 items-center justify-center rounded-full bg-slate-100 text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-4 space-y-4">
          {erro && (
            <div className="rounded-xl bg-rose-50 border border-rose-200 p-3 text-xs font-semibold text-rose-700">
              {erro}
            </div>
          )}

          {/* 1. Período: Data de Chegada + Diárias (priorizado no topo) */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Data Prevista de Chegada *
              </label>
              <input
                type="date"
                required
                value={dataCheckin}
                onChange={(e) => setDataCheckin(e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-base"
              />
            </div>

            <div>
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Diárias
              </label>
              <div className="flex items-center justify-between rounded-xl border border-slate-300 px-2 py-1.5">
                <button
                  type="button"
                  onClick={() => atualizarDiarias(quantidadeDiarias - 1)}
                  className="flex h-9 w-9 items-center justify-center rounded-lg bg-slate-100 active:scale-95"
                >
                  <Minus className="h-4 w-4" />
                </button>
                <span className="text-base font-extrabold">{quantidadeDiarias}</span>
                <button
                  type="button"
                  onClick={() => atualizarDiarias(quantidadeDiarias + 1)}
                  className="flex h-9 w-9 items-center justify-center rounded-lg bg-slate-100 active:scale-95"
                >
                  <Plus className="h-4 w-4" />
                </button>
              </div>
            </div>
          </div>

          <div className="flex items-center justify-between rounded-2xl bg-sky-50 border border-sky-200 px-4 py-2.5">
            <span className="flex items-center gap-2 text-xs font-semibold text-sky-900">
              <CalendarClock className="h-4 w-4 text-sky-600" />
              Saída prevista:
            </span>
            <strong className="text-sm font-extrabold text-sky-700">
              {formatarDataBR(dataSaida)}
            </strong>
          </div>

          {/* 2. Faixa de Disponibilidade no Período + Seletor de Quarto */}
          {!quartoProp ? (
            <div className="space-y-2.5">
              {/* Resumo e atalho rápido de quartos livres */}
              <div className="rounded-xl border border-slate-200 bg-slate-50 p-3 space-y-2">
                <div className="flex items-center justify-between gap-2 text-xs">
                  <span className="font-bold text-slate-700">
                    {carregandoDisp
                      ? 'Verificando disponibilidade...'
                      : `${quartosLivresPeriodo.length} de ${disponibilidade.length || quartosDisponiveis.length} quarto(s) livre(s) no período`}
                  </span>
                  {carregandoDisp && <Loader2 className="h-3.5 w-3.5 animate-spin text-sky-600" />}
                </div>

                {!carregandoDisp && disponibilidade.length > 0 && (
                  quartosLivresPeriodo.length > 0 ? (
                    <div className="flex flex-wrap gap-1.5">
                      {quartosLivresPeriodo.map((d) => {
                        const selecionado = quartoIdSelecionado === d.quartoId;
                        return (
                          <button
                            key={d.quartoId}
                            type="button"
                            onClick={() => handleTrocarQuarto(d.quartoId)}
                            className={`rounded-lg px-2.5 py-1 text-xs font-bold transition active:scale-95 ${
                              selecionado
                                ? 'bg-emerald-600 text-white shadow-sm'
                                : 'bg-white border border-emerald-300 text-emerald-800 hover:bg-emerald-50'
                            }`}
                          >
                            Q{d.numero}
                          </button>
                        );
                      })}
                    </div>
                  ) : (
                    <p className="text-xs font-semibold text-rose-700">
                      Nenhum quarto disponível para o intervalo selecionado.
                    </p>
                  )
                )}
              </div>

              <div>
                <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                  Quarto *
                </label>
                <select
                  required
                  value={quartoIdSelecionado}
                  onChange={(e) =>
                    handleTrocarQuarto(e.target.value === '' ? '' : Number(e.target.value))
                  }
                  className={`w-full rounded-xl border px-3.5 py-3 text-sm font-semibold bg-white ${
                    quartoIndisponivel
                      ? 'border-rose-400 text-rose-900'
                      : 'border-slate-300 text-slate-900'
                  }`}
                >
                  <option value="">Selecione um quarto...</option>
                  {quartosDisponiveis.map((q) => {
                    const d = dispPorQuartoId.get(q.id);
                    const statusTexto = d
                      ? d.disponivelNoPeriodo
                        ? ' — ✓ Disponível'
                        : ` — ✗ Indisponível (${d.motivoIndisponibilidade || 'conflito'})`
                      : '';
                    return (
                      <option key={q.id} value={q.id}>
                        Quarto {q.numero}
                        {q.descricao ? ` (${q.descricao})` : ''}
                        {q.diariaPadrao != null ? ` • R$ ${q.diariaPadrao}/noite` : ''}
                        {statusTexto}
                      </option>
                    );
                  })}
                </select>
              </div>
            </div>
          ) : null}

          {/* Alerta inline de disponibilidade do quarto selecionado (tanto global quanto card específico) */}
          {quartoEfetivo && !carregandoDisp && dispQuartoSelecionado && (
            quartoIndisponivel ? (
              <div className="flex items-start gap-2 rounded-xl border border-rose-300 bg-rose-50 p-3 text-xs font-semibold text-rose-800">
                <AlertTriangle className="h-4 w-4 shrink-0 mt-0.5 text-rose-600" />
                <div>
                  <div>
                    Quarto {quartoEfetivo.numero} indisponível neste período:{' '}
                    <span className="font-bold">
                      {dispQuartoSelecionado.motivoIndisponibilidade}
                    </span>
                  </div>
                  {!quartoProp && quartosLivresPeriodo.length > 0 && (
                    <div className="mt-1 text-[11px] font-medium text-rose-700">
                      Selecione um dos quartos livres acima para continuar.
                    </div>
                  )}
                </div>
              </div>
            ) : (
              <div className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-800">
                <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
                <span>
                  Quarto {quartoEfetivo.numero} disponível para{' '}
                  {formatarDataBR(dataCheckin, true)} a {formatarDataBR(dataSaida, true)}.
                </span>
              </div>
            )
          )}

          {/* 3. Dados do Hóspede e Pessoas */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div className="sm:col-span-2">
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Nome do Hóspede *
              </label>
              <input
                type="text"
                required
                value={nomeHospede}
                onChange={(e) => setNomeHospede(e.target.value)}
                placeholder="Ex.: João Pereira"
                className="w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-base"
              />
            </div>

            <div>
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Pessoas
              </label>
              <div className="flex items-center justify-between rounded-xl border border-slate-300 px-2 py-1.5">
                <button
                  type="button"
                  onClick={() => setQuantidadePessoas((p) => Math.max(1, p - 1))}
                  className="flex h-8 w-8 items-center justify-center rounded-lg bg-slate-100"
                >
                  <Minus className="h-4 w-4" />
                </button>
                <span className="text-base font-extrabold">{quantidadePessoas}</span>
                <button
                  type="button"
                  onClick={() => setQuantidadePessoas((p) => p + 1)}
                  className="flex h-8 w-8 items-center justify-center rounded-lg bg-slate-100"
                >
                  <Plus className="h-4 w-4" />
                </button>
              </div>
            </div>
          </div>

          {/* 4. Café da manhã e Empresa conveniada */}
          <div className="space-y-2.5 rounded-2xl border border-slate-200 bg-slate-50/70 p-3.5">
            <label className="flex items-center gap-2.5 text-sm font-bold text-slate-800 cursor-pointer select-none">
              <input
                type="checkbox"
                checked={cafeManhaIncluso}
                onChange={(e) => setCafeManhaIncluso(e.target.checked)}
                className="h-4 w-4 rounded border-slate-300 text-amber-600"
              />
              <Coffee className="h-4 w-4 text-amber-600" />
              <span>Café da manhã incluso</span>
            </label>

            <label className="flex items-center gap-2.5 text-sm font-bold text-slate-800 cursor-pointer select-none">
              <input
                type="checkbox"
                checked={faturadoEmpresa}
                onChange={(e) => setFaturadoEmpresa(e.target.checked)}
                className="h-4 w-4 rounded border-slate-300 text-indigo-600"
              />
              <Building2 className="h-4 w-4 text-indigo-600" />
              <span>Reserva faturada para empresa (pagamento posterior)</span>
            </label>

            {faturadoEmpresa && (
              <div className="pt-1">
                <label className="block text-[11px] font-bold uppercase text-indigo-800 mb-1">
                  Empresa Conveniada *
                </label>
                <select
                  required={faturadoEmpresa}
                  value={empresaId}
                  onChange={(e) => setEmpresaId(e.target.value ? Number(e.target.value) : '')}
                  className="w-full rounded-xl border border-indigo-300 bg-white px-3 py-2.5 text-sm font-semibold text-slate-900 focus:border-indigo-600 focus:outline-none"
                >
                  <option value="">Selecione a empresa...</option>
                  {empresas.map((emp) => (
                    <option key={emp.id} value={emp.id}>
                      {emp.nome}
                    </option>
                  ))}
                </select>
                {erroEmpresas && (
                  <p className="mt-1 text-[11px] font-semibold text-rose-700">{erroEmpresas}</p>
                )}
              </div>
            )}
          </div>

          {/* 5. Valores e Observação */}
          <div className={faturadoEmpresa ? 'grid grid-cols-1 gap-3' : 'grid grid-cols-2 gap-3'}>
            <div>
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Valor Total (R$) *
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                inputMode="decimal"
                required
                value={valorTotalStr}
                onChange={(e) => setValorTotalStr(e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3 py-2.5 text-base font-bold"
              />
            </div>
            {!faturadoEmpresa && (
              <div>
                <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                  Sinal Pago (R$)
                </label>
                <input
                  type="number"
                  step="0.01"
                  min="0"
                  inputMode="decimal"
                  value={valorAntecipadoStr}
                  onChange={(e) => setValorAntecipadoStr(e.target.value)}
                  className="w-full rounded-xl border border-slate-300 px-3 py-2.5 text-base"
                />
              </div>
            )}
          </div>

          <div>
            <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
              Observação (opcional)
            </label>
            <input
              type="text"
              value={observacaoQuarto}
              onChange={(e) => setObservacaoQuarto(e.target.value)}
              placeholder="Ex.: Chega às 20h, pacote casal..."
              className="w-full rounded-xl border border-slate-300 px-3.5 py-2.5 text-base"
            />
          </div>

          <div className="flex gap-2.5 pt-2">
            <button
              type="button"
              onClick={onFechar}
              className="min-h-[48px] flex-1 rounded-xl border border-slate-300 px-4 font-bold text-slate-700"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={salvando || quartoIndisponivel}
              className="min-h-[48px] flex-[2] rounded-xl bg-sky-600 px-4 font-bold text-white shadow-md hover:bg-sky-700 disabled:opacity-50"
            >
              {salvando
                ? 'Salvando...'
                : quartoIndisponivel
                  ? 'Quarto Indisponível'
                  : 'Confirmar Reserva'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
