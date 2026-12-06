# Comportamento da Resolução e do Flutuante

Regras oficiais de comportamento do **Zayon Space** (Game Space).

## Resumo

- A **resolução** só funciona enquanto o usuário estiver **dentro do app/jogo**.
- Ao sair do app, a resolução **volta automaticamente** para a resolução anterior do sistema.
- O **botão flutuante** só funciona dentro do app. Ao sair, ele **fecha automaticamente**.
- O app **não identifica mais nenhum jogo** de forma automática.
- Só ativa (resolução + flutuante) se o usuário **entrar pelo Game Space do Zayon**.
- A resolução configurada **fica salva** e é reaplicada toda vez que o usuário entrar no app pelo Game Space.

## Regras detalhadas

### 1. Resolução (Session-only)

- A alteração de resolução (width / height / DPI) **só é aplicada** enquanto o processo do jogo/app estiver em primeiro plano e tiver sido lançado pelo Game Space.
- Quando o usuário:
  - pressiona Home,
  - muda para outro app,
  - ou fecha o jogo,
  
  a resolução deve ser **restaurada imediatamente** para o valor anterior (o que estava ativo antes de entrar pelo Game Space).
- A resolução escolhida pelo usuário deve ser **persistida por perfil/jogo** (SavedResolutionState / GameProfile) para que, na próxima entrada via Game Space, seja reaplicada automaticamente.

### 2. Botão Flutuante (Overlay)

- O flutuante (ZayonFloatingService / painéis de resolução, HUD, etc.) **só deve aparecer** quando o jogo/app foi iniciado pelo Game Space do Zayon.
- Ao detectar que o usuário saiu do contexto do jogo (app não está mais em foreground ou não é mais o app ativo do perfil):
  - o overlay deve ser **removido/fechado**;
  - não deve continuar rodando em background de forma visível.
- O flutuante **não deve** ser ativado se o usuário abrir o jogo diretamente pelo launcher (fora do Game Space).

### 3. Detecção de jogos

- **Não** identificar / auto-detectar jogos de forma proativa.
- A ativação dos recursos (resolução + flutuante) ocorre **somente** quando o usuário inicia o app através do Game Space do Zayon.

### 4. Persistência

- Toda vez que o usuário entrar no app **pelo Game Space**, a última resolução salva para aquele perfil deve ser reaplicada.
- A restauração da resolução original do sistema deve acontecer de forma confiável ao sair (idealmente também em casos de force-stop / crash se possível).

## Objetivo de UX

O usuário deve sentir que:

1. Entrou pelo Zayon Game Space → resolução muda + flutuante aparece.
2. Saiu do jogo → tudo volta ao normal (resolução + flutuante some).
3. Voltou a entrar pelo Game Space → a mesma resolução salva é aplicada de novo.

Nada deve “vazar” para fora do contexto do Game Space.

---

*Documento criado a partir da especificação do usuário em 06/12/2026.*
