# S12 — Etapa A: feedback visual da navbar e reorganização das abas

Registro: 06/12/2026. Escopo aprovado pelo responsável como Etapa A da evolução pós-S11, preservando Room v3, DataStore, Backup v2 e os contratos das Sprints 1 a 11.

## Decisões aprovadas

1. **Feedback visual da barra inferior (`RootNavigationBar`):**
   - Remoção do preenchimento retangular que ocupava toda a célula ao pressionar uma aba (`indication = null` na `Column`, mantendo o alvo clicável ≥ 72 dp).
   - Feedback pressionado e ripple confinados à pílula arredondada (`56 × 32 dp`, `CircleShape`) em torno do ícone, com tonalidade Índigo Técnico (`primary`) nos temas claro (`#505F8C`) e escuro (`#AAB7EB`), preservando contraste, seleção derivada da rota e foco por teclado.
2. **Cinco abas raiz (`TopLevelDestination`):**
   - Nova ordem fixa: **Início**, **Planos**, **Estatísticas**, **Histórico**, **Ajustes**.
   - Substituição da antiga raiz `ExerciseLibraryRoute` por `StatisticsRoute`, mantendo `clearRootStacks()` atualizado para invalidação de pilhas na troca de geração de backup.
3. **Consolidação Planos | Exercícios (Opção A):**
   - Sub-abas internas `Planos` e `Exercícios` (`PrimaryTabRow`) dentro da raiz `PlansRoute`, com `Scaffold` único (sem `Scaffold` aninhado) e FAB contextual (`Novo plano` / `Novo exercício`).
   - `PlansViewModel` e `ExerciseLibraryViewModel` permanecem independentes no escopo da entrada `PlansRoute`; busca (`library-query`), filtro por grupo (`library-group`) e `LazyListState` de ambas as listas são preservados ao alternar sub-abas, trocar de aba raiz, abrir/retornar de `ExerciseCreateRoute` e recriar a Activity. O atalho explícito "Ir para planos" na tela inicial (`openPlansSignal`) direciona à sub-aba `Planos` sem limpar o estado preservado da biblioteca.
   - `RootNavigationLock` unificado bloqueia apenas quando há operação `busy`, diálogo aberto ou erro operacional visível na sub-aba ativa, descartando erro já encerrado ao trocar de sub-aba para evitar travamento permanente por erro oculto.
4. **Aba dedicada de Estatísticas e Histórico focado na linha do tempo:**
   - `StatisticsScreen` e `StatisticsViewModel` assumem o resumo geral somente leitura da Sprint 10 (`RF-169`, reutilizando `HistoryStatistics.overview` e `HistorySummary`), com estados de carregamento, erro recuperável e ausência de treinos.
   - `HistoryScreen` passa a exibir exclusivamente a lista cronológica de sessões concluídas e o acesso ao detalhe somente leitura. O resumo individual por exercício no painel da sessão (`RF-170`) permanece inalterado.
   - Métricas adicionais (volume acumulado, distribuição muscular etc.) permanecem fora desta etapa.

## Limites preservados

Sem migração de Room (v3), sem alteração de Backup (v2), sem alterações em DataStore ou `PersistenceCoordinator`, e sem alterações pertencentes às Etapas B, C ou D.
