package br.com.athena.revisor.llm;

/**
 * O LLM demorou demais para responder.
 */
public class LlmTimeoutException extends LlmException {

    public LlmTimeoutException(String message) {
        super(message);
    }

    public LlmTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
