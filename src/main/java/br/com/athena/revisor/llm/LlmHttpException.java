package br.com.athena.revisor.llm;

/**
 * O serviço do LLM respondeu com um erro HTTP (4xx ou 5xx).
 */
public class LlmHttpException extends LlmException {

    private final int statusCode;

    public LlmHttpException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int statusCode() {
        return statusCode;
    }
}
