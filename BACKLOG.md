# Backlog — Pousada Gestão

> Atualizado em: 2026-11-28  
> Monorepo: `backend/` (Java 21 / Spring Boot 3.4 / PostgreSQL 16 / Flyway) + `frontend/` (React 18 / TypeScript / Vite / Tailwind)

---

## Prioridade Alta

### ✅ Item 18 — Trilha completa de responsáveis e motivos na guia Histórico
**Status:** Implementado (2026-12-14)

**Solução implementada:**
- **Banco de Dados:** Migration Flyway `V10__adicionar_auditoria_etapas_hospedagem_reserva.sql` adicionando `reservado_por_usuario_id`, `checkin_por_usuario_id`, `checkout_por_usuario_id`, `cancelado_por_usuario_id`, `cancelado_em` e `estornado_em` (todas nullable para compatibilidade com registros antigos) na tabela `hospedagens`.
- **Backend (`Hospedagem`, `HospedagemResponse`, `HospedagemRepository`, `HospedagemService`):**
  - Grava automaticamente o usuário autenticado em cada etapa (`registrarReserva`, `realizarCheckin` herdando `reservadoPorUsuario`, `realizarCheckout`, `cancelarReserva` e `estornarCheckin`).
  - `GET /api/hospedagens` retorna `reservadoPorNome`, `checkinPorNome`, `checkoutPorNome`, `canceladoPorNome`, `motivoCancelamento`, `canceladoEm`, `estornadoPorNome`, `motivoEstorno` e `estornadoEm` com tratamento seguro para registros antigos (`null`).
  - Teste `deveRegistrarERetornarTrilhaCompletaDeResponsaveisNoHistorico` validando Reserva (Usuário A) → Check-in (Usuário B) → Check-out (Usuário C), além de cancelamento e estorno.
- **Frontend (`HistoricoPage.tsx`, `types/index.ts`):**
  - `CANCELADA`: exibe bloco destacado com **Cancelado por**, **Motivo** e **Reservado por**.
  - `ESTORNADA`: exibe bloco destacado com **Estornado por**, **Motivo do estorno** e **Check-in por**.
  - `FINALIZADA` e `ATIVA`: exibe rodapé compacto com a trilha **Reserva** (ou *"Check-in direto"*), **Check-in** e **Check-out**.

---

### ✅ Item 17 — Validação de quitação integral no Check-out (bloqueio de saldo pendente + forma de pagamento)
**Status:** Implementado (2026-12-14)

**Solução implementada:**
- **Backend (`HospedagemService.realizarCheckout`, `CheckoutRequest`):**
  - Em hospedagens particulares (`faturadoEmpresa == false`), valida que `valorPagoCheckout` quita integralmente o `saldoAReceber`; caso contrário, lança `400 Bad Request` com o valor exato faltante (`"Não é possível concluir o check-out com saldo pendente. Falta receber R$ ..."`) dentro de `@Transactional`, mantendo o quarto `OCUPADO` e a hospedagem `ATIVA`.
  - Adicionado campo opcional `formaPagamento` no `CheckoutRequest`, registrado no `historico_operacoes`.
  - Preservado o fluxo de check-out sem cobrança no balcão para hospedagens faturadas para empresas conveniadas.
  - Teste `deveBloquearCheckoutParticularComSaldoPendenteELiberarAposQuitacaoIntegral` validado em `PousadaFluxoOperacionalERelatorioTest`.
- **Frontend (`CheckoutModal.tsx`, `client.ts`, `MapaOperacionalPage.tsx`):**
  - Campo de pagamento no check-out inicia vazio (`""`, placeholder `"0,00"`) quando há saldo pendente, acompanhado do botão auxiliar `"Recebi o valor total (R$ ...)"`.
  - Resumo financeiro claro (**Valor Total**, **Já Pago**, **Saldo a Receber**), aviso inline `"Falta receber: R$ ..."`, seleção obrigatória de **Forma de Pagamento** (Pix, Dinheiro, Cartão Débito, Cartão Crédito) e bloqueio do botão **"Confirmar Saída"** enquanto o saldo não estiver quitado.

---

### ✅ Item 16 — Mensagem WhatsApp de Check-in e Reserva com Saldo em Destaque, Empresa e Observações
**Status:** Implementado (2026-12-14)

**Solução implementada:**
- **Backend (`FormatadorComprovanteWhatsApp`, `NotificacaoWhatsAppService`, `HospedagemService`):**
  - `DadosCheckinWhatsApp` e `DadosReservaWhatsApp` atualizados com `cafeManhaIncluso`, `faturadoEmpresa`, `nomeEmpresa` e `observacoes`.
  - Formatação condicional: exibe `☕ *Café da manhã:* Incluso`, `🏢 *Empresa:* <nome> (faturado)`, `⚠️ *SALDO A RECEBER: R$ ...*` (somente quando `saldo > 0` e não faturado para empresa) e `📝 *Obs.:* <texto>` (somente quando preenchido).
- **Frontend (`whatsappFormatter.ts`, `QuartoCard.tsx`, `MapaOperacionalPage.tsx`):**
  - Criada função utilitária compartilhada `formatarMensagemCheckinWhatsApp` espelhando as mesmas regras condicionais.
  - Adicionado botão discreto de WhatsApp no card do quarto ocupado/reservado (e no box de Próxima Reserva) para reabrir e copiar o comprovante formatado a qualquer momento pelo `WhatsAppModal`.

---

### ✅ Item 15 — Disponibilidade em tempo real no Modal de Reserva
**Status:** Implementado (2026-12-13)

**Solução implementada:**
- **Backend:**
  - Criado DTO `DisponibilidadeQuartoDTO` e método `HospedagemService.consultarDisponibilidade(dataEntrada, diarias)` reutilizando a mesma regra de conflito de datas e status físico de `registrarReserva`.
  - Adicionado endpoint `GET /api/hospedagens/disponibilidade?dataEntrada=YYYY-MM-DD&diarias=N` (acessível por `GERENTE` e `ATENDENTE`).
  - Adicionado teste `deveConsultarDisponibilidadePorPeriodoConsistenteComValidacaoDeConflito` em `PousadaFluxoOperacionalERelatorioTest`.
- **Frontend (`ReservaModal.tsx`):**
  - Ordem adaptativa priorizando **Data prevista de chegada** e **Diárias** (com saída prevista calculada) antes da seleção de quarto.
  - Consulta de disponibilidade em tempo real com debounce de `250ms` ao alterar data ou diárias.
  - Faixa compacta de quartos livres no período com botões de seleção rápida (`Q01`, `Q02`...) e `<select>` indicando explicitamente `✓ Disponível` ou `✗ Indisponível (motivo)`.
  - Alerta inline imediato de conflito e desabilitação do botão **"Confirmar Reserva"** enquanto o quarto selecionado estiver indisponível no período.

---

### ✅ Item 14 — Ajuste de ícones PWA e Web App Manifest para atalho limpo no Desktop
**Status:** Implementado (2026-12-10)

**Solução implementada:**
- **Ícones PNG em `frontend/public/`:**
  - `pwa-192x192.png` e `pwa-512x512.png` gerados em `RGBA` com cantos arredondados e fundo transparente limpo fora do contorno (sem cantos brancos residuais no desktop).
  - `pwa-maskable-512x512.png` gerado em `RGB` opaco (`#0f172a`) com símbolo centralizado na safe zone (`76%`) para `purpose: "maskable"`.
  - `apple-touch-icon.png` mantido em `180x180` opaco para iOS.
- **Manifesto (`vite.config.ts`):** `purpose` separado entre `"any"` (PNGs padrão) e `"maskable"` (`pwa-maskable-512x512.png`).

---

### ✅ Item 13 — Reservas em quartos em limpeza, Café/Empresa na reserva e Alertas de Chegada (Hoje e Amanhã)
**Status:** Implementado (2026-12-09)

**Solução implementada:**
- **Reservas para o mesmo dia em limpeza (`HospedagemService`):** Quartos em `AGUARDANDO_LIMPEZA` ou `EM_LIMPEZA` agora aceitam agendamentos para hoje (`LocalDate.now()`), preservando o status de limpeza até a equipe liberar o quarto.
- **Café da manhã e Empresa conveniada na reserva + herança no check-in:**
  - Colunas `cafe_manha_incluso`, `faturado_empresa` e `empresa_id` já unificadas na tabela `hospedagens` (desde `V8`).
  - `ReservaModal` atualizado com checkbox **"Café da manhã incluso"** e opção **"Reserva faturada para empresa"** com `<select>` obrigatório de empresas ativas.
  - `QuartoCard` exibe selos de café e empresa no box **"Próxima Reserva"**.
  - `MapaOperacionalPage.handleCheckinDeReserva` e `CheckinModal` herdam automaticamente café da manhã e empresa ao clicar em **"Dar Entrada"**.
- **Alertas de Reservas Próximas (Painel + `@Scheduled`):**
  - `MapaOperacionalPage`: faixa compacta recolhível **"Lembretes de Chegada"** com badge de contagem exibindo **Entradas de Hoje** (com botão rápido *"Dar Entrada"*) e **Entradas de Amanhã**.
  - Backend: `@EnableScheduling` + `AlertaReservasSchedulerService` executando no fuso `America/Sao_Paulo` em horários configuráveis (`ALERTA_RESERVAS_CRON_MANHA` padrão `07:30` e `ALERTA_RESERVAS_CRON_NOITE` padrão `18:00`) com envio opcional para `ALERTA_RESERVAS_WEBHOOK_URL` ou log limpo quando vazio.
- **Testes:** `devePermitirReservaParaHojeEmLimpezaComCafeEEmpresaEHerdarNoCheckin` validado em `PousadaFluxoOperacionalERelatorioTest`.

---

### ✅ Item 12 — Refinamento visual e ergonômico (UI/UX) da guia Mapa
**Status:** Implementado (2026-12-02)

**Solução implementada:**
- **Barra superior unificada (`MapaOperacionalPage.tsx`):** `"Mostrar inativos"` (esquerda, `GERENTE`) e botões `"Valores e Café"`, `"+ Nova Reserva"` e `"+ Quarto"` agrupados à direita em uma única barra responsiva.
- **Filtros de status (`ResumoStatusBar.tsx`):** Melhorado o contraste das pílulas e contadores zerados, mantendo rolagem horizontal suave (`overflow-x-auto whitespace-nowrap`).
- **Cards dos quartos (`QuartoCard.tsx`):**
  - Ações secundárias (manutenção `Wrench`, observação e edição) agrupadas no canto superior direito com tooltips descritivos.
  - Rodapé exclusivo para ações operacionais principais (`Check-in` / `Reservar`, `Check-out` / `Renovar` / `Estornar`, limpeza e conclusão de reparo) com alinhamento uniforme na base (`flex flex-col h-full justify-between`).
  - Melhorada a quebra de linha e legibilidade da descrição/capacidade/diária no cabeçalho do card.

---

### ✅ Item 11 — Tabela de Valores de Hospedagem, Café Individual e Itens do Café no Mapa
**Status:** Implementado (2026-12-02)

**Problema:** Funcionários precisavam consultar rapidamente os valores de referência das diárias, o preço do café da manhã individual e os itens servidos no café durante o atendimento, sem poluir a grade de quartos do Mapa e permitindo edição apenas pelo `GERENTE`.

**Solução implementada:**
- **Banco de Dados:** Migration Flyway `V9__criar_tabela_info_hospedagem_cafe.sql` criando a tabela `configuracoes_pousada` (registro inicial padrão `id = 1`) e liberando `quarto_id` nulo em `historico_operacoes` para auditoria global.
- **Backend:**
  - Entidade `ConfiguracaoPousada`, `ConfiguracaoPousadaRepository`, DTOs (`ValorHospedagemItemDTO`, `TabelaCafeResponse`, `AtualizarTabelaCafeRequest`), `ConfiguracaoPousadaService` e `ConfiguracaoPousadaController`.
  - `GET /api/configuracoes/tabela-cafe` acessível a `GERENTE`, `ATENDENTE` e `VISUALIZADOR`.
  - `PUT /api/configuracoes/tabela-cafe` restrito a `GERENTE` (`403 Forbidden` para demais perfis), gravando auditoria `ATUALIZACAO_TABELA_CAFE` em `historico_operacoes`.
  - Testes automatizados em `PousadaFluxoOperacionalERelatorioTest` validando consulta para os 3 perfis, bloqueio `403` para `ATENDENTE`/`VISUALIZADOR`, atualização pelo `GERENTE` e registro no histórico.
- **Frontend:**
  - Botão compacto e discreto **"Valores e Café"** ao lado da barra de filtros de status na guia Mapa (`MapaOperacionalPage`).
  - `ModalTabelaCafe`: exibe valores de hospedagem por categoria, valor do café individual, observações/horário, lista de itens do café da manhã, botão **"Copiar informações para WhatsApp"** e modo de edição exclusivo para `GERENTE`.

**Critério de aceite:**
- [x] Botão discreto no Mapa não altera os cards de quartos.
- [x] Todos os perfis consultam (`200 OK`); apenas `GERENTE` edita (`PUT` retorna `403` para outros perfis).
- [x] Testes de backend (`mvn test`) e build do frontend (`npm run build`) passando.

---

### ✅ Item 10 — Suporte completo a PWA Standalone no iPhone (Safari / iOS)
**Status:** Implementado (2026-11-28)

**Problema:** O PWA possuía apenas `icon.svg` e configurações genéricas, sem `apple-touch-icon.png`, ícones PNG no manifesto ou instruções de instalação no iOS.

**Solução implementada:**
- **Ícones PNG em `frontend/public/`:** Gerados `apple-touch-icon.png` (`180x180` opaco), `pwa-192x192.png` (`192x192`) e `pwa-512x512.png` (`512x512`) a partir do design de `icon.svg`.
- **Meta tags iOS (`frontend/index.html`):** Adicionados `apple-mobile-web-app-capable="yes"`, `apple-mobile-web-app-status-bar-style="default"`, `apple-mobile-web-app-title="Pousada"`, links `apple-touch-icon` e viewport `width=device-width, initial-scale=1.0, viewport-fit=cover`.
- **Manifesto e Service Worker (`frontend/vite.config.ts`):** `scope: "/"`, `start_url: "/"`, `display: "standalone"`, ícones PNG `192x192` e `512x512`, `cleanupOutdatedCaches: true`, `clientsClaim: true`, `skipWaiting: true` e `navigateFallback: "/index.html"` (ignorando `/api/`).
- **Safe Area & Guia de Instalação (`index.css`, `TopBar.tsx`, `LoginPage.tsx`):** Adicionado `pt-safe` (`env(safe-area-inset-top)`) no cabeçalho e guia discreto na tela de login quando acessada no Safari do iOS fora do modo standalone.

**Critério de aceite:**
- [x] `npm run build` gera `dist/manifest.webmanifest`, `dist/apple-touch-icon.png`, `dist/pwa-192x192.png`, `dist/pwa-512x512.png` e `dist/sw.js` sem erros.

---

### ✅ Item 9 — Café da manhã incluso e Empresas Conveniadas (Faturamento Posterior)
**Status:** Implementado (2026-11-28)

**Problema:** A equipe precisava identificar rapidamente nos cards dos quartos se a hospedagem inclui café da manhã e controlar estadias faturadas para empresas conveniadas (como `Lima Transportes` e `CLC`), evitando cobrança no balcão/caixa do dia e gerando relatório de cobrança por período e empresa.

**Solução implementada:**
- **Banco de Dados:** Migration Flyway `V8__cafe_manha_e_empresas_conveniadas.sql` criando a tabela `empresas_conveniadas` (pré-populada com `'Lima Transportes'` e `'CLC'`) e adicionando `cafe_manha_incluso`, `empresa_id`, `faturado_empresa`, `status_pagamento_empresa` (`NAO_APLICAVEL`, `PENDENTE`, `PAGO`) e `data_quitacao_empresa` em `hospedagens`.
- **Backend:**
  - Entidade `EmpresaConveniada`, enum `StatusPagamentoEmpresa`, `EmpresaConveniadaRepository`, `EmpresaConveniadaService` e `EmpresaConveniadaController` (`GET /api/empresas`, `POST`/`PUT /api/empresas` para `GERENTE`).
  - `HospedagemService` e DTOs atualizados para suportar `cafeManhaIncluso`, `faturadoEmpresa` e `empresaId`, mantendo recebimento imediato zerado no caixa da recepção quando faturada para empresa e bloqueando cobrança no check-out.
  - Endpoints de quitação `PATCH /api/hospedagens/{id}/quitar-empresa` e `PATCH /api/hospedagens/quitar-empresa-lote` com auditoria `QUITACAO_EMPRESA` em `historico_operacoes`.
  - `RelatorioEmpresaService` e `GET /api/relatorios/empresas` (acessível por `GERENTE` e `ATENDENTE`) com filtros de empresa, período e status e totais consolidados.
  - Testes automatizados em `PousadaFluxoOperacionalERelatorioTest` cobrindo café da manhã, vínculo com empresa, bloqueio de cobrança no check-out, relatório e quitação.
- **Frontend:**
  - `CheckinModal`, `CheckoutModal` e `QuartoCard` atualizados com checkbox de café da manhã, seletor de empresa conveniada, selo *"Café incluso"*, etiqueta *"Empresa: ..."* e alerta no check-out.
  - Nova aba **"Empresas"** (`EmpresasCobrancaPage`) com filtros por empresa/período/status, gerenciamento de empresas (`GERENTE`), resumo de valores a cobrar, quitação individual/em lote, cópia formatada para WhatsApp/E-mail e impressão/PDF (`@media print`).

**Critério de aceite:**
- [x] Check-in salva `cafe_manha_incluso` e exibe selo no card do quarto.
- [x] Check-in vinculado a empresa conveniada não entra no caixa do dia e exibe identificação no card e no check-out.
- [x] Relatório por empresa e período calcula totais e permite copiar resumo, imprimir/salvar PDF e marcar como pago.
- [x] Testes de backend (`mvn test`) e build do frontend (`npm run build`) passando.

---

### ✅ Item 8 — Perfil somente leitura `VISUALIZADOR` para painel compartilhado
**Status:** Implementado (2026-11-28)

**Problema:** Computadores compartilhados na recepção precisavam exibir o mapa de quartos em tempo real sem risco de alterações acidentais e sem expor dados financeiros ou históricos detalhados.

**Solução implementada:**
- **Banco de Dados:** Migration Flyway `V7__adicionar_perfil_visualizador.sql` atualizando a constraint `usuarios_perfil_check` para aceitar `GERENTE`, `ATENDENTE` e `VISUALIZADOR` (e seed do usuário `visualizador`).
- **Backend:**
  - `PerfilUsuario` atualizado com `VISUALIZADOR`.
  - `SecurityConfig`, `HospedagemController` e `UsuarioController` configurados para permitir apenas `GET /api/quartos` e `/api/auth/login` ao `VISUALIZADOR`, retornando `403 Forbidden` em todas as rotas de mutação (`POST`, `PUT`, `PATCH`, `DELETE`), histórico, reservas, relatórios e gestão de usuários.
  - `QuartoService.listarMapa` omite valores financeiros (`diariaPadrao`, `valorTotal`, `valorAntecipado`, `valorPagoCheckin`, `saldoAReceber` e `registradoPor`) quando o usuário autenticado é `VISUALIZADOR`.
  - `JwtService` gera token com expiração estendida de **7 dias** para o perfil `VISUALIZADOR`.
  - Testes automatizados em `PousadaFluxoOperacionalERelatorioTest` validando `200 OK` com omissão financeira no mapa e `403 Forbidden` nas mutações/rotas restritas.
- **Frontend:**
  - `PerfilUsuario` e `AuthContext` atualizados com `isVisualizador`.
  - `ModalMeuPerfil` atualizado com a opção `"VISUALIZADOR (Somente Leitura)"` na criação/edição de usuários.
  - `MapaOperacionalPage`, `QuartoCard`, `TopBar` e `App`: ocultam todos os botões de ação, menus administrativos/financeiros e valores monetários para `VISUALIZADOR`, exibem banner *"Modo Visualização — Atualização automática ativa a cada 30 segundos"* e executam polling silencioso a cada 30 segundos (pausado quando a aba não está visível).

**Critério de aceite:**
- [x] `VISUALIZADOR` faz login e visualiza o mapa de quartos sem controles de edição/ação ou valores financeiros.
- [x] Polling silencioso a cada 30 segundos mantendo o mapa atualizado.
- [x] Chamadas de escrita e consultas restritas retornam `403 Forbidden` no backend.
- [x] Testes de backend passando (`mvn test`) e build TypeScript limpo (`npm run build`).

---

### ✅ Item 7 — Confirmação, motivo obrigatório e auditoria no cancelamento de reservas
**Status:** Implementado (2026-11-23)

**Problema:** Clicar em "Cancelar" no card do quarto ou na lista de reservas disparava apenas um `window.confirm` genérico sem exigir justificativa, permitindo cancelamentos acidentais e sem rastreabilidade de quem cancelou e por qual motivo.

**Solução implementada:**
- **Backend:**
  - Adicionada migration Flyway `V6__add_motivo_cancelamento_to_hospedagens.sql` com coluna `motivo_cancelamento VARCHAR(500)`.
  - Criado DTO `CancelarReservaRequest` com validação `@NotBlank` e `@Size(max = 500)`.
  - Entidade `Hospedagem` atualizada com o campo `motivoCancelamento`.
  - `HospedagemController` e `HospedagemService` atualizados para receber o motivo obrigatório, salvar na reserva e registrar auditoria completa em `historico_operacoes` com tipo `CANCELAMENTO_RESERVA`, quarto, hóspede, motivo e usuário logado.
  - Testes automatizados cobrindo cancelamento com motivo válido, rejeição (400 Bad Request) sem motivo/em branco e verificação do registro em `historico_operacoes`.
- **Frontend:**
  - Criado componente `ModalCancelamentoReserva` (design mobile-first com bottom-sheet) exibindo dados da reserva (quarto, hóspede, datas previstas) e seleção rápida de motivos (*"Desistência do hóspede"*, *"No-show (não compareceu)"*, *"Erro de lançamento"*, *"Outro"* com campo de texto livre obrigatório).
  - Botão de confirmação destrutivo desabilitado até o preenchimento do motivo, com estado de loading e bloqueio contra duplo clique.
  - `client.ts` atualizado para enviar `{ motivo }` no corpo do endpoint `POST /api/hospedagens/{id}/cancelar`.
  - Integração no `MapaOperacionalPage`, fechando o modal, exibindo toast de sucesso e recarregando o mapa e reservas.

**Critério de aceite:**
- [x] Clicar em cancelar no card do quarto ou lista abre o modal de confirmação e não altera o banco antes da confirmação.
- [x] O motivo é obrigatório para habilitar o botão de confirmação.
- [x] Requisições sem motivo ou com motivo em branco são rejeitadas com 400 pelo backend.
- [x] Registro na tabela `historico_operacoes` gravado com o usuário autenticado, quarto, hóspede e motivo.
- [x] Testes de backend passando e build TypeScript do frontend limpo.

---

### ✅ Item 6 — Mensagem pronta para WhatsApp (cópia manual no frontend)
**Status:** Implementado (2026-11-23)

**Problema:** As notificações de WhatsApp já são formatadas no backend (check-in, check-out, reserva, cancelamento, estorno, manutenção, quarto disponível), mas só eram enviadas via webhook ou logadas no console. O operador no celular não tinha como copiar a mensagem para colar manualmente no WhatsApp da equipe.

**Solução implementada:**
- `FormatadorComprovanteWhatsApp` agora é o único ponto de formatação de texto.
- `HospedagemResponse` e `QuartoMapaDTO` recebem campo opcional `mensagemWhatsapp: String` retornado diretamente pelos services nas operações relevantes (check-in, checkout, estorno, reserva, cancelamento, alteração de status de quarto).
- Frontend: novo componente `WhatsAppMsgModal` (bottom sheet responsivo) com `<textarea>` editável, botão **"Copiar Mensagem"** (muda para "Copiado! ✓" por 2s), botão "Fechar" e suporte a `navigator.clipboard` com fallback `execCommand`.
- Ícone 💬 na `TopBar` permite reabrir a **última mensagem gerada** na sessão, caso o operador feche antes de colar.
- O campo `mensagemWhatsapp` é ignorado pelo frontend em operações que não o retornam (nulo/ausente).

**Critério de aceite:**
- [x] Após check-in, check-out, estorno, cancelamento e mudança de status de quarto, o modal abre automaticamente com a mensagem formatada.
- [x] O operador pode editar o texto antes de copiar.
- [x] "Copiar Mensagem" usa `navigator.clipboard`; fallback em mobile.
- [x] O ícone 💬 na TopBar reabre a última mensagem da sessão.
- [x] Sem quebra de testes existentes; build TypeScript limpo.

---

### ✅ Item 1 — Card do quarto exibindo a reserva mais próxima
**Status:** Implementado (2026-11-22)

**Problema:** Quando há múltiplas reservas para o mesmo quarto, o card pode exibir uma reserva futura distante em vez da mais próxima.

**Correção aplicada:**
- `QuartoService.buscarProximaReserva`: filtra apenas `dataCheckin.isAfter(hoje)` (reservas estritamente futuras) em vez de `dataCheckoutPrevista.isAfter(hoje)` para garantir ordenação ascendente por data de chegada.
- Na listagem do mapa, o mesmo critério foi alinhado para o bloco `else` (sem hospedagem ativa).

**Critério de aceite:**
- [x] Dado quarto com 3 reservas futuras, o card exibe sempre a de `dataCheckin` mais próxima.
- [x] Reservas cujo `dataCheckin` já passou (mas `dataCheckoutPrevista` ainda não) não aparecem como "próxima reserva".

---

### ✅ Item 2 — Reserva futura mesmo com quarto ocupado hoje
**Status:** Implementado (2026-11-22)

**Problema:** O botão "Reservar" só aparecia em quartos `DISPONIVEL`, impossibilitando agendar estadias futuras em quartos atualmente ocupados ou em limpeza.

**Correção aplicada:**
- Adicionado botão **"+ Nova Reserva"** global no topo da aba Mapa (visível a todos os perfis).
- `ReservaModal` agora aceita `quarto` opcional: quando aberto globalmente, exibe `<select>` de todos os quartos ativos para o usuário escolher.
- Backend `HospedagemService.registrarReserva`: bloqueio de status físico (`!= DISPONIVEL`) só se aplica para reservas de **hoje** (`dataCheckin <= hoje`) — reservas futuras são permitidas independentemente do status atual do quarto (a validação de conflito de datas já cobre sobreposições).

**Critério de aceite:**
- [x] Quarto `OCUPADO` hoje pode receber reserva futura sem erro de status.
- [x] Conflito de datas continua bloqueando reservas sobrepostas.
- [x] Usuário pode iniciar reserva pela barra superior sem precisar tocar num card específico.

---

## Prioridade Média

### ✅ Item 3 — Renovação de diária e edição pós-check-in / pós-check-out
**Status:** Implementado (2026-11-23)

**Problema:** Operações cotidianas exigem prorrogar estadias de hóspedes em quartos ativos (renovação de diárias com acréscimo financeiro) e corrigir dados cadastrais/valores pós-checkin ou pós-checkout com controle de perfil e auditoria.

**Solução implementada:**
- Endpoint `PATCH /api/hospedagens/{id}/renovar`:
  - Prorroga `quantidadeDiarias` e estende `dataCheckoutPrevista`.
  - Valida sobreposição com reservas futuras cadastradas no mesmo quarto, bloqueando com mensagem clara caso o quarto já esteja reservado para outro hóspede.
  - Recalcula `valorTotal`, aceita pagamento parcial ou total imediato (`valorPagoAgora`), ajusta saldo a receber.
  - Registra histórico de auditoria `RENOVACAO_DIARIA`.
  - Gera comprovante formatado de WhatsApp para a equipe (`🔁 *DIÁRIA RENOVADA*`).
- Endpoint `PUT /api/hospedagens/{id}`:
  - Permite corrigir nome do hóspede, quantidade de pessoas, valor total e valor pago no check-in com preenchimento obrigatório de `motivo`.
  - Hospedagens com status `FINALIZADA` têm edição restrita exclusivamente ao perfil `GERENTE`.
  - Hospedagens `CANCELADA` ou `ESTORNADA` são bloqueadas para edição.
  - Registra histórico de auditoria `EDICAO_HOSPEDAGEM` com os valores anteriores e os novos valores alterados.
- Frontend:
  - Botão **"Renovar"** no card do quarto ocupado com modal responsivo (`RenovarDiariaModal`), cálculo automático da nova data de checkout e do acréscimo financeiro sugerido pela diária do quarto.
  - Botão de edição rápida (ícone lápis) no card de hospedagem do quarto, abrindo `EditarHospedagemModal` com validação de permissão.
  - A renovação abre automaticamente o modal de WhatsApp com a mensagem pronta para envio.

**Critério de aceite:**
- [x] Renovação recalcula `dataCheckoutPrevista` e bloqueia se houver reserva conflitante.
- [x] Histórico registra responsável, data/hora e detalhes da alteração.
- [x] Apenas `GERENTE` pode editar hospedagens com status `FINALIZADA`.
- [x] Mensagem de WhatsApp gerada para a equipe pronta para cópia.
- [x] Suíte de testes unitários e de integração validando todos os cenários.

---

### ✅ Item 4 — Histórico de hospedagens
**Status:** Concluído (2026-11-23)

**Escopo:**
- Endpoint `GET /api/hospedagens?status=&quartoId=&nomeHospede=&dataInicio=&dataFim=&page=&size=` retornando `Page<HospedagemResponse>` (paginado).
- Status filtráveis: `ATIVA`, `FINALIZADA`, `ESTORNADA`, `RESERVADA`, `CANCELADA`.
- Frontend: nova aba "Histórico" na navegação inferior (visível a todos; filtro avançado por quarto para `GERENTE`).

**Critério de aceite:**
- [x] Listagem paginada com filtros combinados (status múltiplo/chips, nome do hóspede, intervalo de datas e quarto).
- [x] Ordem padrão: `dataCheckin DESC, id DESC`.
- [x] Retorno inclui `numeroQuarto`, `nomeHospede`, datas, valores e status.
- [x] Exportação de histórico para **Planilha CSV (Excel / Sheets)** via endpoint `GET /api/hospedagens/exportar/csv` com formatação brasileira e UTF-8 BOM.
- [x] Exportação de **Relatório PDF / Impressão** responsivo com resumo financeiro, filtros aplicados e formatação para folha A4.
- [x] Suíte de testes de integração com cobertura completa de paginação, filtros, ordenação e exportação CSV.

---

### ✅ Item 5 — Alteração de nome e senha de usuários
**Status:** Concluído (2026-11-23)

**Escopo:**
- Endpoint `PUT /api/usuarios/meu-perfil` (autenticado): altera `nome` e/ou `senha` do próprio usuário (exige `senhaAtual` para confirmar; nova senha mínimo 8 caracteres; salva com `BCryptPasswordEncoder`).
- Endpoints `GET /api/usuarios`, `POST /api/usuarios` e `PUT /api/usuarios/{id}` exclusivos para `GERENTE`: listar, criar e editar dados de qualquer usuário (sem exigir senha atual; ativação/inativação; redefinição de senha).
- Frontend: modal "Meu Perfil" acessível clicando no nome/usuário ou ícone da barra superior; para `GERENTE`, aba integrada "Gerenciar Equipe" para cadastro, edição e redefinição de senhas.
- Sem migration de schema (colunas já existentes: `nome`, `senha_hash`, `ativo`, `perfil`).

**Critério de aceite:**
- [x] Senha antiga incorreta retorna 400 com mensagem clara ("Senha atual incorreta.").
- [x] Nova senha é validada (mínimo 8 caracteres) e salva com BCrypt antes de persistir.
- [x] `GERENTE` pode redefinir senha de qualquer usuário sem informar a senha antiga.
- [x] `GERENTE` pode cadastrar novos usuários e ativar/inativar contas, com proteção contra auto-inativação.
- [x] Suíte de testes de integração cobrindo todos os fluxos de perfil, validação de senhas e permissões.

---

## Prioridade Baixa / Futuro

- **Notificações push (PWA)**: alertas de check-in pendente e quarto pronto.
- **Multi-tenancy**: suporte a mais de uma pousada no mesmo sistema.
- **Relatório de ocupação mensal em PDF**: exportação do relatório de vacância.
- **App nativo (React Native / Capacitor)**: empacotamento como app móvel para distribuição nas lojas.
