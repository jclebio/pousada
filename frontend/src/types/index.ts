export type PerfilUsuario = 'GERENTE' | 'ATENDENTE' | 'VISUALIZADOR';

export type StatusQuarto =
  | 'DISPONIVEL'
  | 'RESERVADO'
  | 'OCUPADO'
  | 'AGUARDANDO_LIMPEZA'
  | 'EM_LIMPEZA'
  | 'EM_MANUTENCAO';

export type StatusHospedagem =
  | 'ATIVA'
  | 'FINALIZADA'
  | 'ESTORNADA'
  | 'RESERVADA'
  | 'CANCELADA';

export type StatusPagamentoEmpresa = 'NAO_APLICAVEL' | 'PENDENTE' | 'PAGO';

export interface EmpresaConveniada {
  id: number;
  nome: string;
  cnpj?: string | null;
  contato?: string | null;
  ativo: boolean;
}

export interface EmpresaConveniadaPayload {
  nome: string;
  cnpj?: string | null;
  contato?: string | null;
  ativo?: boolean;
}

export interface UsuarioResumo {
  id: number;
  nome: string;
  login: string;
  perfil: PerfilUsuario;
}

export interface UsuarioDetalhes {
  id: number;
  nome: string;
  login: string;
  perfil: PerfilUsuario;
  ativo: boolean;
  criadoEm?: string;
}

export interface AtualizarMeuPerfilPayload {
  nome?: string;
  senhaAtual?: string;
  novaSenha?: string;
}

export interface AtualizarUsuarioPorGerentePayload {
  nome: string;
  perfil: PerfilUsuario;
  ativo: boolean;
  novaSenha?: string;
}

export interface CriarUsuarioPayload {
  nome: string;
  login: string;
  senha: string;
  perfil: PerfilUsuario;
}

export interface LoginResponse {
  token: string;
  usuario: UsuarioResumo;
}

export interface HospedagemResumoMapa {
  id: number;
  nomeHospede: string;
  quantidadePessoas: number;
  dataCheckin: string;
  quantidadeDiarias: number;
  dataCheckoutPrevista: string;
  statusHospedagem: StatusHospedagem;
  valorTotal: number;
  valorAntecipado: number;
  valorPagoCheckin: number;
  saldoAReceber: number;
  registradoPor: string | null;
  cafeManhaIncluso?: boolean;
  faturadoEmpresa?: boolean;
  empresaId?: number | null;
  nomeEmpresa?: string | null;
  statusPagamentoEmpresa?: StatusPagamentoEmpresa | null;
}

export interface ReservaItem {
  id: number;
  quartoId: number;
  numeroQuarto: string;
  nomeHospede: string;
  quantidadePessoas: number;
  dataCheckin: string;
  quantidadeDiarias: number;
  dataCheckoutPrevista: string;
  dataCheckoutReal?: string | null;
  statusHospedagem: StatusHospedagem;
  valorTotal: number;
  valorAntecipado: number;
  valorPagoCheckin: number;
  valorPagoCheckout: number;
  totalRecebido: number;
  saldoAReceber: number;
  registradoPor: string | null;
  mensagemWhatsapp?: string | null;
  cafeManhaIncluso?: boolean;
  faturadoEmpresa?: boolean;
  empresaId?: number | null;
  nomeEmpresa?: string | null;
  statusPagamentoEmpresa?: StatusPagamentoEmpresa | null;
  dataQuitacaoEmpresa?: string | null;
  reservadoPorNome?: string | null;
  checkinPorNome?: string | null;
  checkoutPorNome?: string | null;
  canceladoPorNome?: string | null;
  motivoCancelamento?: string | null;
  canceladoEm?: string | null;
  estornadoPorNome?: string | null;
  motivoEstorno?: string | null;
  estornadoEm?: string | null;
}

export type HospedagemResponse = ReservaItem;

export interface HistoricoPage {
  content: ReservaItem[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  last: boolean;
}

export interface QuartoMapa {
  id: number;
  numero: string;
  descricao: string | null;
  capacidadeMaxima: number;
  diariaPadrao: number | null;
  status: StatusQuarto;
  observacaoAtual: string | null;
  ativo: boolean;
  dataCriacao: string;
  atualizadoEm: string;
  hospedagemAtual: HospedagemResumoMapa | null;
  proximaReserva?: HospedagemResumoMapa | null;
  mensagemWhatsapp?: string | null;
}

export interface QuartoRequest {
  numero: string;
  descricao?: string | null;
  capacidadeMaxima?: number;
  diariaPadrao?: number | null;
  ativo?: boolean;
  dataCriacao?: string;
}

export interface CheckinPayload {
  quartoId: number;
  reservaId?: number;
  nomeHospede: string;
  quantidadePessoas: number;
  dataCheckin: string;
  quantidadeDiarias: number;
  valorPagoCheckin: number;
  valorAntecipado?: number;
  valorTotal?: number;
  observacaoQuarto?: string;
  cafeManhaIncluso?: boolean;
  faturadoEmpresa?: boolean;
  empresaId?: number | null;
}

export interface ReservaPayload {
  quartoId: number;
  nomeHospede: string;
  quantidadePessoas: number;
  dataCheckin: string;
  quantidadeDiarias: number;
  valorTotal: number;
  valorAntecipado?: number;
  observacaoQuarto?: string;
  cafeManhaIncluso?: boolean;
  faturadoEmpresa?: boolean;
  empresaId?: number | null;
}

export interface RenovarDiariaPayload {
  diariasAdicionais: number;
  valorAdicional: number;
  valorPagoAgora?: number;
  observacao?: string;
}

export interface EditarHospedagemPayload {
  nomeHospede: string;
  quantidadePessoas: number;
  valorTotal: number;
  valorPagoCheckin?: number;
  motivo: string;
  cafeManhaIncluso?: boolean;
  faturadoEmpresa?: boolean;
  empresaId?: number | null;
}

export interface ItemRelatorioEmpresa {
  hospedagemId: number;
  numeroQuarto: string;
  nomeHospede: string;
  dataCheckin: string;
  dataCheckoutPrevista: string;
  dataCheckoutReal: string | null;
  quantidadeDiarias: number;
  cafeManhaIncluso: boolean;
  valorTotal: number;
  statusHospedagem: StatusHospedagem;
  statusPagamentoEmpresa: StatusPagamentoEmpresa;
  dataQuitacaoEmpresa: string | null;
}

export interface RelatorioEmpresa {
  empresa: EmpresaConveniada;
  dataInicio: string;
  dataFim: string;
  totalHospedagens: number;
  totalDiarias: number;
  totalPendente: number;
  totalPago: number;
  valorTotalGeral: number;
  itens: ItemRelatorioEmpresa[];
}

export interface ValorHospedagemItem {
  tipo: string;
  descricao?: string | null;
  valorDiaria: number;
}

export interface TabelaCafe {
  valoresHospedagem: ValorHospedagemItem[];
  valorCafeIndividual: number;
  itensCafeManha: string;
  observacoes?: string | null;
  atualizadoEm?: string | null;
  atualizadoPor?: string | null;
}

export interface AtualizarTabelaCafePayload {
  valoresHospedagem: ValorHospedagemItem[];
  valorCafeIndividual: number;
  itensCafeManha: string;
  observacoes?: string | null;
}

export interface DisponibilidadeQuarto {
  quartoId: number;
  numero: string;
  descricao: string | null;
  capacidadeMaxima: number;
  valorDiaria: number | null;
  statusAtual: StatusQuarto;
  disponivelNoPeriodo: boolean;
  motivoIndisponibilidade: string | null;
}

export interface DesempenhoQuarto {
  quartoId: number;
  numeroQuarto: string;
  descricao: string | null;
  ativo: boolean;
  diariasDisponiveis: number;
  diariasOcupadas: number;
  diariasVagas: number;
  taxaVacanciaPercentual: number;
  taxaOcupacaoPercentual: number;
  faturamentoRecebido: number;
  faturamentoAReceber: number;
  faturamentoTotal: number;
}

export interface DisponibilidadeDiaria {
  data: string;
  totalQuartosElegiveis: number;
  totalOcupados: number;
  totalVagos: number;
  quartosVagos: string[];
}

export interface RelatorioVacancia {
  dataInicio: string;
  dataFim: string;
  quantidadeDiasPeriodo: number;
  totalDiariasDisponiveis: number;
  totalDiariasOcupadas: number;
  totalDiariasVagas: number;
  taxaVacanciaPercentual: number;
  taxaOcupacaoPercentual: number;
  faturamentoRecebido: number;
  faturamentoAReceber: number;
  faturamentoTotal: number;
  diariaMedia: number;
  desempenhoPorQuarto: DesempenhoQuarto[];
  disponibilidadeDiaria: DisponibilidadeDiaria[];
}
