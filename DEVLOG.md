# DEVLOG — Athena Revisor

Registro de todas as modificações do projeto e das decisões tomadas.
Entradas mais recentes no topo. Formato descrito no `CLAUDE.md`.

---

## 2026-12-01 — Subagents do projeto e uso no fluxo de PR

**PR:** #<a definir> · **Branch:** `chore/subagents`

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
