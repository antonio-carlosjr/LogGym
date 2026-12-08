# Roteiro de Demonstração — LogGym

Este roteiro cobre o estado atual do aplicativo (Sprints 1 a 14) em modo totalmente **offline**. A existência deste roteiro não comprova ensaio prévio, homologação coletiva nem entrega de APK assinado definitivo.

## Preparação

1. Instale o build atual em um aparelho ou emulador (Android 8.0+ / API 26+) e mantenha o dispositivo offline.
2. **Opcional — dados prontos para apresentação:** para exibir histórico e estatísticas já populados, envie [`docs/demo/loggym-demo-historico.loggym`](demo/loggym-demo-historico.loggym) para o dispositivo e importe via **Ajustes → Backup e restauração → Importar backup** (instruções de importação e regeneração de datas em [`docs/demo/README.md`](demo/README.md)).
3. **Opcional — teste de recuperação de processo:** tenha o `adb` pronto com o serial do dispositivo para demonstrar sobrevivência a `am kill`.
4. Ensaie antes da apresentação e confira se o tema do aparelho/app (claro ou escuro) está adequado ao projetor.

## Sequência sugerida — 8 a 10 minutos

### 1. Primeiro acesso, identidade e navegação principal
- Em instalação limpa, mostrar o **Onboarding** (logotipo A5, aviso de saúde e escolha de um plano pronto ou criação posterior).
- Apresentar a barra inferior com as cinco abas raiz: **Início**, **Planos**, **Estatísticas**, **Histórico** e **Ajustes**, destacando o feedback visual contido na pílula ao tocar.

### 2. Planos e Biblioteca de exercícios (`Planos | Exercícios`)
- Abrir a aba **Planos** e alternar entre as sub-abas **Planos** e **Exercícios**.
- Na sub-aba **Exercícios**, filtrar por busca/grupo muscular, abrir um exercício nativo (sem edição/exclusão, com observação pessoal) e mostrar que busca e filtro permanecem preservados ao alternar sub-abas.
- Abrir um plano no editor (**PlanEditorScreen**) e mostrar prescrições distintas: carga/repetições (fixas ou faixa), exercício por tempo manual (segundos) e descanso configurável (0 a 600 s com atalhos ±15 s).

### 3. Tela inicial reformulada (`Início`)
- Retornar à aba **Início** e exibir os **WorkoutCards** do plano ativo: resumo quantitativo (`exercícios · séries`), lista resumida com botão expansível quando há mais de 5 exercícios e botão **Iniciar**.
- Tocar no ícone de edição (**lápis**) de uma divisão para abrir o editor já rolado e destacado naquela divisão; voltar para a Home.

### 4. Execução do treino, blocos de série, reordenação e descanso
- Iniciar uma divisão mista (exercício de carga/repetições + exercício por tempo).
- Mostrar o cabeçalho simplificado (apenas o nome da divisão) e a barra de progresso.
- Concluir uma série prevista com um toque no bloco (`SetTile`) e editar outra tocando na parte inferior do bloco para abrir a folha inferior (`SetEditorSheet`): registrar `22,5 kg / 8 reps` ou `0 kg` (mostrando que zero é preservado e distinto de campo vazio) e uma duração em segundos (`45 s`).
- Mostrar o **RestCard** flutuante no rodapé com contagem regressiva e opção **Pular**.
- Arrastar imediatamente a alça de reordenação de um exercício para alterar a ordem na sessão (sem alterar o plano original) e abrir o **Histórico do exercício** (ícone de relógio) sobre a sessão sem perder edições nem reiniciar o descanso.
- Rolar até o final da lista e mostrar o **SessionSummaryCard**: `Tempo total`, `Séries` concluídas e `Volume Load` (sem ser encoberto pelo `RestCard`).

### 5. Rascunho, cronômetro ativo e recuperação
- Tocar em voltar para retornar à **Início** mantendo a sessão em andamento.
- Mostrar o **DraftCard** na Home (horário de início relativo, progresso pluralizado de séries, barra de progresso, exercícios concluídos em destaque com check e badge `Em andamento` na divisão correspondente, enquanto as demais divisões bloqueiam novo início).
- Demonstrar que o tempo do treino ficou pausado fora da tela de execução; retomar o treino e confirmar que a contagem continua a partir do tempo acumulado (e que ir para segundo plano ou bloquear a tela mantém o tempo correndo).
- *(Opcional com `adb`)* Aguardar o salvamento, colocar o app em segundo plano, executar `adb -s <serial> shell am kill com.loggym` e reabrir o app para retomar o mesmo rascunho intacto.

### 6. Finalização, Estatísticas e Histórico somente leitura
- Marcar uma série sem valores preenchidos (ou deixar séries pendentes) e tocar em **Finalizar** para mostrar o diálogo de confirmação com contagem exata; confirmar a finalização.
- Abrir a aba **Estatísticas** e apresentar o resumo geral (`Total`, `Duração média`, `Últimos 7 dias`, `Últimos 30 dias` e último treino).
- Abrir a aba **Histórico**, tocar na sessão recém-concluída e mostrar o detalhe **somente leitura** com snapshot imutável, distinção entre `0 kg` e valor não informado, e duração manual.

### 7. Ajustes e Backup v2
- Abrir a aba **Ajustes**: demonstrar a troca de aparência (**Sistema / Claro / Escuro**), a preferência de pré-preenchimento do último treino e a conclusão automática opcional (desativada por padrão).
- Em **Backup e restauração**, abrir o informativo de segurança (arquivo `.loggym` v2 legível, sem criptografia) e demonstrar o diálogo de exportação (**Completo** ou **Sem histórico**).

## Encerramento e limites honestos

- Reforçar a separação de domínio entre **Exercício** (biblioteca), **Prescrição** (plano/divisão) e **Snapshot de execução** (histórico imutável).
- Deixar explícito o que **não** faz parte do escopo entregue: notificações/alarme de descanso com o app fechado (Etapa D), distância, fotos de exercícios nativos, alternância kg/lb, sincronização em nuvem e criptografia de backup.
- Caso o ensaio use build debug ou assinatura provisória, registrar expressamente que a assinatura definitiva de release e o aceite coletivo permanecem pendentes (ver [`docs/RELEASE.md`](RELEASE.md)).
