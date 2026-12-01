package br.com.athena.revisor.git;

/**
 * Dados do commit que será revisado.
 *
 * @param hash        hash completo do commit
 * @param message     mensagem do commit, sem espaços nas pontas
 * @param diff        diff do commit em formato unificado ({@code git show}); vazio quando o
 *                    commit não altera arquivos
 * @param mergeCommit se o commit tem mais de um pai (commit de merge)
 */
public record CommitInfo(String hash, String message, String diff, boolean mergeCommit) {

    /** Os 7 primeiros caracteres do hash, como o git mostra. */
    public String shortHash() {
        return hash.length() <= 7 ? hash : hash.substring(0, 7);
    }
}
