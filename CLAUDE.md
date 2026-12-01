# Athena Revisor

Ferramenta de linha de comando que analisa cada commit feito no repositório e gera um
feedback **educacional** sobre o que foi alterado, voltado para programadores iniciantes.
A análise é feita por um LLM acessado via **OpenRouter**.

Projeto da disciplina de Desenvolvimento Assistido por IA: o processo de desenvolvimento
(planos, decisões, correções) importa tanto quanto o código final.

## Stack

- Java 25
- Maven, sempre pelo Maven Wrapper (`./mvnw`): não é preciso ter o Maven instalado
- `java.net.http.HttpClient` (da JDK) para chamar o OpenRouter
- Jackson 3 (`tools.jackson`) para ler e escrever JSON
- JUnit 6 (Jupiter) para testes unitários; Mockito apenas quando um fake não bastar

## Comandos

```bash
./mvnw test                                     # rodar os testes
./mvnw package                                  # gerar target/athena-revisor.jar (com dependências)
java -jar target/athena-revisor.jar install     # instalar o git hook no repositório atual
java -jar target/athena-revisor.jar review      # revisar o último commit manualmente
```

## Arquitetura

Fluxo principal:

1. Um git hook `post-commit` chama `java -jar <caminho>/athena-revisor.jar review`.
2. O diff do commit é obtido com `git show HEAD` (tratar o primeiro commit do repositório,
   que não tem pai).
3. O diff é filtrado: arquivos binários e arquivos gerados (lockfiles, `target/`, etc.) são
   ignorados; diffs muito grandes são truncados com aviso.
4. O prompt é montado com o diff + a mensagem do commit + as instruções pedagógicas.
5. O OpenRouter é chamado e retorna o feedback em JSON.
6. O feedback é exibido no terminal e salvo em `.athena/historico/` (na raiz do repositório).

O `ReviewService` orquestra os passos 2 a 6; o `Main` só monta as dependências. Enquanto o
LLM responde, uma animação de espera aparece quando a saída é um terminal (ou quando o hook
passa `--terminal`). Commits de merge não são revisados.

Estrutura planejada (pacote base `br.com.athena.revisor`):

```
src/main/java/br/com/athena/revisor/
  Main.java                 # ponto de entrada; só interpreta argumentos e delega
  git/GitService.java       # leitura do diff e da mensagem do commit
  git/CommitSource.java     # interface: de onde vem o commit (GitService ou fake nos testes)
  git/CommitInfo.java       # record: hash, mensagem, diff do commit
  git/DiffFilter.java       # remove binários/arquivos gerados, trunca diffs grandes
  git/FilteredDiff.java     # record: diff filtrado + arquivos ignorados/omitidos
  prompt/PromptBuilder.java # montagem do prompt
  llm/LlmClient.java        # interface
  llm/OpenRouterClient.java # implementação do OpenRouter
  llm/OpenRouterConfig.java # record: chave, modelo (padrão num único lugar), endpoint, timeout
  llm/Llm*Exception.java    # falhas do LLM: sem chave, timeout, rede, HTTP, resposta inválida
  feedback/Feedback.java    # record com o resultado
  feedback/FeedbackParser.java
  feedback/FeedbackPrinter.java
  feedback/FeedbackHistory.java # salva cada feedback em .athena/historico/ (.md e .json)
  review/ReviewService.java # orquestra a revisão de um commit
  review/WaitingIndicator.java, review/ConsoleSpinner.java # animação de espera
src/main/resources/prompts/ # templates de prompt (texto, versionados)
src/test/java/...           # espelha a estrutura de main
src/test/resources/fixtures/ # diffs de exemplo
```

Cada classe tem uma responsabilidade. Só `OpenRouterClient` e `OpenRouterConfig` conhecem o OpenRouter; o resto
do código depende da interface `LlmClient`.

## OpenRouter

- Endpoint: `https://openrouter.ai/api/v1/chat/completions` (formato compatível com OpenAI).
- Configuração **somente** por variáveis de ambiente:
  - `OPENROUTER_API_KEY`: obrigatória
  - `OPENROUTER_MODEL`: modelo a usar (com um valor padrão definido em um único lugar)
- Nunca escrever a chave no código, em logs, em testes ou em mensagens de erro.
- Não ler nem editar `.env`. Se precisar de uma variável nova, documentar em `.env.example`.
- Tratar timeout, erro de rede, erro 4xx/5xx e resposta com JSON inválido.

## Regra crítica: o hook nunca quebra o commit

O commit já aconteceu quando o `post-commit` roda. Qualquer erro do revisor (sem chave,
sem internet, API fora do ar) deve gerar só um aviso curto e sair com código 0.
O `Main` captura todas as exceções (`Throwable`) no modo `review`, mostra um aviso curto e
sempre devolve 0.

## O feedback educacional

É o coração do produto. O LLM deve devolver JSON com:

- `resumo`: o que o commit faz, em linguagem simples
- `pontos_positivos`: o que foi bem feito (sempre pelo menos um, se houver)
- `sugestoes`: lista com `arquivo`, `linha` (opcional), `problema`, `por_que_importa`,
  `como_melhorar`
- `para_estudar`: conceitos relacionados para o aluno pesquisar

Regras de tom:

- Português, linguagem acessível; explicar termos técnicos na primeira vez que aparecem.
- Encorajador, nunca sarcástico ou condescendente.
- Explicar o **porquê**, não só apontar o erro.
- Priorizar: no máximo 3 a 5 sugestões, as mais importantes primeiro.
- Comentar também a mensagem do commit quando ela for vaga.

Os templates de prompt ficam em `src/main/resources/prompts/`. Mudanças no prompt devem ser
testadas com os diffs de exemplo em `src/test/resources/fixtures/`.

## Convenções de código

- Nomes de classes, métodos e variáveis em inglês; textos exibidos ao usuário em português.
- Use `record` para objetos de dados imutáveis (ex.: `Feedback`, `Suggestion`).
- Injeção de dependência pelo construtor (sem frameworks); nada de `new OpenRouterClient()`
  espalhado pelo código, só em `Main`.
- Métodos pequenos; sem lógica de negócio em `Main`.
- Erros esperados viram exceções próprias com mensagem clara, não stack traces para o usuário.
- Não usar `System.exit` fora de `Main`.

## Testes unitários (JUnit)

- Todo código novo em `src/main` vem com testes em `src/test`, na mesma tarefa.
- Uma classe de teste por classe de produção: `PromptBuilder` → `PromptBuilderTest`.
- Usar `@DisplayName` em português descrevendo o comportamento
  (ex.: `"retorna aviso quando a chave da API não está definida"`).
- Estrutura Arrange / Act / Assert, um comportamento por teste.
- `@ParameterizedTest` para rodar o mesmo teste sobre vários diffs de exemplo.
- `@TempDir` para testes que precisam de arquivos ou de um repositório git temporário.
- **Nunca chamar a API real nos testes.** Usar uma implementação fake de `LlmClient`.
- Cobrir os casos de falha: sem chave, timeout, erro HTTP, JSON inválido, primeiro commit,
  diff vazio, diff só com binários.
- `./mvnw test` precisa passar sem internet e sem `OPENROUTER_API_KEY` definida.

## Como trabalhar neste projeto

- Para mudanças com mais de um arquivo, apresentar um plano antes de editar.
- Rodar `./mvnw test` antes de considerar uma tarefa concluída.
- Não adicionar dependências ao `pom.xml` sem perguntar.
- Quando uma decisão de arquitetura mudar, atualizar este arquivo.

## Fluxo de entrega: toda modificação vai por Pull Request

Nenhuma alteração entra direto na `main`. Para cada tarefa:

1. Partir da `main` atualizada: `git checkout main && git pull`.
2. Criar uma branch com prefixo pelo tipo de mudança:
   `feat/`, `fix/`, `test/`, `refactor/`, `docs/`, `chore/` (ex.: `feat/openrouter-client`).
3. Implementar, com testes, e rodar `./mvnw test`.
   - Usar o subagent `junit-test-writer` para os testes de toda classe nova ou alterada.
   - Usar o subagent `prompt-evaluator` quando templates de prompt mudarem
     (`src/main/resources/prompts/`).
4. Registrar a entrada no `DEVLOG.md` (ver seção abaixo) **na mesma branch**.
5. Fazer commits pequenos, com mensagens **em inglês**, no imperativo, primeira linha com
   até ~72 caracteres (ex.: `Add binary file filter to diff`). Se precisar de detalhes,
   deixar uma linha em branco e explicar no corpo, também em inglês.
6. Rodar o subagent `pr-checker` antes de todo push e corrigir os problemas bloqueantes
   que ele apontar.
7. Enviar a branch e abrir o PR com o GitHub CLI:
   ```bash
   git push -u origin <branch>
   gh pr create --base main --title "<título>" --body "<descrição>"
   ```
8. Depois de abrir, adicionar o número do PR na entrada do `DEVLOG.md` (commit extra na
   mesma branch) e informar o link do PR ao usuário.
9. **Parar e aguardar a revisão.** Nunca fazer merge do PR; quem aprova e faz o merge é o
   usuário. Se o usuário pedir mudanças, aplicar na mesma branch e atualizar o DEVLOG.

Um PR por tarefa. Se a tarefa ficar grande demais, propor dividir em PRs menores.

Idiomas:

- Mensagens de commit e nomes de branch: **inglês**.
- Título e descrição do PR: **português**.
- DEVLOG.md: **português**.

Corpo do PR (em português):

```markdown
## O que foi feito
<resumo das mudanças>

## Decisões
<cada decisão tomada e o porquê; resumo do que está no DEVLOG>

## Como testar
<comandos e o que esperar>

## Checklist
- [ ] `./mvnw test` passando
- [ ] `pr-checker` sem problemas bloqueantes
- [ ] DEVLOG.md atualizado
- [ ] CLAUDE.md atualizado (se alguma decisão de arquitetura mudou)
```

## DEVLOG.md: registro de todas as modificações

Toda modificação gera uma entrada no `DEVLOG.md`, na raiz do repositório. Entradas novas
vão no **topo** do arquivo (mais recente primeiro). Toda decisão precisa ser explicada:
o que foi decidido, quais alternativas existiam e por que esta foi escolhida.

Formato de cada entrada:

```markdown
## AAAA-MM-DD — <título curto da mudança>

**PR:** #<número> · **Branch:** `<branch>`

### O que mudou
- <mudanças concretas: arquivos, classes, comportamentos>

### Decisões
- **<decisão>**
  - Alternativas consideradas: <opções>
  - Por quê: <justificativa>

### Processo com IA
- <o que foi pedido, o que o Claude propôs, o que o usuário ajustou ou rejeitou,
  erros encontrados e como foram corrigidos>

### Próximos passos
- <o que fica pendente>
```

Se não houve decisão relevante (ex.: correção de digitação), escrever "Nenhuma decisão
relevante" em vez de omitir a seção.

## Decisões registradas

Resumo das decisões que valem para o projeto todo. A explicação completa de cada uma
fica no `DEVLOG.md`.


- `post-commit` em vez de `pre-commit`: o objetivo é ensinar, não bloquear o aluno.
- OpenRouter em vez de um provedor fixo: permite trocar de modelo sem mudar código.
- `HttpClient` da JDK em vez de biblioteca HTTP: uma dependência a menos.
- Interface `LlmClient`: permite testar tudo sem rede e trocar de provedor no futuro.
- Java 25 (LTS) em vez de 21: é o JDK usado no desenvolvimento; o aluno precisa de Java 25+
  para rodar o jar.
- Jackson 3 em vez de 2: linha atual da biblioteca, com exceções não checadas.
- Maven Wrapper versionado: ninguém precisa instalar o Maven para compilar ou testar.
- Jar executável gerado pelo `maven-shade-plugin`, com as dependências dentro.
- Arquivos de IDE (`.idea/`) fora do repositório.
- Executável `git` (via `ProcessBuilder`) em vez de JGit: o aluno já tem o git, e o diff sai
  no formato que ele conhece. Leitura com prazo único de 10 s, para o hook nunca travar.
- Variáveis de ambiente lidas de um `Map` injetado (o `Main` passa `System.getenv()`), para os
  testes simularem "sem chave" em qualquer máquina.
