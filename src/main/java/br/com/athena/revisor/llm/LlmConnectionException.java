package br.com.athena.revisor.llm;

/**
 * Não foi possível falar com o LLM (erro de rede).
 */
public class LlmConnectionException extends LlmException {

    public LlmConnectionException(String message) {
        super(message);
    }

    public LlmConnectionException(String message, Throwable cause) {
        super(message, cause);
    }
}
