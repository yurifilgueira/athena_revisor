package br.com.athena.revisor.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FeedbackTest {

    private static Suggestion sampleSuggestion() {
        return new Suggestion("Main.java", 3, "problema", "por que", "como");
    }

    @Test
    @DisplayName("troca listas nulas por listas vazias")
    void replacesNullListsWithEmptyLists() {
        // Arrange / Act
        Feedback feedback = new Feedback("resumo", null, null, null);

        // Assert
        assertTrue(feedback.strengths().isEmpty());
        assertTrue(feedback.suggestions().isEmpty());
        assertTrue(feedback.topicsToStudy().isEmpty());
    }

    @Test
    @DisplayName("não é afetado por alterações nas listas originais depois de criado")
    void makesDefensiveCopiesOfLists() {
        // Arrange
        List<String> strengths = new ArrayList<>(List.of("bom nome"));
        List<Suggestion> suggestions = new ArrayList<>(List.of(sampleSuggestion()));
        List<String> topics = new ArrayList<>(List.of("records"));
        Feedback feedback = new Feedback("resumo", strengths, suggestions, topics);

        // Act
        strengths.add("outro");
        suggestions.clear();
        topics.add("streams");

        // Assert
        assertEquals(List.of("bom nome"), feedback.strengths());
        assertEquals(List.of(sampleSuggestion()), feedback.suggestions());
        assertEquals(List.of("records"), feedback.topicsToStudy());
    }

    @Test
    @DisplayName("expõe listas que não podem ser modificadas")
    void exposesUnmodifiableLists() {
        // Arrange
        Feedback feedback = new Feedback("resumo", new ArrayList<>(List.of("a")),
                new ArrayList<>(List.of(sampleSuggestion())), new ArrayList<>(List.of("b")));

        // Act / Assert
        assertThrows(UnsupportedOperationException.class, () -> feedback.strengths().add("x"));
        assertThrows(UnsupportedOperationException.class, () -> feedback.suggestions().clear());
        assertThrows(UnsupportedOperationException.class, () -> feedback.topicsToStudy().add("x"));
    }

    @Test
    @DisplayName("mantém o resumo informado")
    void keepsSummary() {
        // Arrange / Act
        Feedback feedback = new Feedback("Adiciona filtro de binários", List.of(), List.of(), List.of());

        // Assert
        assertEquals("Adiciona filtro de binários", feedback.summary());
    }
}
