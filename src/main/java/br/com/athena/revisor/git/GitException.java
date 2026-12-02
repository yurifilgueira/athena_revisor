package br.com.athena.revisor.git;

/**
 * Falha ao consultar o repositório git (fora de um repositório, sem commits, git ausente,
 * comando que demorou demais).
 */
public class GitException extends RuntimeException {

    public GitException(String message) {
        super(message);
    }

    public GitException(String message, Throwable cause) {
        super(message, cause);
    }
}
