package br.com.athena.revisor.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SuggestionTest {

    @Test
    @DisplayName("aceita arquivo e linha nulos para sugestões sobre o commit como um todo")
    void acceptsNullFileAndLine() {
        // Arrange / Act
        Suggestion suggestion = new Suggestion(null, null, "mensagem vaga", "histórico", "descreva");

        // Assert
        assertNull(suggestion.file());
        assertNull(suggestion.line());
        assertEquals("mensagem vaga", suggestion.problem());
    }

    @Test
    @DisplayName("considera iguais sugestões com os mesmos valores")
    void hasValueEquality() {
        // Arrange
        Suggestion first = new Suggestion("A.java", 1, "p", "w", "h");
        Suggestion second = new Suggestion("A.java", 1, "p", "w", "h");

        // Act / Assert
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }
}
