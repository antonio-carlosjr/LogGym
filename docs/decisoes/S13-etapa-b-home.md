# S13 — Etapa B: reformulação da tela inicial

Registro: 06/12/2026. Escopo aprovado pelo responsável como Etapa B da evolução pós-S11, preservando Room v3, DataStore, Backup v2 e os contratos das Sprints 1 a 12.

## Decisões aprovadas

1. **Cards de treino na `HomeScreen`:**
   - Exibição destacada do nome da divisão, resumo quantitativo (`exercícios · séries`) e lista estruturada dos exercícios ordenados por `position`, com apresentação compacta da prescrição via `ExerciseTarget.summary()` (`3 × 8–12`, `4 × 10`, `3 × 60 s`), sem chips individuais por série.
   - Em divisões com mais de 5 exercícios, os primeiros 5 ficam visíveis por padrão com botão expansível (`Ver mais N exercícios` / `Mostrar menos`) para evitar cartões excessivamente altos.
   - Rodapé do card com o atalho de edição (ícone de lápis com alvo ≥ 48 dp) imediatamente à esquerda do botão principal (`Iniciar` ou `Retomar`).
   - Identidade A5 / Índigo Técnico preservada nos temas claro e escuro, com adaptação para telas de 360 dp e fontes ampliadas.
2. **Atalho de edição focado (`PlanEditorRoute` / `PlanEditorScreen`):**
   - `PlanEditorRoute(val planId: Long, val focusWorkoutId: Long? = null)` estende a rota de forma retrocompatível.
   - Ao abrir pelo lápis na Home, `PlanEditorScreen` rola automaticamente até a divisão correspondente (`focusWorkoutId`) e aplica destaque visual sutil e temporário em Índigo Técnico.
   - Voltar retorna diretamente à tela inicial, mantendo intactos o rascunho ativo e os snapshots históricos (RF-61, RF-62, RF-127).
3. **Treino em andamento (`DraftCard`) e `sourceWorkoutId`:**
   - `Session` passa a expor `sourceWorkoutId: Long? = null` mapeado diretamente da coluna `source_workout_id` já existente em `SessionEntity`, sem alteração de esquema Room nem migração.
   - `DraftCard` exibe seção destacada com nome da divisão em andamento, lista resumida (e expansível acima de 4 itens) dos exercícios com progresso por exercício, progresso geral (`concluídas/total`), barra de progresso, ação de descarte com confirmação explícita (RF-104) e botão principal `Retomar`.
   - No `DraftCard`, exercícios em que todas as séries da sessão estejam concluídas (`SessionExercise.isCompleted`, aplicável a repetições/carga e tempo) recebem destaque discreto com ícone de check e cor semântica de sucesso (`lg_light_success` / `lg_dark_success`, contraste >= 4,5:1 sobre `primaryContainer` e `surface`), enquanto exercícios não iniciados ou parciais permanecem visualmente neutros.
   - Na lista do plano ativo, a divisão correspondente ao rascunho (`sourceWorkoutId == workout.id`) recebe indicação visual `Em andamento` e ação `Retomar`; as demais divisões mantêm `Iniciar` desabilitado enquanto existir rascunho ativo (RF-63, RF-64).

## Limites preservados

Sem migração de Room (v3), sem alteração de Backup (v2), sem alterações em DataStore ou `PersistenceCoordinator`, sem recursos extras (compartilhamento, feed, streak, treino livre) e sem alterações pertencentes às Etapas C ou D.
