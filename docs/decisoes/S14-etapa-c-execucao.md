# S14 — Etapa C: experiência de execução do treino

Registro: 07/12/2026. Escopo aprovado pelo responsável como Etapa C da evolução pós-S11, preservando Room v3, DataStore, Backup v2, `PersistenceCoordinator` e os contratos funcionais das Sprints 1 a 13.

## Decisões aprovadas

1. **Reordenação fluida de exercícios (`SessionExerciseReorder.kt` e `SessionScreen.kt`):**
   - **Início imediato pela alça dedicada:** substituição de `detectDragGesturesAfterLongPress` por `detectVerticalDragGestures` restrito exclusivamente à alça de 48 dp (`exercise-drag-${exercise.id}`), preservando a rolagem normal da `LazyColumn` fora da alça e as ações alternativas no menu e no TalkBack (`CustomAccessibilityAction`).
   - **Autoscroll contínuo em Job único:** laço único sincronizado com `withFrameNanos` enquanto o arraste estiver ativo, com velocidade progressiva nas zonas de borda superior e inferior da viewport, manutenção do item sob o dedo durante o deslocamento (`dragOffsetY += consumed`), reavaliação contínua de trocas mesmo com o dedo imóvel na borda e cancelamento limpo em `endDrag`, `cancelDrag` e `dispose`.
   - **Estabilidade estrutural e histerese:** espaçamento vertical uniforme (`padding(vertical = LogGymSpacing.medium)`) com separador hairline desenhado via `drawBehind` (altura de layout zero) para eliminar o salto de altura ao cruzar o índice 0; âncora via `requestScrollToItem` em trocas envolvendo o índice 0; limiar centralizado com histerese para evitar oscilação entre exercícios de alturas diferentes.
   - **Feedback visual e háptico:** elevação animada, borda em Índigo Técnico e escala sutil no exercício arrastado; indicador discreto na posição de destino; atenuação (`alpha`) dos exercícios não arrastados; retorno háptico leve (`HapticFeedbackType.TextHandleMove`) ao iniciar e a cada troca efetiva; acomodação suave via `Animatable` com mola ao soltar, respeitando a escala de animações do sistema.
2. **Simplificação do cabeçalho e acessibilidade (`SessionScreen.kt`):**
   - Remoção da segunda linha do `TopAppBar` (`"${session.planName} · X/Y séries"`), mantendo apenas o nome do treino (`workoutName`) com `session.planName` intacto no domínio, nos snapshots e no histórico.
   - `LinearProgressIndicator` mantido visível e tornado acessível via `contentDescription` pluralizado (`R.plurals.session_progress_cd`), removendo `clearAndSetSemantics {}`.
3. **Resumo da sessão ao final da lista (`SessionMetrics.kt`, `SessionViewModel.kt`, `SessionScreen.kt`):**
   - `SessionMetrics` (domínio puro) calcula `completedSets`, `totalSets` e `totalVolumeKg` (Volume Load = `Σ carga × repetições`) exclusivamente sobre séries concluídas de exercícios `TrackingType.WEIGHT_REPS` com `weightKg` e `reps` não nulos, ignorando séries pendentes e exercícios `TrackingType.TIME`.
   - Preservação obrigatória de `null` vs `0`: retorna `null` (`"—"`) quando nenhuma série válida contribuiu e `0.0` (`"0 kg"`) quando houve contribuição válida com produto total zero.
   - `SessionViewModel` deriva `elapsedSeconds` em `tick()` a partir de `Duration.between(session.startedAt, clock.instant())` usando o `Clock` injetado, com formatação `mm:ss` abaixo de 1 hora e `H:mm:ss` a partir de 1 hora.
   - `SessionSummaryCard` exibido como último item da `LazyColumn`, com adaptação para 360 dp e fontes ampliadas, algarismos tabulares (`tnum`) e `contentPadding` inferior adequado para nunca ser encoberto pelo `RestCard` flutuante.

## Limites preservados

Sem notificações ou alarme em segundo plano para descanso (Etapa D), sem novas permissões Android, sem migração de Room (v3), sem alteração de Backup (v2), DataStore ou `PersistenceCoordinator`.
