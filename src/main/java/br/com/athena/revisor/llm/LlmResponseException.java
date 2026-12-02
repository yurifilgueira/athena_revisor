package br.com.athena.revisor.llm;

/**
 * A resposta do LLM veio num formato inesperado.
 */
public class LlmResponseException extends LlmException {

    public LlmResponseException(String message) {
        super(message);
    }

    public LlmResponseException(String message, Throwable cause) {
        super(message, cause);
    }
}
