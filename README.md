# Athena Revisor

Revisor de commits para quem está aprendendo a programar. A cada commit, um git hook envia
as mudanças a um LLM via [OpenRouter](https://openrouter.ai) e mostra no terminal um
feedback educativo em português, explicando o porquê de cada sugestão.

## Sobre o projeto

O Athena Revisor é o projeto da disciplina **Desenvolvimento Assistido por IA**.

**Objetivo do produto:** ajudar programadores iniciantes a aprender com o próprio código.
Em vez de só apontar erros, o revisor explica o que o commit faz, reconhece o que foi bem
feito, sugere melhorias dizendo por que elas importam e indica conceitos para estudar. A
mensagem do commit também é comentada quando está vaga.

**Objetivo na disciplina:** o projeto inteiro foi desenvolvido com o
[Claude Code](https://claude.com/claude-code), e o processo importa tanto quanto o código
final. Por isso tudo fica registrado no repositório:

- [`CLAUDE.md`](CLAUDE.md): as regras que a IA segue no projeto (arquitetura, convenções,
  testes e fluxo de entrega);
- [`DEVLOG.md`](DEVLOG.md): cada mudança, as decisões tomadas, as alternativas
  consideradas e o que a IA propôs, errou ou teve corrigido pelo autor;
- [`docs/ROADMAP.md`](docs/ROADMAP.md): o plano de implementação em PRs pequenos;
- [`.claude/agents/`](.claude/agents): subagents que escrevem os testes, avaliam o prompt
  e conferem cada PR antes do envio.

Toda mudança entra por Pull Request, revisado e aprovado pelo autor.

## Como funciona

```
git commit
   │
   ▼
hook post-commit ──► java -jar athena-revisor.jar review
                        │
                        ├─ lê o commit com o git (o primeiro commit também funciona)
                        ├─ ignora binários e arquivos gerados (lockfiles, target/, node_modules/...)
                        ├─ reduz diffs muito grandes e avisa o aluno
                        ├─ monta o prompt com o diff e a mensagem do commit
                        ├─ chama o LLM pelo OpenRouter (com uma animação de espera)
                        └─ mostra o feedback e salva em .athena/historico/
```

- O hook é `post-commit`: o commit já foi feito quando a revisão começa. O objetivo é
  ensinar, não bloquear.
- **O revisor nunca quebra o commit.** Sem chave, sem internet ou com a API fora do ar, ele
  mostra um aviso curto e sai normalmente.
- Commits de merge não são revisados, porque o conteúdo deles já foi revisado commit a
  commit na branch de origem.

## Exemplo de saída

Exemplo ilustrativo, resumido, de um commit com a mensagem `update`:

```
Athena Revisor — feedback do seu commit
=======================================

Resumo
  O commit cria o arquivo Calc.java, um programa que recebe dois números pela linha de
  comando e imprime a divisão do primeiro pelo segundo.

Pontos positivos
  + O programa é curto e faz exatamente o que se propõe.

Sugestões
  1. Calc.java:5
     Problema: a divisão x / y é feita sem verificar se y é zero.
     Por que importa: se o segundo número for 0, o programa termina com uma exceção
                      (um erro que interrompe a execução) em vez de avisar o usuário.
     Como melhorar: verifique se y é zero antes de dividir e mostre uma mensagem clara.

  2. Geral (commit como um todo)
     Problema: a mensagem "update" não diz o que mudou.
     Por que importa: quem lê o histórico depois não sabe o que este commit fez.
     Como melhorar: descreva a mudança, por exemplo "Cria calculadora de divisão pela linha de comando".

Para estudar
  - Tratamento de exceções (try/catch)
  - Validação de entrada de dados
  - Boas mensagens de commit
```

Cada feedback também é salvo em `.athena/historico/`, na raiz do repositório, em dois
arquivos com o mesmo nome: um `.md` para reler e um `.json` com os dados.

## Requisitos

- Java 25 ou mais novo
- git
- Uma chave do OpenRouter ([criar chave](https://openrouter.ai/keys))

O Maven não precisa estar instalado: o projeto usa o Maven Wrapper (`./mvnw`).

## Instalação

1. Gere o jar:

   ```bash
   git clone git@github.com:yurifilgueira/athena_revisor.git
   cd athena_revisor
   ./mvnw package
   ```

   O resultado é `target/athena-revisor.jar`, com todas as dependências dentro.

2. Instale o hook no repositório que você quer revisar.

   O comando `install` ainda está em desenvolvimento. Até ele chegar, crie o hook à mão,
   trocando o caminho do jar:

   ```bash
   cd <seu-repositório>
   HOOK="$(git rev-parse --git-path hooks)/post-commit"
   [ -e "$HOOK" ] && echo "Já existe um post-commit em $HOOK: não sobrescreva, veja abaixo."
   ```

   Se não existir um hook, crie-o:

   ```bash
   cat > "$HOOK" <<'EOF'
   #!/bin/sh
   T=""; [ -t 2 ] && T="--terminal"
   java -jar /caminho/para/athena-revisor.jar review $T || true
   EOF
   chmod +x "$HOOK"
   ```

   Se já existir, não o apague: acrescente ao final dele só as duas últimas linhas do
   script acima (a do `T=` e a do `java`).

   O `git rev-parse --git-path hooks` encontra a pasta certa dos hooks, mesmo com
   `core.hooksPath` configurado ou dentro de um worktree. O `--terminal` liga a animação e
   as cores quando o commit é feito num terminal (defina `NO_COLOR` para desligar as
   cores). O `|| true` garante que o commit nunca seja afetado.

3. Ignore o histórico no repositório revisado. Os feedbacks ficam em `.athena/historico/`,
   que aparece como pasta não rastreada no `git status`. Se não quiser versioná-los:

   ```bash
   echo ".athena/" >> .gitignore
   ```

## Configuração

A configuração é feita **somente** por variáveis de ambiente:

| Variável | Obrigatória | O que faz |
|----------|-------------|-----------|
| `OPENROUTER_API_KEY` | sim | chave da API do OpenRouter |
| `OPENROUTER_MODEL` | não | modelo a usar; o padrão é `google/gemma-4-31b-it:free` |

```bash
export OPENROUTER_API_KEY=<sua chave>
export OPENROUTER_MODEL=nvidia/nemotron-3.5-super-vl:free   # Recomendado usar este modelo para maior estabilidade
```

O hook roda dentro do `git commit` e herda as variáveis do terminal onde o commit foi
feito. Se preferir guardar a chave num arquivo `.env`, carregue-o no terminal antes de
usar, porque o revisor não lê o `.env` sozinho:

```bash
set -a; source .env; set +a
```

Nunca coloque a chave no código nem faça commit do `.env`.

## Uso

```bash
git commit -m "Add input validation"   # com o hook instalado, o feedback aparece em seguida
java -jar /caminho/para/athena-revisor.jar review   # revisa o último commit manualmente
```

## Solução de problemas

| Aviso | O que fazer |
|-------|-------------|
| `OPENROUTER_API_KEY não está definida` | exporte a chave no terminal (veja Configuração) |
| `erro 401` ou `erro 403` (chave recusada) | confira se a `OPENROUTER_API_KEY` está certa e ativa |
| `erro 402` (sem créditos) | a conta precisa de créditos para usar modelos pagos; use um modelo `:free` ou adicione créditos |
| `erro 429: limite de uso atingido` | os modelos gratuitos têm cota compartilhada; espere alguns minutos ou troque de modelo com `OPENROUTER_MODEL` |
| `erro 400` ou `erro 404` (modelo não encontrado) | o nome do modelo está errado ou ele saiu do ar (comum nos gratuitos); escolha outro em [openrouter.ai/models](https://openrouter.ai/models) |
| `não respondeu em 60 segundos` | o modelo está lento; tente de novo ou troque de modelo |
| `Não foi possível conectar ao OpenRouter` | verifique a internet; o revisor desiste depois de 10 segundos sem conexão |
| `java: command not found` no hook | coloque o Java 25 no `PATH` ou use o caminho completo do `java` no script do hook |
| `nada para revisar neste commit` | o commit está vazio ou só tem binários e arquivos gerados, então não há código para revisar |

## Desenvolvimento

```bash
./mvnw test      # roda os testes (sem internet e sem chave da API)
./mvnw package   # gera target/athena-revisor.jar
```

- Java 25, Maven Wrapper, `HttpClient` da JDK e Jackson 3.
- Testes com JUnit 6. A API real nunca é chamada nos testes: eles usam um `LlmClient` falso
  e um servidor HTTP local.
- O código fica em `br.com.athena.revisor`, com um pacote por responsabilidade (`git`,
  `prompt`, `llm`, `feedback`, `review`). Os templates do prompt ficam em
  `src/main/resources/prompts/`.

Os detalhes de arquitetura e as convenções estão no [`CLAUDE.md`](CLAUDE.md).

## Status

Pronto: leitura do commit, filtro do diff, prompt, cliente do OpenRouter, exibição,
histórico e o comando `review`.

Em andamento: o comando `install`, que vai instalar o hook automaticamente (encadeando um
`post-commit` que já exista).

## Licença

[MIT](LICENSE)
