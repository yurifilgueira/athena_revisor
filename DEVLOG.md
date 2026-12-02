# DEVLOG — Athena Revisor

Registro de todas as modificações do projeto e das decisões tomadas.
Entradas mais recentes no topo. Formato descrito no `CLAUDE.md`.

---

## 2026-12-02 — README do projeto

**PR:** #17 · **Branch:** `docs/readme`

### O que mudou
- `README.md` novo:
  - descrição do produto;
  - a disciplina (Desenvolvimento Assistido por IA) e os dois objetivos: o do produto
    (feedback educativo para iniciantes) e o da disciplina (o processo com IA registrado
    no repositório);
  - como funciona, exemplo de saída, requisitos, instalação, configuração, uso, solução
    de problemas, desenvolvimento, status e licença.

### Decisões
- **README agora, antes do `install`**
  - Alternativas consideradas: esperar o PR 12 do roadmap (`docs/usage-guide`), depois do
    `install`.
  - Por quê: pedido do autor. O `review` já funciona, e o repositório precisava de uma
    página inicial que explicasse o projeto. Enquanto o `install` não existe, o README
    mostra como criar o hook à mão, com um script equivalente ao que o `install` deve
    gerar (sem apagar um `post-commit` existente e respeitando `core.hooksPath`). O PR 12
    continua no roadmap para o teste de ponta a ponta e a revisão final do README.
- **Exemplo de saída ilustrativo**
  - Alternativas consideradas: copiar um feedback real de `.athena/historico/`.
  - Por quê: o primeiro feedback real (modelo `nvidia/nemotron-3.5-super-vl:free`) veio sem
    acentos nas sugestões, e copiar o texto corrigido seria apresentá-lo como real. O
    exemplo segue o formato exato do `FeedbackPrinter` e é marcado como ilustrativo.
- **Solução de problemas com os avisos reais do programa**
  - Alternativas consideradas: não ter a tabela e confiar só nas mensagens do programa;
    listar só os casos vistos nos testes manuais.
  - Por quê: as mensagens já dizem o que fazer, mas a tabela junta tudo num lugar que o
    aluno consulta antes de testar. A primeira versão tinha só os casos dos testes manuais
    (sem chave, 429, modelo fora do ar, `java` fora do PATH). Por sugestão do `pr-checker`,
    entraram também os outros avisos que o código produz: 400, 401/403, 402, timeout e
    falha de conexão. Cada linha cita o texto real do aviso.

### Processo com IA
- O autor pediu o README citando a disciplina e o objetivo. Antes, pediu também uma
  descrição para o "About" do GitHub, sem dois-pontos, ponto e vírgula ou travessão. O
  Claude reescreveu a primeira versão, que usava esses sinais.
- Primeiros testes manuais com o OpenRouter real, feitos pelo autor com o roteiro do Claude:
  - o modelo padrão (`google/gemma-4-31b-it:free`) respondeu com erro 429. O aviso curto
    apareceu e o commit não foi afetado, como esperado;
  - com `nvidia/nemotron-3.5-super-vl:free`, a revisão funcionou de ponta a ponta e o
    histórico foi salvo. O Claude leu o feedback e apontou falhas do modelo: acentos
    ausentes nas sugestões, termos técnicos sem explicação e uma linha imprecisa.
- O autor levantou a falta de cache: rodar o `review` de novo no mesmo commit chama o LLM
  outra vez. O Claude propôs um plano (o histórico como cache, chave hash + modelo, opção
  `--force`). O autor vai definir o comportamento numa issue antes da implementação.

### Próximos passos
- Issue do cache de feedback, a ser definida pelo autor.
- PR 11 (`feat/install-command`), que também atualiza a seção de instalação do README.
- Comparar modelos com o mesmo commit e rodar o `prompt-evaluator` nos feedbacks reais.

---

## 2026-12-01 — Comando review de ponta a ponta

**PR:** #16 (reabertura do #11) · **Branch:** `feat/review-command`

### O que mudou
- `review/ReviewService`: orquestra a revisão de um commit:
  1. lê o commit (`CommitSource`);
  2. pula merges;
  3. filtra o diff e, se não sobrar nada, avisa sem chamar o LLM;
  4. avisa o aluno se o diff foi reduzido;
  5. monta o prompt;
  6. chama o LLM com a animação de espera;
  7. interpreta a resposta;
  8. exibe o feedback e salva no histórico.
- `review/WaitingIndicator` e `review/ConsoleSpinner`: animação de espera no terminal (um
  caractere girando e os segundos decorridos). Fora de um terminal, só a mensagem aparece.
- `git/CommitSource`: interface implementada pelo `GitService`. `GitService` ganhou
  `repositoryRoot()`.
- `Main` reescrito:
  - `run(args, out, env, pasta)` devolve o código de saída, e o `main` chama
    `System.exit` com ele;
  - o comando `review` monta as dependências e captura **qualquer** `Throwable`,
    mostrando um aviso curto e saindo com 0;
  - a opção `--terminal` liga a animação e as cores;
  - `install` responde "ainda não disponível" até o PR 11.
- `CLAUDE.md`: fluxo, estrutura e regra do hook atualizados.
- `docs/ROADMAP.md`: dúvida 10 marcada como "proposto".
- Testes de `ReviewService`, `ConsoleSpinner`, `Main` e `GitService.repositoryRoot`,
  escritos pelo subagent `junit-test-writer`.

### Decisões
- **`ReviewService` separado do `Main`**
  - Alternativas consideradas: orquestrar no próprio `Main`.
  - Por quê: o `CLAUDE.md` proíbe lógica de negócio no `Main`. O serviço recebe tudo pelo
    construtor e é testado com um commit fake e o `FakeLlmClient`, sem git e sem rede.
- **`CommitSource` como interface** (decisão em aberto do PR 10 no roadmap)
  - Alternativas consideradas: repositório git real em `@TempDir` nos testes do serviço.
  - Por quê: o `GitService` já é testado com git real. No serviço, o que importa é o fluxo,
    e um commit fake deixa cada cenário (merge, diff vazio, primeiro commit) em uma linha.
- **O `ReviewService` lança, o `Main` captura**
  - Alternativas consideradas: o serviço tratar os erros sozinho.
  - Por quê: assim existe um único ponto que garante a regra "o hook nunca quebra o
    commit": o `Main` captura `Throwable`, e não só `Exception`, e sempre devolve 0. A
    única exceção tratada no serviço é a falha ao salvar o histórico, porque nesse momento
    o feedback já foi exibido.
- **Animação de espera** (pedido do autor: hook síncrono com animação)
  - Alternativas consideradas: spinner com caracteres Unicode (⠋⠙⠹); barra de progresso.
  - Por quê: os caracteres ASCII `|/-\` funcionam em qualquer terminal, inclusive no
    Windows. Os segundos decorridos mostram que o programa não travou. Não há progresso
    real para mostrar numa barra.
  - A animação só aparece em terminal. O git roda o hook com a saída redirecionada e sem
    stdin, então a detecção da JVM falha ali. Por isso existe a opção `--terminal`, que o
    script do hook (PR 11) passa quando `[ -t 2 ]`.
- **Pular commits de merge; revisar `--amend`** (dúvida 10, proposta do Claude)
  - Alternativas consideradas: revisar o merge inteiro; pular também os `--amend`.
  - Por quê: o conteúdo de um merge já foi revisado commit a commit na branch de origem, e
    revisá-lo de novo gastaria uma chamada com um diff grande. Um `--amend` é um commit
    novo, que o aluno corrigiu, então merece feedback.
- **Avisar o aluno quando o diff foi reduzido** (decisão em aberto do PR 10)
  - Alternativas consideradas: avisar só o LLM.
  - Por quê: sem o aviso, o aluno acharia que o commit inteiro foi revisado. O aviso também
    ensina que commits menores recebem revisões melhores.
- **Histórico na raiz do repositório**
  - Alternativas consideradas: salvar na pasta atual.
  - Por quê: o `review` manual pode rodar de uma subpasta. O `Main` usa
    `GitService.repositoryRoot()` para salvar sempre em `<raiz>/.athena/historico/`.
- **`HttpClient` com `connectTimeout` de 10 s** (sugestão do `pr-checker` no PR 8)
  - Alternativas consideradas: só o timeout da requisição (60 s).
  - Por quê: sem internet ou com DNS travado, o aluno descobre em 10 s, e não em 60 s.
- **Aviso mostra só mensagens do projeto**
  - Alternativas consideradas: mostrar a mensagem de qualquer exceção.
  - Por quê: as exceções do projeto (`GitException`, `LlmException`...) têm texto escrito
    para o aluno. Erros inesperados (`NullPointerException`...) mostram só o tipo, sem
    detalhes técnicos que confundem um iniciante. A mensagem do git é cortada na primeira
    linha.

### Processo com IA
- Este PR é empilhado sobre `feat/openrouter-client` (PR #10 no GitHub, reaberto como #15).
  O Claude decidiu **parar aqui** e esperar a revisão do autor antes do PR 11. Este é o
  primeiro PR que liga todas as peças, chama o LLM de verdade e mexe na regra crítica do
  hook.
- Teste manual com o jar (`./mvnw package` e `java -jar target/athena-revisor.jar review`):
  - sem `OPENROUTER_API_KEY`, rodando de uma subpasta: aviso curto, código 0;
  - fora de um repositório: aviso curto, código 0;
  - comando desconhecido: uso, código 1.
- O texto final do aviso mudou de "O commit foi registrado normalmente" para "Se você
  acabou de fazer um commit, ele foi registrado normalmente", porque o `review` também
  roda manualmente, sem um commit acabado de fazer.
- O `pr-checker` conferiu todos os caminhos do `review` (inclusive sem git no PATH) e
  aprovou o PR. Ele achou um caso que o Java não alcança: se a pasta de trabalho for
  apagada, a JVM falha antes do `Main` e sai com código 1. O mesmo vale para `java` ausente.
  Os dois são cobertos pelo `|| true` do script do hook, no PR 11. Por sugestão dele, o
  aviso passou a mostrar só mensagens do projeto, com o erro do git em uma linha.
- Ainda não houve chamada real ao OpenRouter: isso exige a chave do autor. O roteiro para o
  autor testar está na descrição do PR.
- O #11 foi mergeado por engano na branch empilhada (a base dele), e não na `main`. Como o
  GitHub não reabre PRs mergeados, os mesmos commits voltaram como #16, com base na `main`.

### Próximos passos
- O autor testar com a chave real e revisar o PR.
- PR 11 (`feat/install-command`): o script do hook passa `--terminal` quando `[ -t 2 ]`,
  encadeia um hook existente e pergunta sobre o `.gitignore`.
- Rodar o `prompt-evaluator` com os primeiros feedbacks reais em `.athena/historico/`.

---

## 2026-12-01 — Cliente do OpenRouter

**PR:** #15 (reabertura do #10) · **Branch:** `feat/openrouter-client-main` (antes `feat/openrouter-client`)

### O que mudou
- Pacote `br.com.athena.revisor.llm`:
  - `LlmClient` (interface): `complete(systemMessage, userMessage)` e `model()`.
  - `OpenRouterConfig` (record): lê `OPENROUTER_API_KEY` (obrigatória) e
    `OPENROUTER_MODEL` (opcional) de um `Map` de variáveis. Tem o modelo padrão, o
    endpoint e o timeout. O `toString()` esconde a chave.
  - `OpenRouterClient`: chama `https://openrouter.ai/api/v1/chat/completions` com o
    `HttpClient` da JDK e devolve o texto da resposta.
  - Exceções: `LlmException` (base) e as subclasses `MissingApiKeyException`,
    `LlmTimeoutException`, `LlmConnectionException`, `LlmHttpException` (com o código HTTP)
    e `LlmResponseException`.
- Testes com um servidor HTTP local da JDK e um `FakeLlmClient` reutilizável em `src/test`,
  escritos pelo subagent `junit-test-writer`.
- `CLAUDE.md`: estrutura planejada, regra do OpenRouter e decisões registradas atualizadas.

### Decisões
- **Modelo padrão `google/gemma-4-31b-it:free`** (dúvida 6: o autor pediu um modelo
  gratuito durante os testes e, depois, um barato e bom)
  - Alternativas consideradas: os outros 10 modelos `:free` da lista pública do OpenRouter
    consultada em 2026-12-01 (por exemplo, os da NVIDIA e da Baidu).
  - Por quê: vem de um provedor conhecido, lida bem com português, aceita
    `response_format` e tem contexto de sobra para o diff de até 20 mil caracteres.
    Modelos gratuitos têm limite de uso e saem da lista com o tempo. Por isso o padrão
    fica num único lugar (`OpenRouterConfig.DEFAULT_MODEL`), e `OPENROUTER_MODEL` troca o
    modelo sem mudar o código.
- **Variáveis lidas de um `Map` injetado**
  - Alternativas consideradas: chamar `System.getenv()` dentro da classe.
  - Por quê: o teste passa um mapa pronto e consegue simular "sem chave" mesmo numa
    máquina que tenha a chave definida. O `Main` passa `System.getenv()`.
- **`response_format: json_object`**
  - Alternativas consideradas: confiar só no prompt.
  - Por quê: os modelos que aceitam o parâmetro passam a devolver JSON válido. Os que não
    aceitam ignoram, e o `FeedbackParser` já tolera JSON dentro de markdown.
- **Timeout de 60 segundos**
  - Alternativas consideradas: 30 s; sem limite.
  - Por quê: modelos gratuitos podem demorar, e o hook é síncrono (com animação, PR 10).
    60 s é o máximo razoável para o aluno esperar no terminal.
- **Uma exceção por tipo de falha, com mensagem para o aluno**
  - Alternativas consideradas: uma exceção genérica com o código HTTP.
  - Por quê: o `review` (PR 10) mostra um aviso curto. Cada caso tem um texto que diz o que
    fazer: conferir a chave, esperar o limite de uso, verificar a internet...
- **A chave nunca aparece em mensagens**
  - Por quê: regra do `CLAUDE.md`. O `toString()` da configuração esconde a chave, e as
    mensagens de erro do servidor passam por um filtro que troca a chave por `***`.
- **Cabeçalho `X-Title: Athena Revisor`, sem `HTTP-Referer`**
  - Alternativas consideradas: enviar os dois cabeçalhos opcionais do OpenRouter.
  - Por quê: o `X-Title` identifica o aplicativo no painel do OpenRouter sem dados pessoais.
    O `HTTP-Referer` exigiria uma URL (por exemplo, a do repositório), o que expõe
    informação do usuário sem necessidade.
- **Sem nova tentativa (*retry*)**
  - Por quê: num hook síncrono, tentar de novo dobra a espera. Uma falha vira só um aviso,
    e o aluno pode rodar `review` manualmente depois.

### Processo com IA
- Para escolher o modelo, o Claude consultou a lista pública de modelos do OpenRouter
  (`GET /api/v1/models`, sem chave e sem enviar dados do projeto) e filtrou os gratuitos.
- **Erro encontrado:** o `CLAUDE.md` pede para documentar variáveis novas em
  `.env.example`, mas a regra `Read(./.env.*)` do `.claude/settings.json` também cobre esse
  arquivo, e o Claude foi bloqueado ao tentar criá-lo. O Claude não contornou a regra: o
  conteúdo proposto foi entregue ao autor, que decide entre criar o arquivo ou ajustar a
  regra.
- Este PR é empilhado sobre `feat/feedback-history` (PR #9 no GitHub, reaberto como #14).
- O `junit-test-writer` apontou duas falhas, corrigidas:
  - a mensagem de timeout mostrava "0 segundos" para limites menores que 1 s;
  - o construtor do `OpenRouterConfig` aceitava chave ou modelo nulos, o que causava
    `NullPointerException` ao limpar a chave das mensagens. Agora ele valida os campos.
- O `pr-checker` aprovou o PR e apontou que o `CLAUDE.md` precisava refletir a
  arquitetura nova. A árvore ganhou `OpenRouterConfig` e as exceções, a regra passou a ser
  "só `OpenRouterClient` e `OpenRouterConfig` conhecem o OpenRouter", e o `Map` de
  variáveis entrou em "Decisões registradas". O PR 10 deve criar o `HttpClient` com
  `connectTimeout`.
- O #10 foi mergeado por engano na branch empilhada (a base dele), e não na `main`. Como o
  GitHub não reabre PRs mergeados, os mesmos commits voltaram como #15, com base na `main`,
  pela branch `feat/openrouter-client-main`.

### Próximos passos
- Criar o `.env.example` (autor) ou liberar o arquivo na regra de permissão.
- PR 10 (`feat/review-command`): ligar tudo no `ReviewService`, com a animação de espera.
- Rodar o `prompt-evaluator` de novo com feedbacks reais em `.athena/historico/`.

---

## 2026-12-01 — Histórico de feedbacks em Markdown e JSON

**PR:** #14 (reabertura do #9) · **Branch:** `feat/feedback-history-main` (antes `feat/feedback-history`)

### O que mudou
- `feedback/FeedbackHistory`: recebe a pasta do histórico e um `Clock`. A cada feedback,
  salva dois arquivos com o mesmo nome:
  - `<data>_<hash curto>.md`: legível, para o aluno reler;
  - `<data>_<hash curto>.json`: dados, com hash, mensagem, modelo, data e o feedback no
    mesmo formato que o LLM devolve.
- `feedback/FeedbackHistoryException`: falha ao gravar.
- `CLAUDE.md`: `FeedbackHistory` entrou na estrutura planejada.
- `docs/ROADMAP.md`: as dúvidas 5, 6, 7 e 8 foram marcadas com as respostas do autor.
- Testes em `FeedbackHistoryTest` e `FeedbackHistoryExceptionTest`, escritos pelo subagent
  `junit-test-writer`.

### Decisões
- **Markdown e JSON** (dúvida 7 do roadmap, decidida pelo autor)
  - Alternativas consideradas: só Markdown; só JSON.
  - Por quê: o Markdown é para o aluno reler o feedback. O JSON guarda os dados para
    ferramentas e para o `prompt-evaluator` avaliar respostas reais do LLM.
- **JSON no mesmo formato da resposta do LLM**
  - Alternativas consideradas: serializar os records em inglês (`summary`, `strengths`...).
  - Por quê: os campos em português (`resumo`, `sugestoes`...) deixam o arquivo legível
    para o aluno. O próprio `FeedbackParser` consegue ler o arquivo de volta, e os testes
    conferem isso.
- **Nome com data e hash curto, sem sobrescrever**
  - Alternativas consideradas: só o hash; um arquivo único acumulando tudo.
  - Por quê: a data ordena os arquivos na pasta, e o hash liga o feedback ao commit. Um
    `--amend` gera um hash novo e não apaga o feedback anterior. Se o nome já existir, é
    acrescentado `-2`, `-3`..., e a gravação usa `CREATE_NEW`, então nada é sobrescrito.
- **`Clock` injetado**
  - Alternativas consideradas: `LocalDateTime.now()` direto.
  - Por quê: os testes fixam a data e conferem o nome exato dos arquivos.
- **O `FeedbackHistory` recebe a pasta pronta**
  - Alternativas consideradas: descobrir sozinho a raiz do repositório.
  - Por quê: quem sabe onde fica `.athena/historico/` é quem monta as dependências (`Main`,
    no PR 10). A classe só grava, e é testada com `@TempDir`.

### Processo com IA
- Antes deste PR, o Claude parou e perguntou ao autor as decisões de produto que faltavam.
  As respostas:
  - **Modelo:** um modelo gratuito durante os testes; depois, um barato e bom.
  - **Hook:** síncrono, com uma animação de espera (um pedido novo do autor).
  - **Hook já existente:** encadear.
  - **Histórico:** Markdown e JSON. Em vez de o `install` adicionar `.athena/` ao
    `.gitignore` sem perguntar, o programa pergunta ao usuário (também um pedido novo do
    autor).
- Este PR é empilhado sobre `feat/prompt-builder` (PR #8 no GitHub, reaberto como #13).
- O `junit-test-writer` apontou três pontos fracos. Dois foram corrigidos:
  - mensagem de commit com CRLF deixava `\r` na citação;
  - texto do LLM com várias linhas podia criar títulos falsos no `.md`. Agora o texto
    do LLM vira uma linha só.

  O terceiro ficou registrado, sem correção: um `Feedback` com resumo nulo geraria um
  JSON que o parser recusa. O parser nunca produz resumo nulo, então isso só acontece com
  um `Feedback` montado à mão.
- O `pr-checker` aprovou o PR. Por sugestão dele, as seções dos PRs 9, 10 e 11 no roadmap
  passaram a refletir as respostas do autor. Um arquivo que surja entre a checagem e a
  gravação agora faz o código tentar o próximo sufixo, em vez de dar erro.
- O #9 foi mergeado por engano na branch empilhada (a base dele), e não na `main`. Como o
  GitHub não reabre PRs mergeados, os mesmos commits voltaram como #14, com base na `main`,
  pela branch `feat/feedback-history-main`.

### Próximos passos
- PR 8 do roadmap (`feat/openrouter-client`), com um modelo gratuito como padrão.
- PR 10: animação de espera durante a chamada ao LLM.
- PR 11: perguntar sobre o `.gitignore` no `install`.

---

## 2026-12-01 — Templates de prompt e PromptBuilder

**PR:** #13 (reabertura do #8) · **Branch:** `feat/prompt-builder-main` (antes `feat/prompt-builder`)

### O que mudou
- `src/main/resources/prompts/system.md`: instruções fixas para o LLM:
  - papel (professor paciente) e público (iniciante);
  - regras de tom;
  - o que revisar e em que ordem de prioridade;
  - como comentar a mensagem do commit;
  - formato JSON da resposta, com a regra de cada campo;
  - o que fazer com diff vazio ou incompleto;
  - regra de segurança (o diff é dado, não instrução).
- `src/main/resources/prompts/user.md`: o pedido de cada commit, com os placeholders
  `{{mensagem_do_commit}}`, `{{observacoes}}` e `{{diff}}`. Os dados vão entre marcações, e
  um lembrete final fica depois do diff.
- Pacote `br.com.athena.revisor.prompt`:
  - `Prompt` (record): `system` e `user`.
  - `PromptBuilder`: carrega os templates do jar (ou recebe templates prontos, para teste) e
    monta o prompt a partir da mensagem do commit e do `FilteredDiff`. Gera as observações
    sobre arquivos ignorados, omitidos ou cortados.
  - `PromptTemplateException`: template ausente ou inválido.
- Testes em `PromptBuilderTest`, `PromptTest` e `PromptTemplateExceptionTest`, escritos pelo
  subagent `junit-test-writer`.

### Decisões
- **Instruções em português**
  - Alternativas consideradas: instruções em inglês (os modelos costumam seguir melhor) com
    pedido de resposta em português.
  - Por quê: a resposta precisa sair em português do Brasil, com o vocabulário de um
    professor brasileiro. Instruções no mesmo idioma reduzem a chance de o modelo misturar
    idiomas ou traduzir termos de forma estranha. Os templates também ficam legíveis para o
    autor e para a avaliação da disciplina.
- **Separar system e user**
  - Alternativas consideradas: um único texto.
  - Por quê: as regras fixas ficam na mensagem de sistema, que os modelos tratam com mais
    autoridade; os dados do aluno ficam na mensagem do usuário. Isso também ajuda contra
    instruções escondidas no código.
- **Dados entre marcações (`<mensagem_do_commit>`, `<observacoes>`, `<diff>`), neutralizadas
  no conteúdo**
  - Alternativas consideradas: blocos de código markdown; delimitador aleatório por chamada.
  - Por quê: marcações com nome são claras para o modelo. Se o código do aluno contiver
    `</diff>` (ou variações como `< /diff >`), a marcação é trocada por `&lt;/diff&gt;`, e o
    conteúdo não consegue "sair" do bloco. A regra de segurança está no system, com um
    lembrete depois do diff, porque com diffs longos a instrução inicial fica distante.
- **Placeholders no formato `{{nome}}`**
  - Alternativas consideradas: `String.format`/`%s`; `MessageFormat` (`{0}`); `${nome}`.
  - Por quê: `%s` e `{0}` dependem da posição e quebram com `%` ou `{` no texto. `${nome}`
    é comum em código Java e shell, então apareceria no diff do aluno. `{{nome}}` tem nome
    legível no template e é raro em código de iniciante.
- **Substituição dos placeholders numa passada só**
  - Alternativas consideradas: `String.replace` encadeado.
  - Por quê: com `replace` encadeado, um `{{diff}}` escrito na mensagem do commit seria
    substituído pelo diff. Percorrer só o template evita isso.
  - Placeholders desconhecidos ou malformados (`{{ diff }}`) são recusados ao carregar o
    template, para um erro de digitação não chegar ao LLM.
- **Observações geradas em Java, não no template**
  - Alternativas consideradas: lógica condicional no template.
  - Por quê: os templates continuam texto simples, sem linguagem de template. O Java só
    escreve as observações quando há algo a avisar (arquivos ignorados, omitidos, corte).

### Processo com IA
- Este PR é empilhado sobre `feat/diff-filter` (PR #7 no GitHub, reaberto como #12, que é o
  PR 6 do roadmap).
- O `prompt-evaluator` avaliou a primeira versão dos templates com notas de 1 a 5:
  - tom: 5;
  - clareza, formato JSON, porquê, priorização, mensagem do commit e robustez: 4.

  As três mudanças de maior impacto sugeridas por ele foram aplicadas:
  - **Número de sugestões proporcional ao commit.** O "de preferência de 3 a 5" levaria o
    modelo a inventar sugestões fracas em commits pequenos. Agora: "no máximo 5; nunca
    invente sugestões para completar a lista".
  - **Regra para diff vazio e arquivos ignorados.** Antes não havia regra, e o modelo
    poderia sugerir remover o `package-lock.json`, o que seria um conselho errado.
  - **Precisão de `arquivo` e `linha`.** O caminho vai sem `a/`/`b/`, e a linha é contada
    no arquivo depois do commit, a partir do cabeçalho `@@`, não pela posição dentro do
    diff. Na dúvida, o modelo omite a linha.

  Também foram aplicadas as sugestões menores: observações entre marcações, lembrete
  depois do diff, o que é uma boa mensagem de commit, "(commit sem mensagem)" tratado como
  mensagem vaga, e `por_que_importa` com a consequência concreta naquele código.
- O `junit-test-writer` apontou duas fraquezas, corrigidas: marcações com variações
  (`</diff >`) passavam sem neutralizar, e placeholders malformados (`{{ diff }}`) não davam
  erro.
- O `pr-checker` apontou que a neutralização apagava atributos das marcações (`<diff x="1">`
  virava `&lt;diff&gt;`), mudando o código que o LLM recebe. Agora só `<` e `>` são
  escapados e o resto do texto fica intacto.
- Ponto em aberto, levantado pelo `prompt-evaluator`: o prompt exige `por_que_importa` e
  `como_melhorar`, mas o parser aceita uma sugestão só com `problema`. O parser ficou
  tolerante de propósito (PR 3); o printer omite os campos vazios.
- Ainda não houve chamada real ao LLM. O prompt só vai ser validado de verdade quando o
  `OpenRouterClient` existir (PR 8) e houver feedbacks em `.athena/historico/`. O
  `prompt-evaluator` deve rodar de novo nessa hora.
- O #8 foi mergeado por engano na branch empilhada (a base dele), e não na `main`. Como o
  GitHub não reabre PRs mergeados, os mesmos commits voltaram como #13, com base na `main`,
  pela branch `feat/prompt-builder-main`.

### Próximos passos
- PR 9 (`feat/feedback-history`), que não depende do OpenRouter.
- PR 8 (`feat/openrouter-client`) depois que o autor escolher o modelo padrão.

---

## 2026-12-01 — Filtro do diff: binários, arquivos gerados e limite de tamanho

**PR:** #12 (reabertura do #7) · **Branch:** `feat/diff-filter-main` (antes `feat/diff-filter`)

### O que mudou
- `git/DiffFilter`: divide o diff por arquivo e remove binários e arquivos gerados. Se o
  resultado passar do limite (20 mil caracteres por padrão), reduz o tamanho.
- `git/FilteredDiff` (record): `content`, `ignoredFiles` (binários e gerados),
  `omittedFiles` (removidos por tamanho), `truncated`, e os atalhos `isEmpty()` e
  `isReduced()`.
- Primeiras fixtures do projeto em `src/test/resources/fixtures/`: diffs reais gerados com
  as mesmas opções do `GitService`. Também servem para os testes do `PromptBuilder` (PR 7).
- Testes em `DiffFilterTest` e `FilteredDiffTest`, escritos pelo subagent `junit-test-writer`.

### Decisões
- **Limite de 20 mil caracteres** (dúvida 9 do roadmap)
  - Alternativas consideradas: limite em linhas; limite em tokens; valores maiores.
  - Por quê: caracteres são fáceis de medir sem depender do tokenizador de cada modelo.
    20 mil caracteres são uns 5 mil tokens, o que cabe com folga em qualquer modelo atual e
    mantém a chamada rápida e barata. Além disso, um commit maior que isso é grande demais
    para um feedback de 3 a 5 sugestões fazer sentido. O valor fica numa constante e pode
    ser trocado pelo construtor.
- **Reduzir mantendo arquivos inteiros**
  - Alternativas consideradas: cortar o diff global no caractere 20 000; cortar um pouco de
    cada arquivo.
  - Por quê: um arquivo pela metade confunde o LLM (ele comenta código que "some"). Arquivos
    inteiros, na ordem do diff, enquanto couberem; um arquivo menor mais adiante que ainda
    caiba também entra. Os omitidos são listados para o prompt (PR 7) avisar o LLM e o aluno.
    Só quando o primeiro arquivo sozinho já passa do limite ele é cortado, numa quebra de
    linha, com um marcador. Um arquivo pequeno que vem depois ainda pode entrar no espaço
    que sobrou.
- **Lista fixa de arquivos gerados**
  - Alternativas consideradas: lista configurável pelo usuário; ler o `.gitattributes`
    (`linguist-generated`).
  - Por quê: cobre os casos comuns de iniciantes (lockfiles de npm/yarn/pnpm/pip/poetry/
    cargo/composer/bundler/go, pastas de build e de dependências, arquivos minificados) sem
    exigir configuração. Uma lista configurável entra se aparecer necessidade.
  - Pasta só conta como gerada quando é um diretório do caminho. `build.gradle` ou
    `src/distance/` não são confundidos com `build/` ou `dist/`.
- **Caminho do arquivo lido das linhas `+++ b/`, `--- a/` e `rename to`**
  - Alternativas consideradas: só o cabeçalho `diff --git a/X b/Y`.
  - Por quê: o cabeçalho é ambíguo quando o caminho tem espaços. As outras linhas trazem
    o caminho inteiro. Renomeações e cópias puras usam `rename to`/`copy to`. O cabeçalho
    só é usado quando não há outra fonte (binários e mudanças só de permissão).
  - Limitação conhecida: nomes com TAB, aspas ou `\`, que o git põe entre aspas mesmo
    com `core.quotePath=false`, aparecem com as aspas nas listas de ignorados/omitidos.
    É raro em projetos de alunos.
- **O filtro trabalha sobre o texto, sem chamar o git de novo**
  - Alternativas consideradas: usar `git show --numstat` ou pathspecs de exclusão do git.
  - Por quê: o `DiffFilter` fica independente do git e é testado só com strings e fixtures.
    O diff continua sendo lido inteiro na memória pelo `GitService`. Commits de centenas
    de MB são raros num projeto de aluno, então não vale limitar a leitura agora.

### Processo com IA
- Este PR é empilhado sobre `feat/git-service` (#6). As decisões em aberto do PR 6 do
  roadmap (limite, estratégia de corte, padrões) foram tomadas pelo Claude e ficam aqui para
  o autor revisar.
- O `junit-test-writer` gerou as fixtures a partir de saídas reais do git, para os testes
  não dependerem de um formato imaginado.
- Os testes encontraram dois bugs no `DiffFilter`, que o `junit-test-writer` deixou
  marcados com `@Disabled` em vez de mexer no código de produção:
  - **Caminho com espaço ganhava um TAB no fim:** o git termina as linhas `---`/`+++` com
    `\t` quando o caminho tem espaço. A fixture real mostrou isso; um diff escrito à mão
    não teria mostrado.
  - **O corte podia passar 1 caractere do limite:** acontecia quando a quebra de linha caía
    exatamente no fim do espaço disponível.

  O Claude corrigiu os dois e reativou os testes. Também passou a recusar limites menores
  que o marcador de corte (`MIN_MAX_CHARS`) e acrescentou dois testes para esse caso.
- O `pr-checker` aprovou o PR e apontou que cópias (`diff.renames=copies`) saíam com o
  caminho errado. O `copy to` passou a ser tratado como o `rename to`.
- O #7 foi mergeado por engano na branch empilhada (a base dele), e não na `main`. Como o
  GitHub não reabre PRs mergeados, os mesmos commits voltaram como #12, com base na `main`,
  pela branch `feat/diff-filter-main`.

### Próximos passos
- PR 7 (`feat/prompt-builder`): templates de prompt e montagem do prompt.

---

## 2026-12-01 — Leitura do commit atual com o GitService

**PR:** #6 · **Branch:** `feat/git-service`

### O que mudou
- Pacote `br.com.athena.revisor.git`:
  - `GitService`: recebe a pasta do repositório (e um timeout opcional) e devolve um
    `CommitInfo` do `HEAD`. Por baixo, chama o executável `git` com `ProcessBuilder`.
  - `CommitInfo` (record): `hash`, `message`, `diff`, `mergeCommit` e `shortHash()`.
  - `GitException`: erro com mensagem clara em português nestes casos:
    - pasta fora de um repositório;
    - repositório sem commits;
    - git não instalado;
    - comando que falhou;
    - comando que passou do tempo limite.
- Testes em `GitServiceTest`, `CommitInfoTest` e `GitExceptionTest`, escritos pelo subagent
  `junit-test-writer`, com repositórios git reais em `@TempDir`.

### Decisões
- **Chamar o executável `git` em vez de usar uma biblioteca (JGit)**
  - Alternativas consideradas: JGit (implementação de git em Java).
  - Por quê: o aluno que usa um hook de git já tem o git instalado, e não é preciso
    adicionar uma dependência grande. O diff sai exatamente no formato que o aluno vê no
    terminal.
- **Testes com git real em `@TempDir`**
  - Alternativas consideradas: um executor de comandos fake que devolve saídas prontas.
  - Por quê: o que importa testar é justamente a interação com o git: primeiro commit,
    merge, binários, acentos. Um fake só repetiria o que imaginamos que o git faz. O custo
    é que os testes exigem o git instalado, o que já é verdade para quem desenvolve um hook
    de git. Continuam funcionando sem internet.
- **Primeiro commit com `git show --root`**
  - Alternativas consideradas: comparar com a árvore vazia do git
    (`4b825dc...`) quando não há pai.
  - Por quê: `--root` faz o próprio `git show` tratar o commit sem pai, mostrando todos os
    arquivos como novos. É uma opção a menos para entender e funciona do mesmo jeito em
    todos os commits.
- **Commits de merge: diff contra o primeiro pai, com a marcação `mergeCommit`** (dúvida 10
  do roadmap, parte do git)
  - Alternativas consideradas: o diff combinado padrão do `git show`, que num merge sem
    conflitos sai vazio; recusar merges no `GitService`.
  - Por quê: com `--first-parent`, o diff mostra tudo o que entrou pelo merge. Pular ou não
    o merge é uma decisão de produto, então fica para o `review` (PR 10), que recebe a
    marcação `mergeCommit`. Proposta: pular, porque o código já foi revisado commit a
    commit na branch de origem.
- **Neutralizar configurações pessoais do git**
  - Alternativas consideradas: confiar na configuração padrão.
  - Por quê: o diff precisa sair sempre no mesmo formato para o `DiffFilter` (PR 6)
    entender. Configurações do aluno como `color.ui=always`, `diff.noprefix` ou um
    programa externo de diff mudariam a saída. Por isso o `git show` sempre recebe
    `--no-color`, `--no-ext-diff`, `--no-textconv` e `--src-prefix=a/ --dst-prefix=b/`, e todo comando roda
    com `core.quotePath=false` (caminhos com acento sem escape), saída em UTF-8 e
    `log.showSignature=false` (sem linhas de assinatura GPG na mensagem).
- **Prazo único de 10 segundos para a leitura inteira**
  - Alternativas consideradas: sem limite; 10 segundos por comando (primeira versão).
  - Por quê: um git travado (por exemplo, esperando um lock) não pode prender o terminal do
    aluno depois do commit. Com limite por comando, o pior caso somava ~60 s. Agora todos
    os comandos dividem um só prazo, e a leitura das saídas também respeita esse prazo.
    Ler commits locais leva milissegundos, então 10 segundos é folgado.
- **Poucos processos git**
  - Alternativas consideradas: um comando para cada dado (hash, mensagem, pais).
  - Por quê: `git show -s --format=%H%n%P%n%B` traz hash, pais e mensagem de uma vez. São
    4 processos por revisão: duas verificações, cabeçalho e diff.
- **Ler stdout e stderr em paralelo, em threads virtuais**
  - Alternativas consideradas: ler um depois do outro; usar o pool comum do Java.
  - Por quê: se o git escreve muito em um dos dois e ninguém lê, o buffer enche e o
    processo trava. Ler os dois ao mesmo tempo evita isso. Threads virtuais próprias não
    ocupam o pool comum com espera de E/S.

### Processo com IA
- O PR #3 foi mergeado durante o trabalho. O Claude mudou a base do #4 para a `main`, tirou
  do corpo dele o aviso de "PR empilhado" e criou esta branch em cima de
  `feat/feedback-printer` (#5).
- Antes dos testes, o Claude rodou o `GitService` no próprio repositório e comparou a saída
  do `git show` num commit de merge com e sem `--first-parent`: sem a opção, o diff saía
  vazio.
- O `junit-test-writer` encontrou dois problemas, corrigidos antes do commit:
  - a mensagem de timeout arredondava para segundos inteiros ("mais de 0 segundos");
  - faltava neutralizar o `log.showSignature`, que mistura linhas de assinatura à mensagem.
- O `pr-checker` aprovou o PR, mas apontou riscos de o hook travar ou dar mensagens
  enganosas. O Claude corrigiu tudo antes do push:
  - limite de 10 s por comando, que somava até ~60 s no pior caso;
  - leitura das saídas sem limite de tempo;
  - `textconv` ainda chamava programas externos;
  - dentro de `.git/` ou num repositório bare, a verificação passava;
  - quando o git falhava (por exemplo, por `safe.directory`), a mensagem não mostrava o
    motivo. Agora inclui a mensagem do git, embora continue começando com "não é um
    repositório";
  - a verificação dependia do formato dos argumentos.

  O `junit-test-writer` atualizou os testes para cobrir esses casos, e os testes deixaram
  de herdar as variáveis `GIT_DIR`/`GIT_WORK_TREE` do ambiente.
- O `junit-test-writer` também apontou que o próprio `GitService` herdava `GIT_DIR`,
  `GIT_WORK_TREE` e `GIT_INDEX_FILE` do ambiente. O git define variáveis assim ao rodar
  hooks, e com elas o git ignora a pasta informada e pode ler outro repositório. O
  `GitService` passou a removê-las antes de chamar o git. Não há teste automatizado para
  isso, porque seria preciso iniciar a JVM com essas variáveis; fica para o teste manual
  do hook (PR 12).
- Na segunda conferência, o `pr-checker` aprovou e fez mais sugestões. Foram aplicadas:
  - o stdin do git é fechado e os processos filhos também são encerrados;
  - a leitura das saídas ganhou uma folga mínima de 50 ms, para um processo que termina
    bem no fim do prazo não ser confundido com timeout;
  - `GIT_COMMON_DIR` entrou na lista de variáveis removidas.

  Ficaram registradas, sem mudança:
  - o diff é lido inteiro na memória antes de o `DiffFilter` truncar. Isso só pesa em
    commits de centenas de MB, e o PR 6 avalia se vale limitar a leitura;
  - quem usa `GIT_DIR` de propósito (por exemplo, um repositório bare de dotfiles) recebe
    o aviso curto de "não é repositório", sem quebrar o commit.
- Ficou de fora: testar o caso "git não instalado". Isso exigiria tornar o caminho do
  executável configurável só para o teste, o que não compensa.

### Próximos passos
- PR 6 (`feat/diff-filter`): filtrar binários e arquivos gerados e truncar diffs grandes.

---

## 2026-12-01 — Exibição do feedback no terminal

**PR:** #5 · **Branch:** `feat/feedback-printer`

### O que mudou
- `feedback/FeedbackPrinter`: recebe um `PrintStream` e um `boolean useColors` no
  construtor. Imprime as seções do feedback nesta ordem: título, "Resumo", "Pontos
  positivos", "Sugestões" e "Para estudar".
  - Cada sugestão é numerada, com o local (`arquivo:linha`, só o arquivo, ou "Geral (commit
    como um todo)" quando não há arquivo) e os detalhes "Problema", "Por que importa" e
    "Como melhorar".
- Testes em `FeedbackPrinterTest`, escritos pelo subagent `junit-test-writer`.

### Decisões
- **Cores ANSI opcionais, decididas por quem cria o printer**
  - Alternativas consideradas: sempre coloridas; nunca coloridas; o próprio printer
    detectar o terminal.
  - Por quê: cores ajudam a separar as seções, mas viram lixo (`\u001B[1m`) quando a saída
    é redirecionada para um arquivo. Detectar o terminal é responsabilidade de quem monta
    as dependências (o `Main`, no PR 10). O printer só obedece, o que facilita testar.
    Proposta para o PR 10: ligar as cores só quando a saída é um terminal e a variável
    `NO_COLOR` não está definida (convenção de <https://no-color.org>).
    Isso não é a "configuração de cores" que o roadmap deixou fora do escopo: o aluno
    continua sem poder escolher cores ou temas, só existe o liga/desliga interno.
- **Sem emojis**
  - Alternativas consideradas: ✅/💡/📚 nos títulos.
  - Por quê: nem todo terminal (principalmente no Windows) mostra emojis direito. Títulos em
    texto funcionam em qualquer lugar.
- **Sem quebra de linha manual**
  - Alternativas consideradas: quebrar o texto em 80 colunas.
  - Por quê: o terminal já quebra as linhas, e a largura real dele não é conhecida. O
    printer só alinha as linhas seguintes de um texto com várias linhas ao recuo da
    primeira.
- **Seções vazias**
  - Alternativas consideradas: mostrar todas as seções sempre.
  - Por quê: "Pontos positivos" e "Para estudar" vazias são omitidas, para não poluir a
    saída. "Sugestões" vazia mostra "Nenhuma sugestão desta vez. Bom trabalho!", porque
    para o aluno isso é uma informação útil (e encorajadora).

### Processo com IA
- A dúvida 12 do roadmap foi marcada como "proposto", aguardando a revisão do autor.
- Este PR é empilhado sobre `feat/feedback-model` (#4). As decisões em aberto do PR 4 do
  roadmap (cores, largura, emojis; dúvida 12) foram tomadas pelo Claude e ficam aqui para o
  autor revisar.
- Antes de pedir os testes, o Claude percebeu que um `Feedback` montado à mão com `summary`
  nulo causaria `NullPointerException` e protegeu o printer contra isso.

### Próximos passos
- PR 5 (`feat/git-service`): ler o commit atual.

---

## 2026-12-01 — Modelo do feedback e parser da resposta do LLM

**PR:** #4 · **Branch:** `feat/feedback-model`

### O que mudou
- Pacote `br.com.athena.revisor.feedback`:
  - `Feedback` (record): `summary`, `strengths`, `suggestions` e `topicsToStudy`. O
    construtor troca listas nulas por listas vazias e guarda cópias imutáveis.
  - `Suggestion` (record): `file`, `line`, `problem`, `whyItMatters`, `howToImprove`.
  - `FeedbackParser`: converte o texto devolvido pelo LLM em `Feedback`.
  - `FeedbackParseException`: erro com mensagem clara em português.
- Testes `FeedbackParserTest`, `FeedbackTest`, `SuggestionTest` e `FeedbackParseExceptionTest`,
  escritos pelo subagent `junit-test-writer`.

### Decisões
- **Campos do JSON em português, componentes dos records em inglês**
  - Alternativas consideradas: usar os nomes em português nos records; `@JsonProperty` nos
    records para o Jackson mapear sozinho.
  - Por quê: o `CLAUDE.md` define o JSON em português (é o que o LLM produz) e o código em
    inglês. O parser lê a árvore JSON (`JsonNode`) campo a campo em vez de mapear direto para
    os records. Assim ele consegue ser tolerante com campos ruins e dar mensagens de erro
    específicas, o que o mapeamento automático não faz.
- **O que é obrigatório**
  - Alternativas consideradas: exigir todos os campos; aceitar tudo vazio.
  - Por quê: só o `resumo` é obrigatório. Sem ele não há feedback. Listas ausentes viram
    listas vazias, e uma sugestão sem `problema` é descartada, porque não diz nada ao aluno.
    Uma resposta com pequenas falhas ainda ensina alguma coisa, então ela é aproveitada em
    vez de virar erro.
- **`arquivo` opcional na sugestão**
  - Alternativas consideradas: exigir o arquivo.
  - Por quê: o `CLAUDE.md` pede para comentar mensagens de commit vagas, e essa sugestão não
    se refere a nenhum arquivo.
- **`linha` tolerante**
  - Alternativas consideradas: aceitar só número; falhar em valor inválido.
  - Por quê: LLMs às vezes devolvem `"12"` ou `"10-15"`. Inteiro positivo ou texto só com
    dígitos é aceito; o resto vira `null` (sugestão sem linha) em vez de descartar a
    sugestão inteira.
- **JSON dentro de markdown ou com texto em volta**
  - Alternativas consideradas: exigir JSON puro; confiar só no `response_format` da API.
  - Por quê: muitos modelos embrulham o JSON em ```` ```json ````. O parser recorta do
    primeiro `{` ao último `}`. É simples e cobre os casos comuns. Mesmo que o PR 8 use
    `response_format`, nem todo modelo do OpenRouter suporta esse parâmetro.
- **No máximo 5 sugestões (`MAX_SUGGESTIONS`)**
  - Alternativas consideradas: aceitar quantas vierem; falhar acima de 5.
  - Por quê: o `CLAUDE.md` pede de 3 a 5 sugestões, das mais importantes para as menos. O
    prompt vai pedir isso, e o parser garante o limite mantendo as primeiras.
- **Exceção não checada**
  - Alternativas consideradas: exceção checada (`extends Exception`).
  - Por quê: segue o estilo do Jackson 3, e quem trata o erro é o `Main` no modo `review`,
    que captura tudo.

### Processo com IA
- O autor autorizou o Claude a seguir o roadmap enquanto revisa os PRs em ordem. Por isso
  este PR foi aberto em cima da branch `chore/maven-setup` (PR #3), que ainda não foi
  mergeada.
- As decisões em aberto do PR 3 no roadmap foram tomadas pelo Claude com base no
  `CLAUDE.md` e ficam aqui para o autor revisar.
- O Claude conferiu no jar do Jackson 3 os nomes novos da API (`isString`, `stringValue`,
  `values`) antes de escrever o parser, porque vários métodos mudaram de nome desde o
  Jackson 2.
- Os testes foram escritos pelo subagent `junit-test-writer`: 67 testes no pacote
  `feedback`, contando os casos parametrizados. Ele apontou que dois objetos seguidos
  (`{...},{...}`) só eram rejeitados por causa de um padrão do Jackson 3. O Claude ativou
  `FAIL_ON_TRAILING_TOKENS` explicitamente no `JsonMapper`, para a regra não depender desse
  padrão.
- Limitação conhecida, registrada e não corrigida: se o LLM escrever `{` ou `}` no texto em
  volta do JSON, o recorte do primeiro `{` ao último `}` pega lixo e o resultado vira "JSON
  inválido". Só vale a pena tratar isso se acontecer na prática.
- Tolerância conhecida, aceita de propósito: um array com um único objeto
  (`[{"resumo": "..."}]`) é lido como esse objeto, porque o recorte descarta os colchetes.
  O conteúdo é o esperado, então não há motivo para rejeitar.

### Próximos passos
- PR 4 (`feat/feedback-printer`): exibir o `Feedback` no terminal.

---

## 2026-12-01 — Base Maven alinhada ao CLAUDE.md

**PR:** #3 · **Branch:** `chore/maven-setup`

### O que mudou
- `pom.xml`:
  - `maven.compiler.release` 25 no lugar de `source`/`target`;
  - JUnit 6.0.3 via `junit-bom` (`junit-jupiter`, escopo `test`);
  - Jackson 3.1.5 (`tools.jackson.core:jackson-databind`);
  - `maven-compiler-plugin` 3.16.0 e `maven-surefire-plugin` 3.6.0 com versão fixada;
  - `maven-shade-plugin` 3.6.0 gerando `target/athena-revisor.jar` (`finalName`) com
    `Main-Class` no manifesto e as dependências dentro;
  - versões centralizadas em `<properties>`.
- Maven Wrapper 3.3.4 (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`),
  apontando para o Maven 3.10.0.
- `Main` movida de `br.com.athena` para `br.com.athena.revisor`. Agora tem
  `public static void main(String[] args)`, que delega para `run(args, out)`. Por enquanto
  só imprime a mensagem de uso; os comandos `install` e `review` vêm nos próximos PRs.
- `MainTest`: primeiro teste do projeto, escrito pelo subagent `junit-test-writer`.
- `.gitignore`: ignora `.idea/` inteiro, `.env`/`.env.*` (exceto `.env.example`) e
  `.athena/`. Os arquivos de `.idea/` saíram do repositório (continuam no disco).
- `CLAUDE.md`:
  - Stack: Java 25, Jackson 3, Maven pelo wrapper;
  - comandos trocados de `mvn` para `./mvnw`;
  - novas linhas em "Decisões registradas".
- Subagents `junit-test-writer` e `pr-checker`: `mvn test` trocado por `./mvnw test`.
- `docs/ROADMAP.md`: as dúvidas 1 a 4 foram marcadas como decididas.

### Decisões
- **Java 25 em vez de 21**
  - Alternativas consideradas: `release` 21 compilando com o JDK 25 (recomendação do
    Claude no roadmap).
  - Por quê: decisão do autor. O 25 é LTS e é o JDK usado no desenvolvimento. Consequência:
    quem for usar o revisor precisa de Java 25 ou mais novo para rodar o jar. O `CLAUDE.md`
    foi atualizado.
- **Jackson 3 em vez de 2**
  - Alternativas consideradas: Jackson 2 (`com.fasterxml.jackson`), ainda muito usado.
  - Por quê: decisão do autor. É a linha atual da biblioteca e as exceções são não
    checadas (`JacksonException`), o que simplifica o código. Atenção: o pacote é
    `tools.jackson`, e exemplos antigos da internet usam `com.fasterxml`.
- **Maven Wrapper versionado**
  - Alternativas consideradas: exigir o Maven instalado.
  - Por quê: decisão do autor. O `mvn` nem estava no PATH da máquina de desenvolvimento.
    Com o wrapper, `./mvnw` baixa a versão certa do Maven sozinho. Usamos o tipo
    `only-script`, sem o `maven-wrapper.jar` binário no repositório.
- **`.idea/` fora do repositório**
  - Alternativas consideradas: manter os 4 arquivos versionados.
  - Por quê: decisão do autor. São configurações pessoais da IDE (o `misc.xml` fixava o
    JDK local) e não fazem parte do projeto.
- **`maven-shade-plugin` para o jar executável**
  - Alternativas consideradas: `maven-assembly-plugin` (`jar-with-dependencies`).
  - Por quê: o shade gera um jar só, com o nome final controlado por `finalName`, e junta
    os arquivos `META-INF/services` das dependências. As assinaturas (`*.SF`, `*.DSA`,
    `*.RSA`) são removidas para o jar não ser rejeitado, e o manifesto das dependências
    é descartado: vale o gerado pelo shade.
- **`Main.run(args, out)` separado do `main`**
  - Alternativas consideradas: imprimir direto em `System.out` dentro do `main`.
  - Por quê: o teste passa um `PrintStream` próprio e confere a saída sem mexer no
    `System.out` global. O PR 10 vai usar o mesmo método para devolver o código de saída.
- **`.env` no `.gitignore` já neste PR**
  - Alternativas consideradas: esperar o PR do OpenRouter, que cria o `.env.example`.
  - Por quê: a chave da API não pode ir para o repositório nem por acidente, então é mais
    seguro ignorar o `.env` antes de alguém criá-lo.

### Processo com IA
- O autor respondeu às dúvidas 1 a 4 do roadmap: manter o Java 25, usar o Jackson 3, adotar
  o wrapper e retirar o `.idea/`. Na dúvida 1, ele não seguiu a recomendação do Claude
  (Java 21).
- O Claude conferiu que o PR #2 estava mergeado antes de criar a branch.
- O wrapper foi gerado com a distribuição do Maven que já estava no cache local, já que o
  `mvn` não estava no PATH.
- Os testes do `Main` foram escritos pelo subagent `junit-test-writer`, como manda o fluxo.
- Erro encontrado: a remoção do `.idea/` não entrou no commit que deveria. O
  `git commit -- <caminhos>` (usado para deixar o `.claude/settings.json` de fora) não
  registra a remoção de arquivos que continuam no disco e estão ignorados. A remoção foi
  feita num commit separado ("Stop tracking .idea directory"). Por isso o título do commit
  anterior ("Stop tracking IDE files and ignore .env and .athena") promete mais do que ele
  faz: ele só altera o `.gitignore`. O `pr-checker` apontou isso como sugestão.
- O Claude também trocou `mvn test` por `./mvnw test` nos subagents. Isso não estava no
  roadmap, mas sem a troca eles mandariam rodar um comando que não existe na máquina.

### Próximos passos
- Ajustar o `.claude/settings.json` (ainda fora do repositório) para permitir
  `./mvnw test` e `./mvnw package`, no PR extra `chore/claude-settings`.
- Seguir com os PRs 3, 5, 6 e 8 do roadmap, que agora só dependem desta base.

---

## 2026-12-01 — Roadmap de implementação e registro da estrutura Maven inicial

**PR:** #2 · **Branch:** `docs/roadmap`

### O que mudou
- Criado `docs/ROADMAP.md` com três partes:
  - as divergências entre o projeto atual e o `CLAUDE.md`;
  - o plano de implementação em 12 PRs, cada um com branch, objetivo, escopo, classes,
    testes previstos, dependências e decisões pendentes;
  - as dúvidas em aberto.
- Registro da estrutura Maven criada pelo autor no commit `64f9c4e` ("feat: create
  project"), que não tinha entrada neste DEVLOG:
  - `pom.xml` com `groupId` `br.com.athena`, `artifactId` `athena_revisor`, versão
    `1.0-SNAPSHOT`, `maven.compiler.source/target` 25 e codificação UTF-8. Não tem
    dependências nem plugins.
  - `src/main/java/br/com/athena/Main.java` com um `static void main()` vazio, no estilo
    de *main* simplificado (JEP 512: definitivo no Java 25, *preview* no 21), sem
    `String[] args`.
  - `.gitignore` no modelo do IntelliJ (Maven, IntelliJ, Eclipse, NetBeans, VS Code, macOS).
  - `.idea/` parcialmente versionado (`.gitignore`, `encodings.xml`, `misc.xml` com
    `JDK_25`, `vcs.xml`).
  - Sem Maven Wrapper. Existe uma pasta `.mvn/` vazia só na cópia local, que não é
    versionada (o git não guarda pastas vazias).
  - Ainda não existe `src/test/`.
- Divergências encontradas em relação ao `CLAUDE.md`. A lista completa está na seção 1 do
  roadmap; nada foi corrigido neste PR.
  - Java 25 no pom contra Java 21 no `CLAUDE.md`.
  - Faltam as dependências do JUnit 6 e do Jackson.
  - O pacote é `br.com.athena`, e não `br.com.athena.revisor`.
  - O `Main` não recebe argumentos.
  - Não há plugin para gerar o jar executável, e o nome do jar não seria
    `athena-revisor.jar`.
  - O `mvn` não está no PATH e não há wrapper.
  - O `.gitignore` não ignora `.env` nem `.athena/`.

### Decisões
- **Dividir a implementação em 12 PRs, ordenados pelas dependências entre as classes**
  - Alternativas consideradas: um PR grande com tudo; um PR por camada (todos os modelos,
    depois todos os serviços).
  - Por quê: PRs pequenos são mais fáceis de revisar e cada um entrega uma classe testada.
    Ordenar pelas dependências permite fazer em paralelo os PRs que só dependem da base
    Maven (modelo do feedback, `GitService`, `DiffFilter`, `OpenRouterClient`).
- **Registrar as divergências sem corrigi-las neste PR**
  - Alternativas consideradas: já ajustar o `pom.xml` e o pacote aqui.
  - Por quê: foi o pedido do autor. Além disso, várias correções dependem de decisões
    ainda abertas (Java 21 ou 25, Jackson 2 ou 3, wrapper), então este PR fica só com
    documentação e as correções vão para o PR 2 (`chore/maven-setup`).
- **`LlmClient` recebendo strings (`complete(system, user)`) no plano**
  - Alternativas consideradas: receber o record `Prompt` do `PromptBuilder`.
  - Por quê: o PR do OpenRouter não precisa esperar o PR do prompt. Os dois ficam
    independentes e só se encontram no `ReviewService`.
- **Nova classe `ReviewService` no plano, fora da estrutura do `CLAUDE.md`**
  - Alternativas consideradas: orquestrar o fluxo dentro do `Main`.
  - Por quê: o `CLAUDE.md` proíbe lógica de negócio no `Main`. O `CLAUDE.md` só será
    atualizado no PR que criar a classe (PR 10), quando a decisão for de fato tomada.
- **Testes do `OpenRouterClient` com servidor HTTP local da JDK**
  - Alternativas consideradas: Mockito sobre o `HttpClient`; uma subclasse fake de
    `HttpClient`.
  - Por quê: o `com.sun.net.httpserver.HttpServer` já vem na JDK, não precisa de
    dependência nova e testa a requisição HTTP de verdade, sem internet.

### Processo com IA
- O autor pediu ao Claude, em plan mode, três coisas antes de qualquer código: comparar a
  estrutura existente com o `CLAUDE.md`, montar um roadmap em PRs pequenos e listar dúvidas.
- O Claude leu `CLAUDE.md`, `DEVLOG.md`, `pom.xml`, `src/`, `.gitignore` e `.idea/`, e
  conferiu no cache local do Maven quais versões de JUnit, Jackson e plugins já estavam
  disponíveis.
- Antes de criar a branch, o Claude perguntou se devia esperar o merge do PR #1, porque os
  dois PRs mexem no topo do DEVLOG. O autor pediu para conferir: o PR #1 já estava
  mergeado, então a branch partiu da `main` atualizada.
- O plano foi aprovado pelo autor sem alterações.
- O `pr-checker` apontou um erro bloqueante na primeira versão desta entrada: a pasta
  `.mvn/` vazia foi listada como parte do commit `64f9c4e`, mas o git não versiona pastas
  vazias. Também pediu mais precisão sobre o *main* simplificado, que já existia como
  *preview* no Java 21. As duas coisas foram corrigidas aqui e no roadmap.
- O Claude incluiu recomendações para algumas dúvidas (Java 21, Jackson 3, wrapper, tirar
  o `.idea/`, encadear hooks existentes). São só sugestões: a decisão é do autor.

### Próximos passos
- O autor responder às dúvidas da seção 4 do roadmap, principalmente as quatro que
  bloqueiam o PR 2.
- PR 2 (`chore/maven-setup`): alinhar o build ao `CLAUDE.md`.

---

## 2026-12-01 — Subagents do projeto e uso no fluxo de PR

**PR:** #1 · **Branch:** `chore/subagents`

### O que mudou
- Adicionados três subagents do Claude Code em `.claude/agents/`:
  - `junit-test-writer.md`: escreve e roda os testes JUnit 6 de uma classe de produção,
    seguindo as regras de testes do CLAUDE.md (`@DisplayName` em português,
    Arrange / Act / Assert, casos de falha obrigatórios, fake de `LlmClient`, sem API real).
    Não altera código de produção: se achar um bug ou algo difícil de testar, só relata.
    Ferramentas: leitura, escrita e Bash (para rodar `mvn test`).
  - `prompt-evaluator.md`: avalia a qualidade pedagógica dos templates de
    `src/main/resources/prompts/` contra as regras do feedback educacional. Dá nota de 1 a 5
    em sete critérios (clareza, formato JSON, tom, explicação do porquê, priorização,
    comentário da mensagem do commit e robustez contra instruções escondidas no diff),
    simula como um iniciante leria o feedback de dois diffs de exemplo e sugere as três
    mudanças de maior impacto. Só lê arquivos; não edita.
  - `pr-checker.md`: revisor interno que confere a branch contra as regras do CLAUDE.md
    antes do push (testes, segurança da chave, regra do hook, arquitetura, convenções,
    dependências, branch e commits, DEVLOG, escopo) e responde com "PRONTO PARA PR" ou
    "PRECISA DE AJUSTES", separando problemas bloqueantes de sugestões. Não edita nada.
- `CLAUDE.md`: o fluxo de entrega passou a exigir o `junit-test-writer` para os testes de
  toda classe nova ou alterada, o `prompt-evaluator` quando templates de prompt mudarem e
  o `pr-checker` antes de todo push (novo passo 6), com correção dos problemas bloqueantes.
  O checklist do corpo do PR ganhou o item "`pr-checker` sem problemas bloqueantes".

### Decisões
- **Subagents em vez de instruções soltas no CLAUDE.md**
  - Alternativas consideradas: deixar as regras só no CLAUDE.md e confiar que a sessão
    principal as siga; usar skills.
  - Por quê: cada subagent roda com contexto próprio e foco em uma única tarefa, o que
    deixa a verificação mais independente de quem escreveu o código. Ficam versionados em
    `.claude/agents/`, então qualquer pessoa que clonar o repositório usa os mesmos.
- **Ferramentas mínimas para cada subagent**
  - Alternativas consideradas: dar acesso a todas as ferramentas.
  - Por quê: o `prompt-evaluator` só precisa ler; o `pr-checker` lê e roda comandos
    (git e `mvn test`), mas não edita; só o `junit-test-writer` escreve, e apenas testes.
    Separar quem aponta de quem corrige evita que o revisor "conserte" problemas em
    silêncio.
- **`pr-checker` como passo obrigatório antes do push**
  - Alternativas consideradas: rodar só quando houver dúvida; depender apenas da revisão
    do autor no PR.
  - Por quê: pega problemas do checklist (DEVLOG incompleto, commit fora do padrão,
    escopo) antes de o PR existir, poupando rodadas de revisão.
- **Nenhum subagent faz commit, push ou abre PR**
  - Alternativas consideradas: deixar o `junit-test-writer` commitar os testes.
  - Por quê: o fluxo de entrega continua centralizado na sessão principal, que é quem
    registra o DEVLOG e responde pelo PR.

### Processo com IA
- O autor escreveu os três subagents e pediu para versioná-los em `.claude/agents/` e
  incluir o uso deles no fluxo de PR do CLAUDE.md, com o propósito de cada um registrado
  aqui.
- Os arquivos estavam na raiz do repositório; o Claude os moveu para `.claude/agents/`
  com `git mv`.
- O Claude acrescentou o item do `pr-checker` ao checklist do corpo do PR, para que o
  passo novo fique visível na revisão.
- O `.claude/settings.json`, que também estava preparado para commit, ficou de fora deste
  PR para manter o escopo (vai em um PR próprio).

### Próximos passos
- Abrir um PR `chore/` com o `.claude/settings.json` (permissões do projeto).
- Usar o `prompt-evaluator` no primeiro template de prompt e registrar o resultado.

---

## 2026-12-01 — Definição inicial do projeto e do CLAUDE.md

**PR:** — (configuração inicial, antes do fluxo de PRs) · **Branch:** `main`

### O que mudou
- Criado o `CLAUDE.md` com objetivo, stack, arquitetura planejada, regras do feedback
  educacional, convenções de código e de testes, e fluxo de trabalho.
- Criado este `DEVLOG.md`.

### Decisões
- **Nome: Athena Revisor**
  - Alternativas consideradas: "Atena Revisor" (grafia em português).
  - Por quê: Atena é a deusa da sabedoria, o que combina com a proposta educacional, e
    "Revisor" diz o que a ferramenta faz. Observação: "Athena" já é usado por outros produtos
    de tecnologia (Amazon Athena, um framework do CERN e uma skill de revisão de PRs para
    Claude Code), então o diferencial a destacar é o foco em iniciantes.
- **Linguagem: Java 21 com Maven**
  - Alternativas consideradas: Python (proposta inicial do CLAUDE.md).
  - Por quê: escolha do autor do projeto. Java 21 é LTS e atende ao mínimo do JUnit 6.
- **Testes: JUnit 6 (Jupiter)**
  - Alternativas consideradas: JUnit 5.
  - Por quê: é a versão estável atual; a API de escrita dos testes é a mesma do JUnit 5.
- **LLM via OpenRouter**
  - Alternativas consideradas: usar o próprio Claude Code como revisor (modo headless);
    chamar a API de um provedor específico.
  - Por quê: o Claude Code é usado só como ferramenta de desenvolvimento. O OpenRouter
    permite trocar de modelo sem mudar código.
- **Hook `post-commit` em vez de `pre-commit`**
  - Alternativas consideradas: `pre-commit`, que pode bloquear o commit.
  - Por quê: o objetivo é ensinar, não bloquear o aluno. Falhas do revisor nunca podem
    atrapalhar o uso do git.
- **`HttpClient` da JDK**
  - Alternativas consideradas: OkHttp, Apache HttpClient.
  - Por quê: já vem no Java, uma dependência a menos.
- **Interface `LlmClient` entre o código e o OpenRouter**
  - Alternativas consideradas: chamar o OpenRouter diretamente das classes de negócio.
  - Por quê: permite testar tudo com uma implementação fake, sem rede e sem chave.
- **Toda modificação via Pull Request, com registro no DEVLOG**
  - Alternativas consideradas: commits direto na `main`.
  - Por quê: o autor revisa e aprova cada mudança feita com IA, e o DEVLOG documenta as
    decisões para a avaliação da disciplina.

### Processo com IA
- A escolha das ferramentas do Claude Code foi discutida com o Claude: CLAUDE.md, plan mode,
  hooks, subagents, skills e checkpoints.
- Primeiro foi sugerido usar o Claude Code também como motor do revisor. O autor corrigiu:
  o revisor usará um LLM via OpenRouter.
- O primeiro CLAUDE.md foi gerado em Python; o autor definiu Java e JUnit e o arquivo foi
  reescrito.
- O autor pediu para registrar todas as modificações neste DEVLOG e para entregar cada
  mudança por PR aberto com o GitHub CLI (`gh`).

### Próximos passos
- Criar o repositório no GitHub e autenticar o `gh` (`gh auth login`).
- Criar o `pom.xml` e a estrutura de pacotes (primeiro PR).
- Criar `.claude/settings.json` com as permissões do projeto.
