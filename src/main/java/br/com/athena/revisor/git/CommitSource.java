package br.com.athena.revisor.git;

/**
 * De onde vem o commit a revisar. Permite testar a revisão sem um repositório git.
 */
public interface CommitSource {

    /** Lê o commit atual (HEAD). */
    CommitInfo readHeadCommit();
}
