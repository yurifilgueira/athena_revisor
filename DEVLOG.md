# DEVLOG — Athena Revisor

Registro de todas as modificações do projeto e das decisões tomadas.
Entradas mais recentes no topo. Formato descrito no `CLAUDE.md`.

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
