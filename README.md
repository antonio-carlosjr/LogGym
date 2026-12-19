# LogGym

[![Android CI](https://github.com/antonio-carlosjr/LogGym/actions/workflows/android.yml/badge.svg)](https://github.com/antonio-carlosjr/LogGym/actions/workflows/android.yml)

Aplicativo Android para registrar treinos de musculação. Funciona **localmente**, com **um único usuário** e **offline-first**: não tem login, backend nem sincronização.

A especificação funcional de referência (RF-01 a RF-148) está em [`especifica_o_funcional_loggym.md`](especifica_o_funcional_loggym.md); evoluções posteriores (Sprints 4 a 14) estão documentadas em [`docs/decisoes/`](docs/decisoes/) e [`docs/SPRINTS.md`](docs/SPRINTS.md). Os comentários do código citam os RFs e contratos aplicáveis.

---

## Stack

| Camada | Tecnologia |
| :--- | :--- |
| Linguagem | Kotlin 2.4 (integrado ao AGP 9) |
| Build | Gradle 9.8 (wrapper) + Android Gradle Plugin 9 |
| UI | Jetpack Compose + Material 3 (identidade visual A5 / Índigo Técnico) |
| Navegação | Navigation Compose com rotas tipadas (`kotlinx.serialization`) e 5 abas raiz |
| Persistência | Room 2.8 (SQLite, esquema **v4** exportado em `app/schemas/`) |
| Preferências e estado local | DataStore Preferences (onboarding, preferências do app e cronômetro de rascunho `draft_session_timer`) |
| Backup | Formato `.loggym` público **v3** (importa v2) via SAF (sem criptografia, com SHA-256 e `PersistenceCoordinator`) |
| Injeção de dependência | Hilt (KSP) |
| Assincronismo | Coroutines + Flow |
| Testes | JUnit 4, Robolectric, Compose UI Test e testes instrumentados |

`minSdk 26` (Android 8.0), para usar `java.time` sem desugaring. `compileSdk`/`targetSdk 37`.

---

## Como abrir e executar

**Pré-requisitos:** JDK 17 ou superior (testado com o 21) e Android SDK com a platform 37. O Android Studio já traz os dois.

1. Abra a pasta do projeto no **Android Studio**.
2. Aguarde o *Gradle Sync*. O wrapper baixa o Gradle 9.8.0 e confere o checksum.
3. Execute a configuração `app` em um emulador ou dispositivo.

Pela linha de comando, crie um `local.properties` (não versionado) com o caminho do SDK, por exemplo `sdk.dir=C:/Users/<você>/AppData/Local/Android/Sdk`. Depois rode:

```bash
./gradlew assembleDebug testDebugUnitTest lintDebug
```

Os testes de ponta a ponta no dispositivo precisam de um emulador ou aparelho conectado:

```bash
./gradlew connectedDebugAndroidTest
```

O build usa *configuration cache* e *build cache* (`gradle.properties`), então as execuções seguintes levam poucos segundos.

---

## Estrutura de pastas

```text
app/src/main/java/com/loggym/
├── LogGymApplication.kt        # @HiltAndroidApp
├── MainActivity.kt             # Host Compose
│
├── domain/                     # Regras de negócio puras, sem Android
│   ├── model/                  # Exercise, Plan, Workout, WorkoutExercise, Session, ...
│   ├── logic/                  # SetPrefill, RestTimer, HistoryStatistics, SessionMetrics, InputRules
│   ├── backup/                 # Contratos de backup v2 e PersistenceCoordinator
│   └── repository/             # Interfaces (contratos) dos repositórios e DraftTimerStore
│
├── data/                       # Implementação de persistência e backup
│   ├── local/
│   │   ├── entity/             # Tabelas Room (v3, incluindo journal de restauração)
│   │   ├── relation/           # POJOs @Relation (plano → divisões → exercícios, sessão → séries)
│   │   ├── dao/                # ExerciseDao, PlanDao, SessionDao, BackupDao
│   │   ├── LogGymDatabase.kt
│   │   ├── Converters.kt       # Instant ⇄ epoch millis
│   │   └── NativeExerciseSeedCallback.kt   # Carga inicial (RF-01/RF-02)
│   ├── seed/                   # 60 exercícios nativos e 4 templates de plano
│   ├── mapper/                 # Entity → modelo de domínio
│   ├── preferences/            # DataStore (onboarding, preferências, draft_session_timer)
│   ├── backup/                 # BackupEngine, serialização v2, validação e rollback
│   └── repository/             # Implementações com transações Room
│
├── di/                         # Módulos Hilt (banco, DAOs, Clock, repositórios, backup)
│
└── ui/
    ├── LogGymApp.kt            # Host de navegação raiz (5 abas + fluxos internos + recuperação)
    ├── navigation/             # Rotas tipadas, TopLevelDestination e NavHost
    ├── theme/                  # Identidade A5 / Índigo Técnico (claro e escuro)
    ├── components/             # Componentes compartilhados (estados, marca, cartões)
    ├── onboarding/             # Primeiro acesso e seleção de template
    ├── home/                   # Home com WorkoutCard, DraftCard e atalho de edição focado
    ├── plans/                  # Raiz Planos com sub-abas Planos | Exercícios e PlanEditorScreen
    ├── exercises/              # Biblioteca e cadastro/edição de exercícios
    ├── session/                # Execução em blocos, SetEditorSheet, reordenação, RestCard e resumo
    ├── statistics/             # Aba Estatísticas (HistorySummary)
    ├── history/                # Calendário mensal, detalhe com edição e ExerciseHistorySheet
    ├── settings/               # Aparência, comportamento do treino e BackupSection
    └── util/                   # Formatadores centralizados de data, tempo, descanso e carga
```

---

## Arquitetura

O app usa camadas no estilo *Clean Architecture* simplificado, com MVVM na apresentação:

```text
UI (Compose)  →  ViewModel  →  Repository (interface, domain)  →  RepositoryImpl (data)  →  DAO  →  Room/SQLite
                                         ↑
                             domain/logic (regras puras e testáveis)
```

- **`domain`** não depende de Android nem de Room. Contém os modelos, as interfaces dos repositórios, `PersistenceCoordinator` e as regras puras (pré-preenchimento, cronômetro de descanso, estatísticas do histórico, `SessionMetrics` / `Volume Load` e validação de metas).
- **`data`** implementa os repositórios, o motor de backup v2 e os stores em DataStore. Toda operação que altera mais de uma tabela roda em `database.withTransaction { }`.
- **`ui`** observa `Flow`s expostos pelos ViewModels como `StateFlow` e nunca acessa DAOs ou DataStore diretamente.
- Um `java.time.Clock` é injetado nos repositórios e ViewModels, tornando determinísticos os testes de horário, descanso, estatísticas e cronômetro.

### A regra mais importante: três conceitos separados (seção 19)

| Conceito | Entidade | Papel |
| :--- | :--- | :--- |
| `Exercise` | `exercises` | Definição reutilizável do movimento (nativo ou personalizado). |
| `WorkoutExercise` | `workout_exercises` | Prescrição do exercício **em uma divisão**: séries, repetições (fixas ou faixa) ou tempo, descanso. |
| `SessionExercise` | `session_exercises` + `session_sets` | **Snapshot** da prescrição junto com a execução real. |

### Modelo de dados

```text
plans ─1:N─ workouts ─1:N─ workout_exercises ─N:1─ exercises
  (CASCADE)            (CASCADE)                 (CASCADE: RF-21)

sessions ─1:N─ session_exercises ─1:N─ session_sets
         (CASCADE)                (CASCADE)
   │                     │
   └ source_plan_id,     └ exercise_id  → referências fracas, SEM chave estrangeira
     source_workout_id
```

Decisões que decorrem da especificação:

- **Isolamento temporal (RF-61, RF-62, RF-123 a RF-129).** Quando a sessão começa, nome do plano, nome da divisão, nome do exercício, grupo muscular, séries, repetições/tempo e descanso são **copiados** para `sessions`/`session_exercises`. As sessões não têm chave estrangeira para planos ou exercícios, então renomear, alterar ou excluir esses registros não mexe no histórico.
- **Identidade para pré-preenchimento e histórico individual (RF-68, RF-170).** `session_exercises.exercise_id` guarda o id original sem FK. A consulta do "último treino" e do histórico individual usa essa identidade (e o `trackingType`) em vez do nome, continuando funcional mesmo após renomear ou excluir o exercício.
- **Rascunho e sessão concluída na mesma tabela (RF-96, RF-115).** `sessions.status` vale `DRAFT` ou `COMPLETED`. Finalizar é uma transação que apaga as séries não marcadas (RF-81), remove exercícios sem séries e muda o status. Assim o treino não se perde nem aparece duplicado entre rascunho e histórico. Descartar apaga o rascunho (RF-105).
- **Um único rascunho (RF-63, RF-64).** `startSession` verifica, dentro da transação, se já existe um `DRAFT`.
- **Somente leitura depois de concluída (RF-128).** As queries que alteram séries filtram por sessões `DRAFT`.
- **Plano ativo único (RF-28, RF-29).** `setActivePlan` desativa todos e ativa um, na mesma transação.
- **Templates (RF-37, RF-38).** Os templates ficam em código (`data/seed/PlanTemplates.kt`) e referenciam os exercícios nativos por uma `native_key` estável. Selecionar um template cria cópias locais comuns, que o usuário pode editar livremente.
- **Carga inicial (RF-01, RF-02).** `RoomDatabase.Callback.onCreate` roda só quando o banco é criado. O `INSERT OR IGNORE` sobre o índice único de `native_key` impede duplicatas.
- **DataStore dedicado (`draft_session_timer`).** O tempo acumulado da sessão em andamento é mantido em `Preferences DataStore` próprio, sem migração do Room (v3) e sem alterar `started_at`, o histórico ou o formato Backup v2. Pausa somente ao sair da rota de execução dentro do app; continua contando em segundo plano e com tela bloqueada.

### Cronômetro de descanso (seção 10)

O cronômetro não usa `ForegroundService`. Ao marcar uma série, o repositório grava `rest_started_at` e `rest_ends_at` na sessão, e a UI calcula `restante = rest_ends_at − agora` com `RestTimer.remaining()`. Desse jeito o tempo continua correndo com o app em segundo plano, resiste à recomposição e à morte do processo, e aparece como concluído se o horário final já passou (RF-93 a RF-95). Existe no máximo um cronômetro por sessão, e ele reinicia a cada série concluída (RF-90, RF-91).

### Pré-preenchimento das séries (seção 8)

`SessionDao.getLastCompletedSets` busca as séries executadas na sessão `COMPLETED` mais recente que contém o exercício. `SetPrefill.build` associa essas séries pela posição: as que faltam ficam vazias e as que sobram são ignoradas (RF-69 a RF-72).

---

## Estado atual

| Etapa / Sprint | Entrega principal | Referência |
| :--- | :--- | :--- |
| Sprint 1 | Fundação, CI, 60 exercícios nativos, 4 templates, planos e editor | [SPRINTS](docs/SPRINTS.md) |
| Sprint 2 | Execução (carga/reps e tempo manual), descanso, rascunho e recuperação | [S2-IMPLEMENTACAO](docs/S2-IMPLEMENTACAO.md) |
| Sprint 3 | Histórico somente leitura, isolamento temporal, acessibilidade e polimento (PR #12) | [S3-IMPLEMENTACAO](docs/S3-IMPLEMENTACAO.md) |
| Sprint 4 | Prescrição fixa/faixa, descanso 0–600 s (±15), cadastro contextual, borracha e configurações (PR #13) | [S4-IMPLEMENTACAO](docs/S4-IMPLEMENTACAO.md) |
| Sprint 5 | Backup e restauração via SAF com `PersistenceCoordinator` e rollback Room v3 (PR #14) | [S5-IMPLEMENTACAO](docs/S5-IMPLEMENTACAO.md) |
| Sprint 6 | Histórico individual paginado sobre a execução, conclusão automática opcional e Backup v2 (PR #15) | [S6-IMPLEMENTACAO](docs/S6-IMPLEMENTACAO.md) |
| Sprint 7 | Navegação inferior em 5 abas, preservação de estado/gerações e microinterações (PR #16) | [S7-IMPLEMENTACAO](docs/S7-IMPLEMENTACAO.md) |
| Sprint 8 | Identidade visual A5 / Índigo Técnico, paleta fixa claro/escuro e launcher adaptativo (PR #17) | [S8-IMPLEMENTACAO](docs/S8-IMPLEMENTACAO.md) |
| Sprint 9 | Refinamento de UX e limpeza textual (PR #18) | [S9-ux](docs/decisoes/S9-ux.md) |
| Sprint 10 | Estatísticas básicas (`RF-169`, `RF-170`) somente leitura (PRs #19, #20) | [S10-estatisticas](docs/decisoes/S10-estatisticas.md) |
| Sprint 11 | Execução em blocos de série, `SetEditorSheet`, `RestCard` flutuante e long press (PRs #21, #22) | [S11-execucao-em-blocos](docs/decisoes/S11-execucao-em-blocos.md) |
| Sprint 12 (Etapa A) | 5 abas (`Início`, `Planos`, `Estatísticas`, `Histórico`, `Ajustes`), sub-abas `Planos \| Exercícios`, feedback na pílula da navbar (PR #23) | [S12-etapa-a](docs/decisoes/S12-etapa-a-navegacao-estatisticas.md) |
| Sprint 13 (Etapa B) | Reformulação da Home (`WorkoutCard`, `DraftCard` com exercícios concluídos e edição focada `focusWorkoutId`) (PR #24) | [S13-etapa-b](docs/decisoes/S13-etapa-b-home.md) |
| Sprint 14 (Etapa C) | Reordenação fluida pela alça com autoscroll, cabeçalho simplificado, `SessionSummaryCard` (`Volume Load`) e `draft_session_timer` (PR #25) | [S14-etapa-c](docs/decisoes/S14-etapa-c-execucao.md) |
| Sprint 15 | Histórico com calendário mensal, lista compacta, registro parcial, edição e exclusão de treinos; frequência nas Estatísticas (Room v4, Backup v3) | [S15-historico](docs/decisoes/S15-historico.md) |
| Sprint 16 | Reordenação estável no treino, cronômetro de séries de tempo (m:ss, carga opcional), exercícios unilaterais com volume por lado, comemoração ao concluir o treino e cor por divisão (Room v5, Backup v4) | [S16-treino-tempo-unilateral](docs/decisoes/S16-treino-tempo-unilateral.md) |
| Release assinado | Configuração externa pronta; chave definitiva/custódia, TalkBack abrangente e aceite coletivo pendentes | [RELEASE](docs/RELEASE.md) |

O histórico detalhado de planejamento e decisões está em [`docs/SPRINTS.md`](docs/SPRINTS.md) e [`docs/TAREFAS.md`](docs/TAREFAS.md). Para demonstração ponta a ponta, consulte [`docs/DEMONSTRACAO.md`](docs/DEMONSTRACAO.md) e o arquivo de dados em [`docs/demo/README.md`](docs/demo/README.md).

## Escopo posterior e limites conhecidos

- **Fora do escopo implementado:** notificações/alarme de descanso com o app fechado (Etapa D ainda não iniciada), distância (RF-136 parcial), fotos dos exercícios nativos, alternância kg/lb, sincronização/nuvem, criptografia de backup e publicação de release.
- **Persistência e recuperação:** o banco está na versão **3** (migrações 1→2→3 preservam planos, rascunhos e histórico; v3 acrescenta apenas o journal de restauração) e o formato de backup público é **v2** (arquivos `.loggym` legíveis, sem criptografia). A sessão usa debounce de 500 ms: morte antes do commit pode perder a última digitação. A exportação salva buffers válidos antes da captura. Consulte o [roteiro de recuperação](docs/reunioes/S2-06-recuperacao.md) e o [protocolo de backup](docs/decisoes/S5-backup.md).

---

## Histórico de entregas e registros por sprint

### Sprint 3 — Histórico, robustez e entrega (PR #12)

O histórico apresenta apenas sessões concluídas; desde a S15 o detalhe permite editar horários e séries, marcar parcial e excluir, com suporte a séries de carga/repetições e tempo manual. Valores ausentes são distintos de zero. Consulte a [matriz RF → código/teste](docs/RASTREABILIDADE.md), o [roteiro de homologação](docs/HOMOLOGACAO-S3.md), a [preparação de assinatura](docs/RELEASE.md) e a [demonstração](docs/DEMONSTRACAO.md). O responsável aprovou individualmente as correções finais no emulador em 24/10/2026 e autorizou o [PR #12](https://github.com/antonio-carlosjr/LogGym/pull/12). A [política vigente](docs/TAREFAS.md#aprovação-e-integração-de-pull-requests) exige revisão técnica, homologação do responsável, CI verde e autorização explícita para push, PR e merge.

### Sprint 4 — Prescrição, cadastro contextual, limpeza e configurações (PR #13)

Prescrição fixa/faixa, descanso manual inteiro de 0 a 600 s com ±15, cadastro contextual, borracha por exercício e configurações persistentes de tema/pré-preenchimento. Consulte [implementação e testes](docs/S4-IMPLEMENTACAO.md) e [homologação](docs/HOMOLOGACAO-S4.md). Homologada individualmente pelo responsável em 25/10/2026 e integrada pelo [PR #13](https://github.com/antonio-carlosjr/LogGym/pull/13).

### Sprint 5 — Backup e restauração (PR #14)

Ajustes → Backup e restauração permite exportar completo (incluindo histórico e rascunho) ou sem histórico (nenhuma sessão), e importar por substituição integral após validação/resumo/confirmação. Arquivos `.loggym` são legíveis, **sem criptografia**; SHA-256 detecta corrupção. Limites: 64 MiB/arquivo, 1 MiB/registro, 500 mil registros. Veja [implementação/testes](docs/S5-IMPLEMENTACAO.md), [decisão técnica](docs/decisoes/S5-backup.md), [homologação individual](docs/HOMOLOGACAO-S5.md) e [AGENTS](AGENTS.md). Integrada pelo PR #14 (`35370e2`), com homologação individual do responsável.

### Sprint 6 — Histórico individual e conclusão automática opcional (PR #15)

Histórico paginado por identidade/tipo sobre a execução (`ExerciseHistorySheet`) e conclusão automática opcional (desativada por padrão). O backup público passou a **v2** (arquivos v1 deixam de ser importáveis com mensagem de incompatibilidade; Room permanece v3). Consulte [implementação/resultados](docs/S6-IMPLEMENTACAO.md), [contratos](docs/decisoes/S6-execucao.md) e [homologação individual](docs/HOMOLOGACAO-S6.md).

### Sprint 7 — Navegação inferior e usabilidade (PR #16)

Cinco abas raiz com preservação de estado e descarte de pilhas/ViewModels na troca de geração de backup, microinterações respeitando a escala do sistema. Consulte [contratos](docs/decisoes/S7-usabilidade.md), [implementação/resultados](docs/S7-IMPLEMENTACAO.md) e [homologação](docs/HOMOLOGACAO-S7.md). Integrada pelo [PR #16](https://github.com/antonio-carlosjr/LogGym/pull/16) (`01268ba`).

### Sprint 8 — Identidade A5 e consistência visual (PR #17)

Identidade A5 / Índigo Técnico, paleta fixa (Sistema/Claro/Escuro), launcher adaptativo com camada monocromática Android 13+, símbolo na Home e logotipo no onboarding. Consulte [decisão](docs/decisoes/S8-identidade-a5.md), [resultados e evidências](docs/S8-IMPLEMENTACAO.md) e [roteiro de homologação](docs/HOMOLOGACAO-S8.md). Integrada pelo PR #17 (`75ac437`).

### Sprints 9 a 11 — Refinamento de UX, estatísticas básicas e execução em blocos (PRs #18 a #22)

- **Sprint 9 (PR #18):** refinamentos de UX, limpeza textual e hierarquia das telas ([S9-ux](docs/decisoes/S9-ux.md)).
- **Sprint 10 (PRs #19, #20):** estatísticas básicas somente leitura (`RF-169` resumo geral e `RF-170` resumo por exercício no painel individual) ([S10-estatisticas](docs/decisoes/S10-estatisticas.md), [roteiro](docs/HOMOLOGACAO-S10.md)).
- **Sprint 11 (PRs #21, #22):** execução do treino em blocos de série tocáveis (`SetTile`), folha inferior `SetEditorSheet` com atalhos ±, `RestCard` flutuante, long press e reordenação de exercícios ([S11-execucao-em-blocos](docs/decisoes/S11-execucao-em-blocos.md)).

### Sprints 12 a 14 — Etapas A, B e C (PRs #23 a #25)

- **Sprint 12 — Etapa A (PR #23):** feedback visual confinado à pílula da barra inferior, 5 abas fixas (`Início`, `Planos`, `Estatísticas`, `Histórico`, `Ajustes`), consolidação `Planos | Exercícios` em sub-abas com preservação independente de busca/filtros/rolagem, e migração do resumo geral (`RF-169`) para a aba `Estatísticas` ([S12](docs/decisoes/S12-etapa-a-navegacao-estatisticas.md)).
- **Sprint 13 — Etapa B (PR #24):** reformulação da `HomeScreen` com `WorkoutCard` estruturado/expansível, atalho de edição focado (`PlanEditorRoute.focusWorkoutId`) e `DraftCard` com progresso geral, barra de progresso, exercícios concluídos em destaque semântico e badge `Em andamento` na divisão correspondente ([S13](docs/decisoes/S13-etapa-b-home.md)).
- **Sprint 14 — Etapa C (PR #25):** reordenação fluida imediata pela alça com autoscroll contínuo em `Job` único, cabeçalho simplificado com barra de progresso acessível, `SessionSummaryCard` ao final da lista com `Volume Load` (distinguindo `null` de `0 kg`), e cronômetro ativo em DataStore dedicado (`draft_session_timer`) que pausa apenas ao sair da execução para outra tela do app e continua em segundo plano ou com tela bloqueada ([S14](docs/decisoes/S14-etapa-c-execucao.md)).
