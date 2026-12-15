import { formatarDataBR, formatarMoeda } from './formatters';

export interface DadosMensagemCheckinWhatsApp {
  tipo?: 'CHECKIN' | 'RESERVA';
  numeroQuarto: string;
  nomeHospede: string;
  quantidadePessoas: number;
  dataCheckin: string;
  quantidadeDiarias: number;
  dataCheckoutPrevista: string;
  valorTotal: number;
  valorPago?: number;
  saldoAReceber?: number;
  cafeManhaIncluso?: boolean;
  faturadoEmpresa?: boolean;
  nomeEmpresa?: string | null;
  observacoes?: string | null;
  registradoPor?: string | null;
}

export function formatarMensagemCheckinWhatsApp(d: DadosMensagemCheckinWhatsApp): string {
  const isReserva = d.tipo === 'RESERVA';
  const linhas: string[] = [
    isReserva ? '📅 *RESERVA REGISTRADA*' : '🏨 *COMPROVANTE DE CHECK-IN*',
    `• Quarto: *${d.numeroQuarto}*`,
    `• Hóspede: ${d.nomeHospede} (${d.quantidadePessoas} pessoa(s))`,
    `• Entrada: ${formatarDataBR(d.dataCheckin)} | Diárias: ${d.quantidadeDiarias}`,
    `• Saída prevista: *${formatarDataBR(d.dataCheckoutPrevista)}*`
  ];

  if (d.cafeManhaIncluso) {
    linhas.push('☕ *Café da manhã:* Incluso');
  }

  const empresaLimpa = d.nomeEmpresa?.trim();
  if (d.faturadoEmpresa && empresaLimpa) {
    linhas.push(`🏢 *Empresa:* ${empresaLimpa} (faturado)`);
  }

  linhas.push(`• Valor Total: ${formatarMoeda(d.valorTotal)}`);

  if (!d.faturadoEmpresa) {
    const pago = d.valorPago ?? 0;
    const saldo =
      d.saldoAReceber !== undefined
        ? d.saldoAReceber
        : Math.max(0, (d.valorTotal ?? 0) - pago);

    linhas.push(
      isReserva
        ? `• Sinal Pago: ${formatarMoeda(pago)}`
        : `• Recebido até agora: ${formatarMoeda(pago)}`
    );

    if (saldo > 0) {
      linhas.push(`⚠️ *SALDO A RECEBER: ${formatarMoeda(saldo)}*`);
    }
  }

  const obsLimpa = d.observacoes?.trim();
  if (obsLimpa && obsLimpa.length > 0) {
    linhas.push(`📝 *Obs.:* ${obsLimpa}`);
  }

  if (d.registradoPor && d.registradoPor.trim().length > 0) {
    linhas.push(`• Registrado por: ${d.registradoPor.trim()}`);
  }

  return linhas.join('\n');
}
