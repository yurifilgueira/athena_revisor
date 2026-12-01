package br.com.athena.revisor.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FeedbackParseExceptionTest {

    @Test
    @DisplayName("guarda a mensagem informada")
    void keepsMessage() {
        // Arrange / Act
        FeedbackParseException exception = new FeedbackParseException("mensagem clara");

        // Assert
        assertEquals("mensagem clara", exception.getMessage());
    }

    @Test
    @DisplayName("guarda a mensagem e a causa original")
    void keepsMessageAndCause() {
        // Arrange
        Throwable cause = new IllegalStateException("causa");

        // Act
        FeedbackParseException exception = new FeedbackParseException("mensagem clara", cause);

        // Assert
        assertEquals("mensagem clara", exception.getMessage());
        assertSame(cause, exception.getCause());
    }

    @Test
    @DisplayName("é uma exceção não verificada")
    void isUnchecked() {
        // Arrange / Act
        Object exception = new FeedbackParseException("x");

        // Assert
        assertInstanceOf(RuntimeException.class, exception);
    }
}
