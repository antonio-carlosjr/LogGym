# S11 — execução do treino em blocos de série

Registro: 04/12/2026, solicitação do responsável com capturas de referência de outro aplicativo ("mais parecido, não necessariamente igual"). Usabilidade da tabela compacta da S9 considerada ruim. Pontuação a cargo do responsável.

## Problema

Na tabela da S9, cada série exigia digitar carga e repetições em campos pequenos e marcar um check separado. Com o teclado aberto, a tela ficava apertada, e registrar uma série já prevista (pré-preenchida) custava vários toques.

## Escopo entregue

- **Blocos de série:** cada série é um bloco com repetições (ou duração) e meta em cima (`8/8–12`) e carga embaixo (`22,5 kg`). Série concluída é preenchida com a cor primária e marcada com ✓ e estado acessível "Concluída"; a próxima série pendente tem contorno. Bloco "+" adiciona série.
- **Um toque conclui:** tocar a parte superior de uma série pendente com valores completos e válidos conclui na hora (inicia o descanso). Sem valores completos, o toque abre a folha de edição.
- **Folha de edição:** atalhos de repetições (14 valores, sempre incluindo o atual e a meta destacada) ou de duração, botões −/+ (1 repetição, 5 s, 2,5 kg) e campo numérico. Opção "Usar esta carga nas próximas séries", ligada por padrão só quando as séries seguintes não têm carga própria. Ações: Remover série, Limpar, Salvar e Concluir série. Série concluída abre somente leitura com "Desmarcar série".
- **Descanso:** cartão flutuante no rodapé com tempo grande, rótulo, barra de progresso e Pular.
- **Finalizar** passa para a barra superior; fica desabilitado enquanto um diálogo está aberto.

## Limites preservados

Sem mudanças em domínio, Room v3, DataStore, backup v2, protocolo de persistência, debounce e coordenação. Valores da folha chegam ao ViewModel pelos mesmos comandos de edição/conclusão; fechar a folha guarda o rascunho sem o evento de conclusão; Salvar emite o evento usado pela conclusão automática opcional (RF-162). Série concluída continua imutável até ser desmarcada. Alvos ≥ 48 dp, paleta A5, sem novas animações além das existentes.

## Verificação

Build, JVM, lint e instrumentados conforme README/CI, com testes de fluxo atualizados para abrir a folha antes de digitar. Teste de componente dos blocos substitui o da linha da S7. Homologação visual e merge pelo responsável.
