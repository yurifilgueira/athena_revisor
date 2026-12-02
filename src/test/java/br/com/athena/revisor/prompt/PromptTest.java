package br.com.athena.revisor.prompt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PromptTest {

    @Test
    @DisplayName("guarda o prompt do sistema e o do usuário")
    void keepsSystemAndUser() {
        // Arrange / Act
        Prompt prompt = new Prompt("sistema", "usuário");

        // Assert
        assertEquals("sistema", prompt.system());
        assertEquals("usuário", prompt.user());
    }

    @Test
    @DisplayName("dois prompts com o mesmo conteúdo são iguais")
    void equalContentMeansEqualPrompts() {
        // Arrange
        Prompt a = new Prompt("s", "u");
        Prompt b = new Prompt("s", "u");

        // Act / Assert
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    @DisplayName("prompts com conteúdo diferente não são iguais")
    void differentContentMeansDifferentPrompts() {
        // Arrange / Act / Assert
        assertNotEquals(new Prompt("s", "u"), new Prompt("s", "outro"));
    }
}
