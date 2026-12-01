package br.com.athena.revisor.llm;

/**
 * A chave da API não está configurada.
 */
public class MissingApiKeyException extends LlmException {

    public MissingApiKeyException(String message) {
        super(message);
    }

    public MissingApiKeyException(String message, Throwable cause) {
        super(message, cause);
    }
}
