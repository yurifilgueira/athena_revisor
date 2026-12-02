# Roadmap — Athena Revisor

Plano para implementar o Athena Revisor do zero até ele funcionar como hook `post-commit`,
dividido em PRs pequenos. Cada PR segue o fluxo de entrega do `CLAUDE.md`:

- branch própria, testes e entrada no `DEVLOG.md`;
- `junit-test-writer` para os testes de toda classe nova ou alterada;
- `prompt-evaluator` quando os templates de prompt mudarem;
- `pr-checker` antes do push.

Este documento é um plano: ele muda conforme as decisões forem tomadas. Cada mudança no
roadmap é registrada no `DEVLOG.md`.

---

## 1. Estado atual e divergências com o CLAUDE.md

O esqueleto do projeto foi criado no commit `64f9c4e`. Comparado com o `CLAUDE.md`:

| # | Item | Como está | O que o CLAUDE.md pede |
|---|------|-----------|------------------------|
| 1 | Versão do Java | `pom.xml`: `maven.compiler.source/target` = **25**; `.idea/misc.xml` com `JDK_25`; o JDK instalado é o 25 | Java **21** |
| 2 | Configuração do compilador | `source`/`target` | (boa prática) `maven.compiler.release`, que também confere se a API usada existe na versão alvo |
| 3 | JUnit 6 | nenhuma dependência de teste, sem `src/test/`, surefire sem versão fixada | JUnit 6 (Jupiter), testes em `src/test` |
| 4 | Jackson | ausente | Jackson para ler e escrever JSON |
| 5 | Pacote | `br.com.athena` (onde está o `Main.java`) | `br.com.athena.revisor` |
| 6 | `Main` | `static void main()` sem `String[] args` e não público (*main* simplificado, JEP 512: definitivo no Java 25, *preview* no 21) | precisa receber os comandos `install` e `review`; não compila em Java 21 sem `--enable-preview` |
| 7 | Jar executável | sem plugin shade/assembly e sem `Main-Class` no manifesto; o jar se chamaria `athena_revisor-1.0-SNAPSHOT.jar` | `target/athena-revisor.jar` com as dependências dentro |
| 8 | Maven | `mvn` fora do PATH da máquina de desenvolvimento; sem Maven Wrapper (existe uma pasta `.mvn/` vazia só na cópia local, não versionada; o `.gitignore` já prevê o `maven-wrapper.jar`) | os comandos documentados usam `mvn` |
| 9 | `.gitignore` | sem `.env` e sem `.athena/` | a chave fica em `.env`, que nunca pode ir para o repositório |
| 10 | `.idea/` | 4 arquivos versionados; `misc.xml` fixa o JDK 25 | o CLAUDE.md não fala de IDE; arquivos de IDE costumam ficar fora do repositório |
| 11 | Pastas planejadas | não existem `src/main/resources/prompts/`, `src/test/resources/fixtures/` nem `.env.example` | esperado: elas nascem nos PRs deste roadmap |
| 12 | `.claude/settings.json` | preparado localmente, ainda sem PR; permite `Bash(mvn test)` | se o projeto adotar o `./mvnw`, as permissões mudam |

Os itens 1 a 9 são resolvidos no PR 2. Os itens 10 e 12 dependem de decisão (ver dúvidas).
O item 11 é o caminho natural do roadmap.

---

## 2. Visão geral

```
PR1 docs ─► PR2 base Maven ─┬─► PR3 modelo/parser ─┬─► PR4 printer ─────┐
                            │                      └─► PR9 histórico ───┤
                            ├─► PR5 GitService ─────────────────────────┤
                            ├─► PR6 DiffFilter ─► PR7 PromptBuilder ────┼─► PR10 review ─► PR11 install ─► PR12 README
                            └─► PR8 OpenRouterClient ───────────────────┘
(extra, a qualquer momento: chore/claude-settings)
```

| PR | Branch | Entrega | Depende de |
|----|--------|---------|------------|
| 1 | `docs/roadmap` | este roadmap + registro da estrutura Maven | — |
| 2 | `chore/maven-setup` | build alinhado ao CLAUDE.md | 1 |
| 3 | `feat/feedback-model` | `Feedback`, `Suggestion`, `FeedbackParser` | 2 |
| 4 | `feat/feedback-printer` | exibição no terminal | 3 |
| 5 | `feat/git-service` | leitura do commit atual | 2 |
| 6 | `feat/diff-filter` | filtro de binários/gerados e truncamento | 2 |
| 7 | `feat/prompt-builder` | templates e montagem do prompt | 6 |
| 8 | `feat/openrouter-client` | `LlmClient` + `OpenRouterClient` | 2 |
| 9 | `feat/feedback-history` | histórico em `.athena/historico/` | 3 |
| 10 | `feat/review-command` | comando `review` de ponta a ponta | 4, 5, 7, 8, 9 |
| 11 | `feat/install-command` | comando `install` (hook `post-commit`) | 10 |
| 12 | `docs/usage-guide` | README e teste manual de ponta a ponta | 11 |

Os PRs 3, 5, 6 e 8 só dependem do PR 2 e podem ser feitos em qualquer ordem.

---

## 3. PRs

### PR 1 — `docs/roadmap`

- **Objetivo:** criar este `docs/ROADMAP.md` e registrar no `DEVLOG.md` a estrutura Maven
  existente e as divergências da seção 1.
- **Fora do escopo:** qualquer mudança em `pom.xml` ou em `src/`.
- **Classes:** nenhuma.
- **Testes:** nenhum novo; `mvn test` continua passando.
- **Depende de:** nada.
- **Decisões:** aprovar o roadmap.

### PR 2 — `chore/maven-setup`

- **Objetivo:** deixar o build como o `CLAUDE.md` descreve:
  - versão do Java via `maven.compiler.release`;
  - JUnit 6 via BOM, com escopo `test`;
  - Jackson;
  - `maven-compiler-plugin` e `maven-surefire-plugin` com versão fixada;
  - `maven-shade-plugin` com `Main-Class` e `finalName` = `athena-revisor`;
  - Maven Wrapper (`mvnw`);
  - pacote `br.com.athena.revisor`;
  - `Main` com `public static void main(String[] args)`;
  - `.gitignore` com `.env` e `.athena/`.
- **Fora do escopo:** qualquer lógica de revisão; Mockito (só entra no PR que precisar).
- **Classes:** `Main` movida para `br.com.athena.revisor`; por enquanto só imprime a
  mensagem de uso.
- **Testes:** `MainTest`, "exibe mensagem de uso quando não recebe argumentos". O objetivo é
  provar que JUnit e surefire rodam de verdade.
- **Depende de:** PR 1.
- **Decisões:**
  - Java 21 ou 25.
  - Jackson 2 (`com.fasterxml.jackson`) ou 3 (`tools.jackson`).
  - Shade ou assembly.
  - Adotar o wrapper.
  - Manter `.idea/` versionado.
  - Autorizar as dependências, como manda o `CLAUDE.md`.

  Versões já disponíveis no cache local do Maven: JUnit 6.0.3, Jackson 3.1.5, shade 3.6.0,
  surefire 3.6.0, compiler 3.16.0.

### PR 3 — `feat/feedback-model`

- **Objetivo:** records `Feedback` e `Suggestion` e o `FeedbackParser`, que transforma o
  texto devolvido pelo LLM em `Feedback`.
- **Fora do escopo:** exibir e salvar o feedback.
- **Classes:** `feedback/Feedback`, `feedback/Suggestion`, `feedback/FeedbackParser`,
  `feedback/FeedbackParseException`.
- **Testes (`FeedbackParserTest`):**
  - JSON completo;
  - sugestão sem `linha`;
  - JSON dentro de um bloco ```` ```json ````;
  - campos extras ignorados;
  - listas vazias;
  - **JSON inválido** → exceção com mensagem clara;
  - campo obrigatório (`resumo`) ausente → exceção;
  - texto vazio → exceção;
  - mais de 5 sugestões (aceitar ou cortar, conforme a decisão).
- **Depende de:** PR 2.
- **Decisões:**
  - Mapear os campos do JSON em português (`por_que_importa`) para nomes em inglês nos
    records.
  - Quais campos são obrigatórios e quais viram lista vazia.
  - Aceitar ou não JSON envolto em markdown.
  - Cortar ou não as sugestões além de 5.

### PR 4 — `feat/feedback-printer`

- **Objetivo:** `FeedbackPrinter` formata o feedback para o terminal. Recebe um
  `PrintStream` no construtor.
- **Fora do escopo:** cores configuráveis e paginação.
- **Classes:** `feedback/FeedbackPrinter`.
- **Testes:**
  - imprime as quatro seções;
  - omite a linha quando a sugestão não tem `linha`;
  - mensagem amigável quando não há sugestões;
  - não quebra com campos vazios;
  - preserva a acentuação (UTF-8).
- **Depende de:** PR 3.
- **Decisões:**
  - Usar cores ANSI (e desligá-las quando a saída não for um terminal).
  - Largura e quebra de linha.
  - Usar ou não emojis.

### PR 5 — `feat/git-service`

- **Objetivo:** `GitService` lê o commit atual (hash, mensagem e diff) com `git show HEAD`
  via `ProcessBuilder`. O diretório de trabalho é injetado.
- **Fora do escopo:** filtrar o diff e instalar o hook.
- **Classes:** `git/GitService`, `git/CommitInfo` (record), `git/GitException`.
- **Testes (`@TempDir` + `git init` real, sem rede):**
  - commit normal;
  - **primeiro commit** (sem pai) traz o diff completo;
  - repositório sem nenhum commit → exceção clara;
  - diretório fora de um repositório → exceção;
  - mensagem com várias linhas e acentos;
  - commit só com binário traz o marcador `Binary files ... differ`;
  - commit de merge.
- **Depende de:** PR 2.
- **Decisões:**
  - Usar o `git` real nos testes (exige git instalado) ou um executor de comandos fake.
  - O que fazer com commits de merge.
  - Timeout do processo `git`.

### PR 6 — `feat/diff-filter`

- **Objetivo:** `DiffFilter` divide o diff por arquivo, remove binários e arquivos gerados
  e trunca diffs grandes com aviso.
- **Fora do escopo:** montar o prompt.
- **Classes:** `git/DiffFilter`, `git/FilteredDiff` (record com o conteúdo, os arquivos
  ignorados e se houve truncamento).
- **Fixtures novas em `src/test/resources/fixtures/`:** alteração Java simples, só
  binários, código + lockfile, arquivo em `target/`, diff gigante, diff vazio, primeiro
  commit, renomeação, arquivo apagado.
- **Testes (`@ParameterizedTest` sobre as fixtures):**
  - binários removidos e listados;
  - lockfiles (`package-lock.json`, `yarn.lock`, `pnpm-lock.yaml`, `poetry.lock`,
    `Cargo.lock`…) e pastas geradas (`target/`, `build/`, `dist/`, `node_modules/`)
    removidos;
  - **diff vazio** → resultado vazio;
  - **diff só com binários** → resultado vazio com a lista de ignorados;
  - diff acima do limite → truncado e marcado;
  - diff abaixo do limite → intacto.
- **Depende de:** PR 2.
- **Decisões:**
  - Limite do diff: em caracteres ou linhas, e o valor.
  - Estratégia de corte: por arquivo inteiro ou corte global.
  - Lista de padrões de arquivos gerados, e se ela é configurável.

### PR 7 — `feat/prompt-builder`

- **Objetivo:** templates de prompt e `PromptBuilder`, que junta as instruções
  pedagógicas, a mensagem do commit e o diff filtrado.
- **Fora do escopo:** chamar o LLM.
- **Classes e arquivos:** `prompt/PromptBuilder`, `prompt/Prompt` (record com a mensagem de
  sistema e a do usuário), `prompt/PromptTemplateException`;
  `src/main/resources/prompts/system.md` e `user.md`.
- **Testes:**
  - o diff fica entre delimitadores;
  - a mensagem do commit é incluída;
  - aviso de truncamento só quando o diff foi truncado;
  - os arquivos ignorados são mencionados;
  - nenhum placeholder sobra;
  - template ausente → exceção;
  - `@ParameterizedTest` com todas as fixtures.
- **Depende de:** PR 6 (usa `FilteredDiff`).
- **Decisões:**
  - Formato dos placeholders (ex.: `{{diff}}`).
  - Instruções em português ou inglês (a saída é sempre em português).
  - Como blindar o prompt contra instruções escondidas no código analisado.
  - Rodar o `prompt-evaluator` antes do push.

### PR 8 — `feat/openrouter-client`

- **Objetivo:** interface `LlmClient` e `OpenRouterClient`, que usa o `HttpClient` da JDK.
- **Fora do escopo:** montar o prompt e interpretar o feedback.
- **Classes e arquivos:**
  - `llm/LlmClient`, com `String complete(String system, String user)`, para não depender
    do PR 7;
  - `llm/OpenRouterClient`;
  - `llm/OpenRouterConfig`, que lê as variáveis de ambiente de um `Map` injetado; o modelo
    padrão fica definido só ali;
  - `llm/LlmException` e subclasses;
  - `.env.example`.
- **Testes:** os testes usam um servidor HTTP local (`com.sun.net.httpserver.HttpServer`,
  da própria JDK), sem acesso à internet.
  - **sem chave** → exceção;
  - modelo padrão quando `OPENROUTER_MODEL` não está definida;
  - corpo da requisição com o modelo e as mensagens;
  - cabeçalho `Authorization` presente, com uma chave fictícia;
  - **erro 401, 429 e 500** → exceções distintas;
  - **timeout** e **erro de rede** → exceção;
  - **resposta com JSON inválido** e `choices` vazio → exceção;
  - nenhuma mensagem de erro contém a chave.

  O PR também cria o `FakeLlmClient` em `src/test`, usado pelos PRs seguintes.
- **Depende de:** PR 2.
- **Decisões:**
  - Modelo padrão.
  - Valor do timeout.
  - Usar `response_format: json_object`.
  - Tentar de novo (*retry*) ou não.
  - Enviar os cabeçalhos opcionais `HTTP-Referer` e `X-Title`.

### PR 9 — `feat/feedback-history`

- **Objetivo:** salvar cada feedback em `.athena/historico/`.
- **Fora do escopo:** listar ou consultar o histórico.
- **Classes:** `feedback/FeedbackHistory`, com um `Clock` injetado para que os nomes dos
  arquivos sejam previsíveis nos testes. A classe não está na estrutura planejada, então o
  `CLAUDE.md` é atualizado.
- **Testes (`@TempDir`):**
  - cria a pasta se ela não existir;
  - nome do arquivo com data e hash curto do commit;
  - o conteúdo relido é igual ao feedback salvo;
  - dois feedbacks no mesmo segundo não se sobrescrevem;
  - falha de escrita → exceção própria.
- **Depende de:** PR 3.
- **Decisões (tomadas):**
  - Formato do histórico: Markdown e JSON (decisão do autor).
  - A mensagem do commit e o modelo usado também são guardados.

### PR 10 — `feat/review-command`

- **Objetivo:** fluxo completo do comando `review`. O `ReviewService` orquestra:
  Git → filtro → prompt → LLM → parser → impressão + histórico. O `Main` só monta as
  dependências e captura todas as exceções no modo `review`.
- **Fora do escopo:** instalar o hook.
- **Classes:**
  - `review/ReviewService`, nova. Tira a lógica do `Main`, então o `CLAUDE.md` é
    atualizado.
  - `Main`, com um método `run(args)` que devolve o código de saída; o `main` chama
    `System.exit` com esse valor, o que facilita testar.
  - Animação de espera enquanto o LLM responde (decisão do autor: hook síncrono com
    animação). Só aparece quando a saída é um terminal.
- **Testes:**
  - fluxo feliz com `FakeLlmClient`: imprime e salva;
  - a animação de espera para quando a resposta chega ou quando há erro;
  - **diff vazio** e **diff só com binários** → aviso, sem chamar o LLM;
  - **primeiro commit** → revisado normalmente;
  - **sem chave**, **timeout**, **erro HTTP** e **JSON inválido** → aviso curto e código 0;
  - argumento desconhecido → mensagem de uso;
  - `review` nunca deixa escapar uma exceção.
- **Depende de:** PRs 4, 5, 7, 8 e 9.
- **Decisões:**
  - Texto dos avisos.
  - Com diff truncado, avisar o aluno ou só o LLM.
  - Transformar o `GitService` em interface para os testes, ou usar um repositório real em
    `@TempDir`.

### PR 11 — `feat/install-command`

- **Objetivo:** o comando `install` grava o hook `post-commit` no repositório atual.
- **Fora do escopo:** `uninstall`; Windows nativo (só via Git Bash).
- **Classes:** `git/HookInstaller`; o `Main` ganha o comando `install`.
- **Testes (`@TempDir` + `git init`):**
  - cria o hook com permissão de execução;
  - o script aponta para o caminho absoluto do jar;
  - respeita `core.hooksPath`;
  - um hook já existente não é apagado (conforme a decisão);
  - fora de um repositório git → erro claro;
  - o script termina com `|| true`, para nunca quebrar o commit;
  - rodar o `install` duas vezes não duplica a chamada;
  - pergunta se deve adicionar `.athena/` ao `.gitignore` e respeita a resposta (sim/não;
    entrada vazia ou fechada não altera nada).
- **Depende de:** PR 10.
- **Decisões tomadas pelo autor:**
  - Hook síncrono (o terminal espera o LLM), com animação de espera (PR 10).
  - Um `post-commit` existente é encadeado, não apagado.
  - O `install` pergunta ao usuário se deve adicionar `.athena/` ao `.gitignore`.
- **Decisão em aberto:** como descobrir o caminho do jar.

### PR 12 — `docs/usage-guide`

- **Objetivo:** `README.md` com instalação, variáveis de ambiente, exemplo de saída e
  solução de problemas, mais um teste manual de ponta a ponta registrado no `DEVLOG.md`.
  O teste usa o jar real, um repositório de teste e o OpenRouter real.
- **Fora do escopo:** novas funcionalidades.
- **Classes:** nenhuma.
- **Testes:** roteiro manual documentado.
- **Depende de:** PR 11.
- **Decisões:**
  - O que mostrar como exemplo.
  - Publicar ou não um release com o jar no GitHub.

### Extra — `chore/claude-settings` (a qualquer momento)

Versionar o `.claude/settings.json` com as permissões do projeto. Se o wrapper for
adotado, ajustar para `Bash(./mvnw test)`.

### Depois do roadmap (fora do escopo)

Ajuste fino do prompt com feedbacks reais, comando `uninstall`, arquivo de configuração e
outros provedores de LLM.

---

## 4. Dúvidas em aberto

Precisam de resposta antes do PR indicado.

| # | Dúvida | Antes do PR | Recomendação / decisão |
|---|--------|-------------|--------------|
| 1 | **Java 21 ou 25?** O pom e o JDK instalado estão em 25; o `CLAUDE.md` diz 21. | 2 | **Decidido (PR 2): Java 25.** A recomendação era 21; o autor manteve o 25. |
| 2 | **Jackson 2 ou 3?** | 2 | **Decidido (PR 2): Jackson 3.** |
| 3 | **Adotar o Maven Wrapper (`mvnw`)?** | 2 | **Decidido (PR 2): sim.** |
| 4 | **`.idea/` continua versionado?** | 2 | **Decidido (PR 2): retirado e ignorado.** |
| 5 | **Hook síncrono ou em segundo plano?** Síncrono mostra o feedback na hora, mas trava o terminal enquanto o LLM responde. | 10 / 11 | **Decidido pelo autor:** síncrono, com uma animação de espera enquanto o LLM responde (PR 10). |
| 6 | **Modelo padrão do OpenRouter?** Há restrição de custo (modelo gratuito)? | 8 | **Decidido pelo autor:** um modelo gratuito durante os testes; depois, um modelo barato e bom. Padrão atual (PR 8): `google/gemma-4-31b-it:free`. |
| 7 | **Histórico em JSON, Markdown ou ambos?** O `install` deve pôr `.athena/` no `.gitignore` do aluno? | 9 / 11 | **Decidido pelo autor:** Markdown e JSON (PR 9); o `install` pergunta ao usuário se deve adicionar `.athena/` ao `.gitignore` (PR 11). |
| 8 | **`post-commit` já existente:** sobrescrever, encadear ou abortar? | 11 | **Decidido pelo autor:** encadear, sem apagar o hook do aluno. |
| 9 | **Limite do tamanho do diff?** | 6 | **Proposto (PR 6):** 20 mil caracteres, mantendo arquivos inteiros. Aguardando revisão do autor. |
| 10 | **Commits de merge e `--amend`** também disparam o hook: revisar ou pular? | 5 / 10 | **Proposto (PR 10):** pular merges (com aviso); revisar `--amend` normalmente (gera um feedback novo). Aguardando revisão do autor. |
| 11 | **Sistemas suportados:** só Linux/macOS, ou também Windows (Git Bash)? | 11 | — |
| 12 | **Cores no terminal?** | 4 | **Proposto (PR 4):** cores ANSI ligadas/desligadas por quem cria o printer; o `Main` liga só em terminal e sem `NO_COLOR` (PR 10). Aguardando revisão do autor. |
