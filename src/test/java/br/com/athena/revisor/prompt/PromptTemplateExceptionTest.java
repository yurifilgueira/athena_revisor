package br.com.athena.revisor.prompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PromptTemplateExceptionTest {

    @Test
    @DisplayName("guarda a mensagem e não tem causa quando criada só com mensagem")
    void keepsMessageWithoutCause() {
        // Arrange / Act
        PromptTemplateException e = new PromptTemplateException("template vazio");

        // Assert
        assertEquals("template vazio", e.getMessage());
        assertNull(e.getCause());
    }

    @Test
    @DisplayName("guarda a mensagem e a causa original")
    void keepsMessageAndCause() {
        // Arrange
        IOException cause = new IOException("falha de leitura");

        // Act
        PromptTemplateException e = new PromptTemplateException("não foi possível ler", cause);

        // Assert
        assertEquals("não foi possível ler", e.getMessage());
        assertSame(cause, e.getCause());
    }

    @Test
    @DisplayName("é uma exceção não verificada")
    void isUnchecked() {
        // Arrange / Act
        Object e = new PromptTemplateException("x");

        // Assert
        assertInstanceOf(RuntimeException.class, e);
    }
}
