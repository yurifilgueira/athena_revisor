package br.com.athena.revisor.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FeedbackHistoryExceptionTest {

    @Test
    @DisplayName("guarda a mensagem e a causa recebidas")
    void keepsMessageAndCause() {
        // Arrange
        IOException cause = new IOException("disco cheio");

        // Act
        FeedbackHistoryException error = new FeedbackHistoryException("Falhou ao salvar.", cause);

        // Assert
        assertEquals("Falhou ao salvar.", error.getMessage());
        assertSame(cause, error.getCause());
    }

    @Test
    @DisplayName("é uma exceção não verificada")
    void isUnchecked() {
        // Act
        FeedbackHistoryException error = new FeedbackHistoryException("x", null);

        // Assert
        assertInstanceOf(RuntimeException.class, error);
    }
}
