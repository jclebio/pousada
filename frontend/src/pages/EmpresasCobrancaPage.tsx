import React, { useCallback, useEffect, useState } from 'react';
import {
  Building2,
  Check,
  CheckCircle2,
  Coffee,
  Copy,
  Plus,
  Printer,
  Search,
  X
} from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type {
  EmpresaConveniada,
  EmpresaConveniadaPayload,
  RelatorioEmpresa,
  StatusPagamentoEmpresa
} from '../types';
import { formatarDataBR, formatarMoeda, hojeISO } from '../utils/formatters';

function primeiroDiaMesISO(): string {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  return `${y}-${m}-01`;
}

export const EmpresasCobrancaPage: React.FC = () => {
  const { isGerente } = useAuth();

  const [empresas, setEmpresas] = useState<EmpresaConveniada[]>([]);
  const [empresaIdSelecionada, setEmpresaIdSelecionada] = useState<number | ''>('');
  const [dataInicio, setDataInicio] = useState(primeiroDiaMesISO());
  const [dataFim, setDataFim] = useState(hojeISO());
  const [statusFiltro, setStatusFiltro] = useState<StatusPagamentoEmpresa | ''>('');

  const [relatorio, setRelatorio] = useState<RelatorioEmpresa | null>(null);
  const [carregando, setCarregando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);
  const [copiado, setCopiado] = useState(false);

  // Modal de empresas (cadastro/gerenciamento)
  const [modalEmpresaAberto, setModalEmpresaAberto] = useState(false);
  const [nomeEmpresa, setNomeEmpresa] = useState('');
  const [cnpjEmpresa, setCnpjEmpresa] = useState('');
  const [contatoEmpresa, setContatoEmpresa] = useState('');
  const [salvandoEmpresa, setSalvandoEmpresa] = useState(false);

  const exibirToast = (msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast((atual) => (atual === msg ? null : atual)), 3000);
  };

  const carregarEmpresas = useCallback(async () => {
    try {
      const lista = await api.listarEmpresas(false);
      setEmpresas(lista);
      if (lista.length > 0 && empresaIdSelecionada === '') {
        const primeiraAtiva = lista.find((e) => e.ativo) ?? lista[0];
        setEmpresaIdSelecionada(primeiraAtiva.id);
      }
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao carregar empresas conveniadas.');
    }
  }, [empresaIdSelecionada]);

  useEffect(() => {
    void carregarEmpresas();
  }, [carregarEmpresas]);

  const buscarRelatorio = useCallback(async () => {
    if (empresaIdSelecionada === '') return;
    try {
      setCarregando(true);
      setErro(null);
      const dados = await api.relatorioEmpresas(
        empresaIdSelecionada,
        dataInicio,
        dataFim,
        statusFiltro
      );
      setRelatorio(dados);
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao carregar relatório da empresa.');
    } finally {
      setCarregando(false);
    }
  }, [empresaIdSelecionada, dataInicio, dataFim, statusFiltro]);

  useEffect(() => {
    void buscarRelatorio();
  }, [buscarRelatorio]);

  const handleQuitarItem = async (hospedagemId: number, nomeHospede: string) => {
    if (!window.confirm(`Confirmar pagamento da hospedagem de ${nomeHospede}?`)) return;
    try {
      await api.quitarEmpresa(hospedagemId);
      exibirToast('Pagamento registrado com sucesso.');
      await buscarRelatorio();
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao quitar hospedagem.');
    }
  };

  const handleQuitarTodosPendentes = async () => {
    if (!relatorio) return;
    const pendentes = relatorio.itens
      .filter((i) => i.statusPagamentoEmpresa === 'PENDENTE')
      .map((i) => i.hospedagemId);
    if (pendentes.length === 0) return;

    if (
      !window.confirm(
        `Confirmar quitação de ${pendentes.length} hospedagem(ns) pendente(s) de ${relatorio.empresa.nome} (${formatarMoeda(relatorio.totalPendente)})?`
      )
    ) {
      return;
    }

    try {
      await api.quitarEmpresaEmLote(pendentes);
      exibirToast(`${pendentes.length} hospedagem(ns) marcada(s) como paga(s).`);
      await buscarRelatorio();
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao quitar hospedagens em lote.');
    }
  };

  const handleCopiarResumo = async () => {
    if (!relatorio) return;
    const linhas: string[] = [
      `*COBRANÇA DE HOSPEDAGENS — ${relatorio.empresa.nome}*`,
      `Período: ${formatarDataBR(relatorio.dataInicio)} a ${formatarDataBR(relatorio.dataFim)}`,
      ''
    ];

    if (relatorio.itens.length === 0) {
      linhas.push('Nenhuma hospedagem encontrada no período.');
    } else {
      relatorio.itens.forEach((item, idx) => {
        const cafe = item.cafeManhaIncluso ? ' | Café incluso' : '';
        const status = item.statusPagamentoEmpresa === 'PAGO' ? 'PAGO' : 'PENDENTE';
        linhas.push(
          `${idx + 1}. Quarto ${item.numeroQuarto} — ${item.nomeHospede} (${formatarDataBR(item.dataCheckin, true)} a ${formatarDataBR(item.dataCheckoutPrevista, true)}, ${item.quantidadeDiarias}d${cafe}) — ${formatarMoeda(item.valorTotal)} [${status}]`
        );
      });
    }

    linhas.push('');
    linhas.push(`Total de hospedagens: ${relatorio.totalHospedagens} (${relatorio.totalDiarias} diárias)`);
    linhas.push(`Total Pendente: *${formatarMoeda(relatorio.totalPendente)}*`);
    if (relatorio.totalPago > 0) {
      linhas.push(`Total Já Pago: ${formatarMoeda(relatorio.totalPago)}`);
    }
    linhas.push(`Valor Total do Período: *${formatarMoeda(relatorio.valorTotalGeral)}*`);

    const texto = linhas.join('\n');

    try {
      await navigator.clipboard.writeText(texto);
    } catch {
      const textarea = document.createElement('textarea');
      textarea.value = texto;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand('copy');
      textarea.remove();
    }

    setCopiado(true);
    window.setTimeout(() => setCopiado(false), 2000);
  };

  const handleCriarEmpresa = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!nomeEmpresa.trim()) return;
    try {
      setSalvandoEmpresa(true);
      const payload: EmpresaConveniadaPayload = {
        nome: nomeEmpresa.trim(),
        cnpj: cnpjEmpresa.trim() || null,
        contato: contatoEmpresa.trim() || null,
        ativo: true
      };
      const criada = await api.criarEmpresa(payload);
      setNomeEmpresa('');
      setCnpjEmpresa('');
      setContatoEmpresa('');
      await carregarEmpresas();
      setEmpresaIdSelecionada(criada.id);
      setModalEmpresaAberto(false);
      exibirToast(`Empresa "${criada.nome}" cadastrada!`);
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao cadastrar empresa.');
    } finally {
      setSalvandoEmpresa(false);
    }
  };

  const handleAlternarAtivoEmpresa = async (emp: EmpresaConveniada) => {
    try {
      await api.atualizarEmpresa(emp.id, {
        nome: emp.nome,
        cnpj: emp.cnpj,
        contato: emp.contato,
        ativo: !emp.ativo
      });
      await carregarEmpresas();
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao atualizar empresa.');
    }
  };

  return (
    <div className="mx-auto max-w-4xl px-4 py-4 pb-24 space-y-4">
      {/* Cabeçalho da Tela */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-indigo-100 text-indigo-700 no-print">
            <Building2 className="h-5 w-5" />
          </div>
          <div>
            <h2 className="text-lg font-extrabold text-slate-900">
              Cobrança de Empresas Conveniadas
            </h2>
            <p className="text-xs text-slate-500">
              Relatório por período, conferência de café da manhã e quitação
            </p>
          </div>
        </div>

        {isGerente && (
          <button
            type="button"
            onClick={() => setModalEmpresaAberto(true)}
            className="no-print flex min-h-[40px] items-center gap-1.5 rounded-xl bg-slate-900 px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-slate-800 active:scale-95"
          >
            <Plus className="h-4 w-4" />
            <span>Gerenciar Empresas</span>
          </button>
        )}
      </div>

      {toast && (
        <div className="no-print rounded-xl bg-emerald-600 px-4 py-2.5 text-xs font-bold text-white shadow-md">
          {toast}
        </div>
      )}

      {erro && (
        <div className="no-print rounded-xl bg-rose-50 border border-rose-200 px-4 py-3 text-xs font-semibold text-rose-700">
          {erro}
        </div>
      )}

      {/* Filtros */}
      <div className="no-print rounded-2xl border border-slate-200 bg-white p-4 shadow-sm space-y-3">
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div>
            <label className="block text-[11px] font-bold uppercase text-slate-600 mb-1">
              Empresa Conveniada
            </label>
            <select
              value={empresaIdSelecionada}
              onChange={(e) => setEmpresaIdSelecionada(e.target.value ? Number(e.target.value) : '')}
              className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-sm font-semibold text-slate-900"
            >
              {empresas.length === 0 && <option value="">Nenhuma empresa</option>}
              {empresas.map((emp) => (
                <option key={emp.id} value={emp.id}>
                  {emp.nome} {!emp.ativo ? '(Inativa)' : ''}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-[11px] font-bold uppercase text-slate-600 mb-1">
              Data Inicial
            </label>
            <input
              type="date"
              value={dataInicio}
              onChange={(e) => setDataInicio(e.target.value)}
              className="w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm"
            />
          </div>

          <div>
            <label className="block text-[11px] font-bold uppercase text-slate-600 mb-1">
              Data Final
            </label>
            <input
              type="date"
              value={dataFim}
              onChange={(e) => setDataFim(e.target.value)}
              className="w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm"
            />
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
          <div className="flex items-center gap-1.5">
            {(
              [
                { val: '', label: 'Todos' },
                { val: 'PENDENTE', label: 'Pendentes' },
                { val: 'PAGO', label: 'Pagos' }
              ] as const
            ).map((opt) => (
              <button
                key={opt.label}
                type="button"
                onClick={() => setStatusFiltro(opt.val)}
                className={`rounded-xl px-3 py-1.5 text-xs font-bold transition ${
                  statusFiltro === opt.val
                    ? 'bg-indigo-600 text-white shadow-sm'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                }`}
              >
                {opt.label}
              </button>
            ))}
          </div>

          <button
            type="button"
            onClick={() => void buscarRelatorio()}
            disabled={carregando}
            className="flex items-center gap-1.5 rounded-xl bg-slate-100 px-3 py-2 text-xs font-bold text-slate-700 hover:bg-slate-200"
          >
            <Search className="h-3.5 w-3.5" />
            <span>{carregando ? 'Atualizando...' : 'Atualizar'}</span>
          </button>
        </div>
      </div>

      {/* Resumo e Ações */}
      {relatorio && (
        <>
          {/* Cabeçalho exclusivo para Impressão/PDF */}
          <div className="hidden print:block border-b border-slate-300 pb-3 mb-4">
            <h1 className="text-xl font-bold text-slate-900">
              Demonstrativo de Cobrança — {relatorio.empresa.nome}
            </h1>
            {relatorio.empresa.cnpj && (
              <p className="text-xs text-slate-600">CNPJ: {relatorio.empresa.cnpj}</p>
            )}
            <p className="text-xs text-slate-600">
              Período: {formatarDataBR(relatorio.dataInicio)} a {formatarDataBR(relatorio.dataFim)}
            </p>
          </div>

          <div className="rounded-2xl border border-indigo-200 bg-indigo-50/70 p-4 space-y-3">
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
              <div className="rounded-xl bg-white p-3 border border-indigo-100">
                <div className="text-[11px] font-bold uppercase text-slate-500">Hospedagens</div>
                <div className="text-lg font-extrabold text-slate-900">
                  {relatorio.totalHospedagens}{' '}
                  <span className="text-xs font-semibold text-slate-500">
                    ({relatorio.totalDiarias}d)
                  </span>
                </div>
              </div>
              <div className="rounded-xl bg-white p-3 border border-amber-200">
                <div className="text-[11px] font-bold uppercase text-amber-700">A Cobrar (Pendente)</div>
                <div className="text-lg font-extrabold text-amber-700">
                  {formatarMoeda(relatorio.totalPendente)}
                </div>
              </div>
              <div className="rounded-xl bg-white p-3 border border-emerald-200">
                <div className="text-[11px] font-bold uppercase text-emerald-700">Já Pago</div>
                <div className="text-lg font-extrabold text-emerald-700">
                  {formatarMoeda(relatorio.totalPago)}
                </div>
              </div>
              <div className="rounded-xl bg-indigo-600 p-3 text-white">
                <div className="text-[11px] font-bold uppercase text-indigo-100">Total Geral</div>
                <div className="text-lg font-extrabold">
                  {formatarMoeda(relatorio.valorTotalGeral)}
                </div>
              </div>
            </div>

            <div className="no-print flex flex-wrap gap-2 pt-1">
              <button
                type="button"
                onClick={handleCopiarResumo}
                className="flex min-h-[40px] items-center gap-1.5 rounded-xl bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-emerald-700 active:scale-95"
              >
                {copiado ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
                <span>{copiado ? 'Copiado!' : 'Copiar resumo para WhatsApp / E-mail'}</span>
              </button>

              <button
                type="button"
                onClick={() => window.print()}
                className="flex min-h-[40px] items-center gap-1.5 rounded-xl border border-slate-300 bg-white px-3.5 py-2 text-xs font-bold text-slate-700 shadow-sm hover:bg-slate-50 active:scale-95"
              >
                <Printer className="h-4 w-4" />
                <span>Imprimir / Salvar PDF</span>
              </button>

              {relatorio.totalPendente > 0 && (
                <button
                  type="button"
                  onClick={handleQuitarTodosPendentes}
                  className="flex min-h-[40px] items-center gap-1.5 rounded-xl bg-indigo-600 px-3.5 py-2 text-xs font-bold text-white shadow-sm hover:bg-indigo-700 active:scale-95"
                >
                  <CheckCircle2 className="h-4 w-4" />
                  <span>Marcar Pendentes como Pagos</span>
                </button>
              )}
            </div>
          </div>

          {/* Lista / Tabela de Hospedagens */}
          {relatorio.itens.length === 0 ? (
            <div className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500">
              Nenhuma hospedagem faturada encontrada para os filtros selecionados.
            </div>
          ) : (
            <div className="rounded-2xl border border-slate-200 bg-white shadow-sm overflow-hidden">
              {/* Desktop Table */}
              <table className="hidden md:table w-full text-left text-xs">
                <thead className="bg-slate-50 border-b border-slate-200 text-slate-600 uppercase text-[11px]">
                  <tr>
                    <th className="px-4 py-3">Quarto</th>
                    <th className="px-4 py-3">Hóspede / Colaborador</th>
                    <th className="px-4 py-3">Período</th>
                    <th className="px-4 py-3">Diárias</th>
                    <th className="px-4 py-3">Café</th>
                    <th className="px-4 py-3 text-right">Valor</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3 no-print text-right">Ação</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {relatorio.itens.map((item) => (
                    <tr key={item.hospedagemId} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3 font-bold text-slate-900">{item.numeroQuarto}</td>
                      <td className="px-4 py-3 font-semibold text-slate-800">{item.nomeHospede}</td>
                      <td className="px-4 py-3 text-slate-600">
                        {formatarDataBR(item.dataCheckin, true)} →{' '}
                        {formatarDataBR(item.dataCheckoutPrevista, true)}
                      </td>
                      <td className="px-4 py-3">{item.quantidadeDiarias}d</td>
                      <td className="px-4 py-3">
                        {item.cafeManhaIncluso ? (
                          <span className="inline-flex items-center gap-1 rounded bg-amber-50 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
                            <Coffee className="h-3 w-3" /> Sim
                          </span>
                        ) : (
                          <span className="text-slate-400">Não</span>
                        )}
                      </td>
                      <td className="px-4 py-3 text-right font-bold text-slate-900">
                        {formatarMoeda(item.valorTotal)}
                      </td>
                      <td className="px-4 py-3">
                        {item.statusPagamentoEmpresa === 'PAGO' ? (
                          <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[11px] font-bold text-emerald-800">
                            Pago
                          </span>
                        ) : (
                          <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-[11px] font-bold text-amber-800">
                            Pendente
                          </span>
                        )}
                      </td>
                      <td className="px-4 py-3 no-print text-right">
                        {item.statusPagamentoEmpresa === 'PENDENTE' && (
                          <button
                            type="button"
                            onClick={() => void handleQuitarItem(item.hospedagemId, item.nomeHospede)}
                            className="rounded-lg bg-indigo-50 px-2.5 py-1 text-[11px] font-bold text-indigo-700 hover:bg-indigo-100"
                          >
                            Marcar Pago
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>

              {/* Mobile Cards */}
              <div className="md:hidden divide-y divide-slate-100">
                {relatorio.itens.map((item) => (
                  <div key={item.hospedagemId} className="p-4 space-y-2">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-bold text-sm text-slate-900">
                        Quarto {item.numeroQuarto} • {item.nomeHospede}
                      </span>
                      {item.statusPagamentoEmpresa === 'PAGO' ? (
                        <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-[11px] font-bold text-emerald-800">
                          Pago
                        </span>
                      ) : (
                        <span className="rounded-full bg-amber-100 px-2.5 py-0.5 text-[11px] font-bold text-amber-800">
                          Pendente
                        </span>
                      )}
                    </div>
                    <div className="flex flex-wrap items-center justify-between text-xs text-slate-600 gap-2">
                      <span>
                        {formatarDataBR(item.dataCheckin, true)} →{' '}
                        {formatarDataBR(item.dataCheckoutPrevista, true)} ({item.quantidadeDiarias}d)
                      </span>
                      <strong className="text-sm text-slate-900">
                        {formatarMoeda(item.valorTotal)}
                      </strong>
                    </div>
                    <div className="flex items-center justify-between pt-1">
                      <div>
                        {item.cafeManhaIncluso && (
                          <span className="inline-flex items-center gap-1 rounded bg-amber-50 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
                            <Coffee className="h-3 w-3" /> Café incluso
                          </span>
                        )}
                      </div>
                      {item.statusPagamentoEmpresa === 'PENDENTE' && (
                        <button
                          type="button"
                          onClick={() => void handleQuitarItem(item.hospedagemId, item.nomeHospede)}
                          className="no-print rounded-xl bg-indigo-600 px-3 py-1.5 text-xs font-bold text-white"
                        >
                          Marcar como Pago
                        </button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </>
      )}

      {/* Modal Gerenciar / Cadastrar Empresas Conveniadas */}
      {modalEmpresaAberto && (
        <div className="no-print fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-slate-900/60 p-0 sm:p-4">
          <div className="w-full max-w-md max-h-[90vh] overflow-y-auto rounded-t-3xl sm:rounded-2xl bg-white p-5 shadow-2xl space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100">
              <h3 className="text-base font-extrabold text-slate-900">Empresas Conveniadas</h3>
              <button
                type="button"
                onClick={() => setModalEmpresaAberto(false)}
                className="flex h-9 w-9 items-center justify-center rounded-full bg-slate-100 text-slate-600"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <form onSubmit={handleCriarEmpresa} className="space-y-3 rounded-xl bg-slate-50 p-3.5 border border-slate-200">
              <div className="text-xs font-bold uppercase text-slate-600">Nova Empresa</div>
              <input
                type="text"
                required
                value={nomeEmpresa}
                onChange={(e) => setNomeEmpresa(e.target.value)}
                placeholder="Nome da empresa *"
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm"
              />
              <div className="grid grid-cols-2 gap-2">
                <input
                  type="text"
                  value={cnpjEmpresa}
                  onChange={(e) => setCnpjEmpresa(e.target.value)}
                  placeholder="CNPJ (opcional)"
                  className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm"
                />
                <input
                  type="text"
                  value={contatoEmpresa}
                  onChange={(e) => setContatoEmpresa(e.target.value)}
                  placeholder="Contato (opcional)"
                  className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm"
                />
              </div>
              <button
                type="submit"
                disabled={salvandoEmpresa}
                className="w-full rounded-xl bg-slate-900 py-2.5 text-xs font-bold text-white hover:bg-slate-800 disabled:opacity-50"
              >
                {salvandoEmpresa ? 'Salvando...' : 'Cadastrar Empresa'}
              </button>
            </form>

            <div className="space-y-2">
              <div className="text-xs font-bold uppercase text-slate-500">Cadastradas</div>
              {empresas.map((emp) => (
                <div
                  key={emp.id}
                  className="flex items-center justify-between rounded-xl border border-slate-200 px-3 py-2.5 text-sm"
                >
                  <div>
                    <div className="font-bold text-slate-900">{emp.nome}</div>
                    {(emp.cnpj || emp.contato) && (
                      <div className="text-[11px] text-slate-500">
                        {[emp.cnpj, emp.contato].filter(Boolean).join(' • ')}
                      </div>
                    )}
                  </div>
                  <button
                    type="button"
                    onClick={() => void handleAlternarAtivoEmpresa(emp)}
                    className={`rounded-lg px-2.5 py-1 text-[11px] font-bold ${
                      emp.ativo
                        ? 'bg-emerald-100 text-emerald-800'
                        : 'bg-slate-200 text-slate-600'
                    }`}
                  >
                    {emp.ativo ? 'Ativa' : 'Inativa'}
                  </button>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
