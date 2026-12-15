import React, { useState } from 'react';
import { AlertTriangle, Building2, CheckCircle2, X } from 'lucide-react';
import type { QuartoMapa } from '../../types';
import { formatarDataBR, formatarMoeda, parseValorDecimal } from '../../utils/formatters';

interface CheckoutModalProps {
  quarto: QuartoMapa;
  onFechar: () => void;
  onConfirmar: (
    valorPagoCheckout: number,
    observacaoLimpeza?: string,
    formaPagamento?: string
  ) => Promise<void>;
}

const FORMAS_PAGAMENTO = [
  { valor: 'PIX', label: 'Pix' },
  { valor: 'DINHEIRO', label: 'Dinheiro' },
  { valor: 'CARTAO_DEBITO', label: 'Cartão Débito' },
  { valor: 'CARTAO_CREDITO', label: 'Cartão Crédito' }
] as const;

export const CheckoutModal: React.FC<CheckoutModalProps> = ({ quarto, onFechar, onConfirmar }) => {
  const hosp = quarto.hospedagemAtual;
  const faturadoEmpresa = Boolean(hosp?.faturadoEmpresa);
  const valorTotal = hosp?.valorTotal ?? 0;
  const saldo = faturadoEmpresa ? 0 : (hosp?.saldoAReceber ?? 0);
  const jaPago = faturadoEmpresa ? 0 : Math.max(0, valorTotal - saldo);

  // Campo de pagamento inicia sempre vazio quando há saldo pendente
  const [valorPagoStr, setValorPagoStr] = useState('');
  const [formaPagamento, setFormaPagamento] = useState('');
  const [observacaoLimpeza, setObservacaoLimpeza] = useState('');
  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState<string | null>(null);

  const valorDigitado = saldo > 0 ? parseValorDecimal(valorPagoStr) : 0;
  const faltaReceber = Math.max(0, Number((saldo - valorDigitado).toFixed(2)));
  const excedeuSaldo = !faturadoEmpresa && saldo > 0 && valorDigitado > saldo + 0.001;
  const saldoQuitado = faturadoEmpresa || saldo <= 0 || (faltaReceber <= 0 && !excedeuSaldo);
  const precisaFormaPagamento = !faturadoEmpresa && valorDigitado > 0;
  const podeConfirmar =
    !salvando &&
    saldoQuitado &&
    (!precisaFormaPagamento || formaPagamento !== '');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErro(null);

    if (!faturadoEmpresa && faltaReceber > 0) {
      setErro(
        `Não é possível concluir o check-out com saldo pendente. Falta receber ${formatarMoeda(faltaReceber)}.`
      );
      return;
    }

    if (excedeuSaldo) {
      setErro('O valor informado não pode exceder o saldo a receber.');
      return;
    }

    if (precisaFormaPagamento && !formaPagamento) {
      setErro('Selecione a forma de pagamento recebida no check-out.');
      return;
    }

    try {
      setSalvando(true);
      await onConfirmar(
        faturadoEmpresa ? 0 : valorDigitado,
        observacaoLimpeza.trim() || undefined,
        precisaFormaPagamento ? formaPagamento : undefined
      );
    } catch (err) {
      setErro(err instanceof Error ? err.message : 'Erro ao concluir check-out.');
    } finally {
      setSalvando(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-slate-900/60 p-0 sm:p-4">
      <div className="w-full max-w-md max-h-[92vh] overflow-y-auto rounded-t-3xl sm:rounded-2xl bg-white p-5 shadow-2xl">
        <div className="flex items-center justify-between pb-3 border-b border-slate-100">
          <h2 className="text-lg font-extrabold text-slate-900">
            Check-out • Quarto {quarto.numero}
          </h2>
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

          {hosp && (
            <div className="rounded-xl bg-slate-50 border border-slate-200 p-3.5 text-sm space-y-1.5">
              <div className="font-bold text-slate-900">{hosp.nomeHospede}</div>
              <div className="text-xs text-slate-600">
                Entrada: {formatarDataBR(hosp.dataCheckin)} • Saída prevista:{' '}
                {formatarDataBR(hosp.dataCheckoutPrevista)}
              </div>

              {faturadoEmpresa ? (
                <div className="mt-2 rounded-xl bg-indigo-50 border border-indigo-200 px-3 py-2.5 text-xs space-y-1">
                  <div className="flex items-center gap-1.5 font-extrabold text-indigo-900">
                    <Building2 className="h-4 w-4 text-indigo-600" />
                    <span>Empresa: {hosp.nomeEmpresa || 'Conveniada'}</span>
                  </div>
                  <div className="text-indigo-800 font-medium">
                    Valor total: <strong>{formatarMoeda(valorTotal)}</strong> — Cobrança posterior, não cobrar no balcão.
                  </div>
                </div>
              ) : (
                <div className="pt-1.5 space-y-1 border-t border-slate-200/80 text-xs">
                  <div className="flex justify-between">
                    <span className="text-slate-600">Valor Total:</span>
                    <strong className="text-slate-900">{formatarMoeda(valorTotal)}</strong>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-600">Já Pago:</span>
                    <strong className="text-emerald-700">{formatarMoeda(jaPago)}</strong>
                  </div>
                  <div className="flex justify-between pt-1 text-sm">
                    <span className="font-bold text-slate-800">Saldo a Receber:</span>
                    <strong className={saldo > 0 ? 'text-amber-700 font-extrabold' : 'text-emerald-700 font-extrabold'}>
                      {formatarMoeda(saldo)}
                    </strong>
                  </div>
                </div>
              )}
            </div>
          )}

          {!faturadoEmpresa && saldo > 0 && (
            <div className="space-y-3">
              <div>
                <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
                  Valor Recebido no Check-out (R$) *
                </label>
                <input
                  type="number"
                  step="0.01"
                  min="0"
                  max={saldo}
                  inputMode="decimal"
                  value={valorPagoStr}
                  onChange={(e) => {
                    setValorPagoStr(e.target.value);
                    setErro(null);
                  }}
                  placeholder="0,00"
                  className="w-full rounded-xl border border-slate-300 px-3.5 py-3 text-base font-bold focus:border-emerald-600 focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => {
                    setValorPagoStr(saldo.toFixed(2));
                    setErro(null);
                  }}
                  className="mt-1.5 inline-flex items-center gap-1 rounded-lg bg-emerald-50 border border-emerald-200 px-2.5 py-1 text-[11px] font-bold text-emerald-800 hover:bg-emerald-100 active:scale-95 transition"
                >
                  <CheckCircle2 className="h-3.5 w-3.5" />
                  <span>Recebi o valor total ({formatarMoeda(saldo)})</span>
                </button>
              </div>

              {/* Aviso claro de valor pendente ou quitado */}
              {faltaReceber > 0 ? (
                <div className="flex items-center gap-2 rounded-xl border border-amber-300 bg-amber-50 px-3 py-2.5 text-xs font-bold text-amber-900">
                  <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
                  <span>Falta receber: {formatarMoeda(faltaReceber)}</span>
                </div>
              ) : excedeuSaldo ? (
                <div className="flex items-center gap-2 rounded-xl border border-rose-300 bg-rose-50 px-3 py-2.5 text-xs font-bold text-rose-800">
                  <AlertTriangle className="h-4 w-4 shrink-0 text-rose-600" />
                  <span>Valor excede o saldo a receber ({formatarMoeda(saldo)}).</span>
                </div>
              ) : null}

              {/* Forma de pagamento obrigatória quando há recebimento */}
              <div>
                <label className="block text-xs font-bold uppercase text-slate-600 mb-1.5">
                  Forma de Pagamento *
                </label>
                <div className="grid grid-cols-2 gap-2">
                  {FORMAS_PAGAMENTO.map((fp) => {
                    const ativa = formaPagamento === fp.valor;
                    return (
                      <button
                        key={fp.valor}
                        type="button"
                        onClick={() => {
                          setFormaPagamento(fp.valor);
                          setErro(null);
                        }}
                        className={`rounded-xl border px-3 py-2.5 text-xs font-bold transition active:scale-95 ${
                          ativa
                            ? 'border-emerald-600 bg-emerald-50 text-emerald-800 shadow-sm'
                            : 'border-slate-200 bg-white text-slate-700 hover:border-slate-300'
                        }`}
                      >
                        {fp.label}
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>
          )}

          <div>
            <label className="block text-xs font-bold uppercase text-slate-600 mb-1">
              Observação para a Limpeza (opcional)
            </label>
            <input
              type="text"
              value={observacaoLimpeza}
              onChange={(e) => setObservacaoLimpeza(e.target.value)}
              placeholder="Ex.: Trocar enxoval completo, frigobar usado..."
              className="w-full rounded-xl border border-slate-300 px-3.5 py-3 text-base"
            />
          </div>

          <div className="flex gap-2.5 pt-2">
            <button
              type="button"
              onClick={onFechar}
              className="min-h-[48px] flex-1 rounded-xl border border-slate-300 px-4 font-bold text-slate-700"
            >
              Voltar
            </button>
            <button
              type="submit"
              disabled={!podeConfirmar}
              className="min-h-[48px] flex-[2] rounded-xl bg-rose-600 px-4 font-bold text-white shadow-md hover:bg-rose-700 disabled:opacity-50"
            >
              {salvando ? 'Finalizando...' : 'Confirmar Saída'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
