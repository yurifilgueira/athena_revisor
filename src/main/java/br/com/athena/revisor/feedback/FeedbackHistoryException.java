package br.com.athena.revisor.feedback;

/**
 * Não foi possível salvar o feedback no histórico.
 */
public class FeedbackHistoryException extends RuntimeException {

    public FeedbackHistoryException(String message, Throwable cause) {
        super(message, cause);
    }
}
