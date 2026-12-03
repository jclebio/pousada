import React, { useEffect, useState } from 'react';
import { BedDouble, Check, Coffee, Copy, Loader2, Pencil, Plus, Trash2, X } from 'lucide-react';
import { api } from '../../api/client';
import { useAuth } from '../../context/AuthContext';
import type { TabelaCafe, ValorHospedagemItem } from '../../types';
import { formatarMoeda, parseValorDecimal } from '../../utils/formatters';

interface ModalTabelaCafeProps {
  aberto: boolean;
  onFechar: () => void;
}

interface LinhaEditavel {
  tipo: string;
  descricao: string;
  valorDiariaStr: string;
}

export const ModalTabelaCafe: React.FC<ModalTabelaCafeProps> = ({ aberto, onFechar }) => {
  const { isGerente } = useAuth();

  const [dados, setDados] = useState<TabelaCafe | null>(null);
  const [carregando, setCarregando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);
  const [copiado, setCopiado] = useState(false);

  // Modo edição (apenas GERENTE)
  const [editando, setEditando] = useState(false);
  const [salvando, setSalvando] = useState(false);
  const [linhasEdit, setLinhasEdit] = useState<LinhaEditavel[]>([]);
  const [valorCafeStr, setValorCafeStr] = useState('');
  const [itensCafeEdit, setItensCafeEdit] = useState('');
  const [observacoesEdit, setObservacoesEdit] = useState('');

  useEffect(() => {
    if (!aberto) return;
    setEditando(false);
    setErro(null);
    setCarregando(true);
    api
      .obterTabelaCafe()
      .then((res) => setDados(res))
      .catch((err) =>
        setErro(err instanceof Error ? err.message : 'Erro ao carregar valores e café da manhã.')
      )
      .finally(() => setCarregando(false));
  }, [aberto]);

  if (!aberto) return null;

  const iniciarEdicao = () => {
    if (!dados) return;
    setLinhasEdit(
      dados.valoresHospedagem.map((item) => ({
        tipo: item.tipo,
        descricao: item.descricao ?? '',
        valorDiariaStr: String(item.valorDiaria)
      }))
    );
    setValorCafeStr(String(dados.valorCafeIndividual));
    setItensCafeEdit(dados.itensCafeManha);
    setObservacoesEdit(dados.observacoes ?? '');
    setErro(null);
    setEditando(true);
  };

  const adicionarLinha = () => {
    setLinhasEdit((prev) => [...prev, { tipo: '', descricao: '', valorDiariaStr: '' }]);
  };

  const removerLinha = (index: number) => {
    setLinhasEdit((prev) => prev.filter((_, i) => i !== index));
  };

  const atualizarLinha = (index: number, campo: keyof LinhaEditavel, valor: string) => {
    setLinhasEdit((prev) =>
      prev.map((item, i) => (i === index ? { ...item, [campo]: valor } : item))
    );
  };

  const handleSalvar = async (e: React.FormEvent) => {
    e.preventDefault();
    setErro(null);

    const valoresHospedagem: ValorHospedagemItem[] = linhasEdit
      .filter((l) => l.tipo.trim() !== '')
      .map((l) => ({
        tipo: l.tipo.trim(),
        descricao: l.descricao.trim() || null,
        valorDiaria: parseValorDecimal(l.valorDiariaStr)
      }));

    if (valoresHospedagem.length === 0) {
      setErro('Informe ao menos uma categoria de hospedagem.');
      return;
    }

    if (!itensCafeEdit.trim()) {
      setErro('Informe os itens do café da manhã.');
      return;
    }

    try {
      setSalvando(true);
      const atualizado = await api.atualizarTabelaCafe({
        valoresHospedagem,
        valorCafeIndividual: parseValorDecimal(valorCafeStr),
        itensCafeManha: itensCafeEdit.trim(),
        observacoes: observacoesEdit.trim() || null
      });
      setDados(atualizado);
      setEditando(false);
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao salvar alterações.');
    } finally {
      setSalvando(false);
    }
  };

  const handleCopiarWhatsApp = async () => {
    if (!dados) return;
    const linhas: string[] = ['*VALORES DE HOSPEDAGEM E CAFÉ DA MANHÃ*', ''];

    linhas.push('🛏️ *Diárias:*');
    dados.valoresHospedagem.forEach((v) => {
      const desc = v.descricao ? ` (${v.descricao})` : '';
      linhas.push(`• ${v.tipo}${desc}: *${formatarMoeda(v.valorDiaria)}*`);
    });

    linhas.push('');
    linhas.push(`☕ *Café da Manhã Individual:* *${formatarMoeda(dados.valorCafeIndividual)}* por pessoa`);
    linhas.push(`🥐 *Itens inclusos:* ${dados.itensCafeManha}`);
    if (dados.observacoes) {
      linhas.push(`ℹ️ ${dados.observacoes}`);
    }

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

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-slate-900/60 p-0 sm:p-4"
      role="dialog"
      aria-modal="true"
    >
      <div className="w-full max-w-lg max-h-[92vh] overflow-y-auto rounded-t-3xl sm:rounded-2xl bg-white p-5 shadow-2xl space-y-4">
        {/* Cabeçalho */}
        <div className="flex items-center justify-between pb-3 border-b border-slate-100">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-amber-100 text-amber-700">
              <Coffee className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-extrabold text-slate-900">
                Valores de Diárias e Café da Manhã
              </h2>
              <p className="text-xs text-slate-500">
                Consulta rápida para atendimento na recepção
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onFechar}
            className="flex h-9 w-9 items-center justify-center rounded-full bg-slate-100 text-slate-600 hover:bg-slate-200"
            aria-label="Fechar"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        {erro && (
          <div className="rounded-xl bg-rose-50 border border-rose-200 p-3 text-xs font-semibold text-rose-700">
            {erro}
          </div>
        )}

        {carregando ? (
          <div className="flex items-center justify-center py-10 text-sm text-slate-500 gap-2">
            <Loader2 className="h-4 w-4 animate-spin" />
            <span>Carregando informações...</span>
          </div>
        ) : editando ? (
          /* ─── MODO EDIÇÃO (EXCLUSIVO GERENTE) ─── */
          <form onSubmit={handleSalvar} className="space-y-4">
            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <label className="text-xs font-bold uppercase text-slate-600">
                  Valores de Hospedagem (Diárias)
                </label>
                <button
                  type="button"
                  onClick={adicionarLinha}
                  className="inline-flex items-center gap-1 rounded-lg bg-slate-100 px-2.5 py-1 text-xs font-bold text-slate-700 hover:bg-slate-200"
                >
                  <Plus className="h-3.5 w-3.5" />
                  Adicionar tipo
                </button>
              </div>

              <div className="space-y-2">
                {linhasEdit.map((linha, idx) => (
                  <div
                    key={idx}
                    className="grid grid-cols-12 gap-2 items-center rounded-xl border border-slate-200 bg-slate-50 p-2"
                  >
                    <input
                      type="text"
                      required
                      placeholder="Tipo (ex: Casal)"
                      value={linha.tipo}
                      onChange={(e) => atualizarLinha(idx, 'tipo', e.target.value)}
                      className="col-span-5 rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs font-semibold"
                    />
                    <input
                      type="text"
                      placeholder="Descrição"
                      value={linha.descricao}
                      onChange={(e) => atualizarLinha(idx, 'descricao', e.target.value)}
                      className="col-span-3 rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs"
                    />
                    <input
                      type="number"
                      step="0.01"
                      min="0"
                      required
                      placeholder="R$"
                      value={linha.valorDiariaStr}
                      onChange={(e) => atualizarLinha(idx, 'valorDiariaStr', e.target.value)}
                      className="col-span-3 rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-xs font-bold"
                    />
                    <button
                      type="button"
                      onClick={() => removerLinha(idx)}
                      disabled={linhasEdit.length <= 1}
                      className="col-span-1 flex h-8 items-center justify-center text-rose-500 hover:text-rose-700 disabled:opacity-30"
                      title="Remover"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                ))}
              </div>
            </div>

            <div>
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Valor do Café da Manhã Individual (R$) *
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                required
                value={valorCafeStr}
                onChange={(e) => setValorCafeStr(e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm font-bold"
              />
            </div>

            <div>
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Itens do Café da Manhã *
              </label>
              <textarea
                rows={3}
                required
                value={itensCafeEdit}
                onChange={(e) => setItensCafeEdit(e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm resize-none"
              />
            </div>

            <div>
              <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                Observações / Horário (opcional)
              </label>
              <input
                type="text"
                value={observacoesEdit}
                onChange={(e) => setObservacoesEdit(e.target.value)}
                placeholder="Ex.: Horário do café: 06h30 às 09h30."
                className="w-full rounded-xl border border-slate-300 px-3 py-2.5 text-sm"
              />
            </div>

            <div className="flex gap-2.5 pt-2">
              <button
                type="button"
                onClick={() => setEditando(false)}
                disabled={salvando}
                className="min-h-[44px] flex-1 rounded-xl border border-slate-300 px-4 text-sm font-bold text-slate-700"
              >
                Cancelar
              </button>
              <button
                type="submit"
                disabled={salvando}
                className="min-h-[44px] flex-[2] rounded-xl bg-emerald-600 px-4 text-sm font-bold text-white shadow-sm hover:bg-emerald-700 disabled:opacity-60"
              >
                {salvando ? 'Salvando...' : 'Salvar Alterações'}
              </button>
            </div>
          </form>
        ) : dados ? (
          /* ─── MODO VISUALIZAÇÃO ─── */
          <div className="space-y-4">
            {/* 1. Valores de Hospedagem */}
            <div className="rounded-2xl border border-slate-200 bg-slate-50/70 p-3.5 space-y-2.5">
              <div className="flex items-center gap-1.5 text-xs font-extrabold uppercase text-slate-700">
                <BedDouble className="h-4 w-4 text-emerald-600" />
                <span>Valores de Hospedagem (Diárias)</span>
              </div>
              <div className="divide-y divide-slate-200/70 rounded-xl bg-white border border-slate-200">
                {dados.valoresHospedagem.map((item, idx) => (
                  <div
                    key={idx}
                    className="flex items-center justify-between gap-3 px-3.5 py-2.5 text-sm"
                  >
                    <div>
                      <div className="font-bold text-slate-900">{item.tipo}</div>
                      {item.descricao && (
                        <div className="text-xs text-slate-500">{item.descricao}</div>
                      )}
                    </div>
                    <span className="font-extrabold text-emerald-700 shrink-0">
                      {formatarMoeda(item.valorDiaria)}
                    </span>
                  </div>
                ))}
              </div>
            </div>

            {/* 2. Café da Manhã Individual */}
            <div className="rounded-2xl border border-amber-200 bg-amber-50/80 p-3.5 flex items-center justify-between gap-3">
              <div>
                <div className="text-xs font-extrabold uppercase text-amber-900">
                  Café da Manhã Individual
                </div>
                <div className="text-xs text-amber-800">Valor avulso por pessoa</div>
                {dados.observacoes && (
                  <div className="mt-1 text-[11px] font-semibold text-amber-900">
                    {dados.observacoes}
                  </div>
                )}
              </div>
              <span className="rounded-xl bg-white border border-amber-200 px-3 py-1.5 text-base font-extrabold text-amber-800 shrink-0">
                {formatarMoeda(dados.valorCafeIndividual)}
              </span>
            </div>

            {/* 3. Itens do Café da Manhã */}
            <div className="rounded-2xl border border-slate-200 bg-white p-3.5 space-y-1.5">
              <div className="text-xs font-extrabold uppercase text-slate-700">
                Itens do Café da Manhã
              </div>
              <p className="text-sm text-slate-700 leading-relaxed whitespace-pre-line">
                {dados.itensCafeManha}
              </p>
            </div>

            {/* Ações */}
            <div className="flex flex-wrap gap-2 pt-1">
              <button
                type="button"
                onClick={handleCopiarWhatsApp}
                className="flex min-h-[44px] flex-1 items-center justify-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2.5 text-xs font-bold text-white shadow-sm hover:bg-emerald-700 active:scale-[0.98]"
              >
                {copiado ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
                <span>{copiado ? 'Copiado!' : 'Copiar informações para WhatsApp'}</span>
              </button>

              {isGerente && (
                <button
                  type="button"
                  onClick={iniciarEdicao}
                  className="flex min-h-[44px] items-center justify-center gap-1.5 rounded-xl border border-slate-300 bg-white px-4 py-2.5 text-xs font-bold text-slate-700 hover:bg-slate-50 active:scale-[0.98]"
                >
                  <Pencil className="h-4 w-4" />
                  <span>Editar informações</span>
                </button>
              )}
            </div>
          </div>
        ) : null}
      </div>
    </div>
  );
};
