package br.com.athena.revisor.feedback;

/**
 * A resposta do LLM não pôde ser convertida em {@link Feedback}.
 */
public class FeedbackParseException extends RuntimeException {

    public FeedbackParseException(String message) {
        super(message);
    }

    public FeedbackParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
