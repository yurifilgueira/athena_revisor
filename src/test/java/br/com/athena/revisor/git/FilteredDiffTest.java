package br.com.athena.revisor.git;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FilteredDiffTest {

    @Test
    @DisplayName("conteúdo nulo vira texto vazio")
    void nullContentBecomesEmptyString() {
        // Arrange / Act
        FilteredDiff diff = new FilteredDiff(null, List.of(), List.of(), false);

        // Assert
        assertEquals("", diff.content());
    }

    @Test
    @DisplayName("listas nulas viram listas vazias")
    void nullListsBecomeEmptyLists() {
        // Arrange / Act
        FilteredDiff diff = new FilteredDiff("x", null, null, false);

        // Assert
        assertTrue(diff.ignoredFiles().isEmpty());
        assertTrue(diff.omittedFiles().isEmpty());
    }

    @Test
    @DisplayName("alterar a lista original não muda os arquivos ignorados e omitidos")
    void copiesListsDefensively() {
        // Arrange
        List<String> ignored = new ArrayList<>(List.of("img/logo.png"));
        List<String> omitted = new ArrayList<>(List.of("src/Grande.java"));
        FilteredDiff diff = new FilteredDiff("x", ignored, omitted, false);

        // Act
        ignored.add("outro.png");
        omitted.clear();

        // Assert
        assertEquals(List.of("img/logo.png"), diff.ignoredFiles());
        assertEquals(List.of("src/Grande.java"), diff.omittedFiles());
    }

    @Test
    @DisplayName("as listas devolvidas não podem ser modificadas")
    void returnedListsAreUnmodifiable() {
        // Arrange
        FilteredDiff diff = new FilteredDiff("x", List.of("a"), List.of("b"), false);

        // Act / Assert
        assertThrows(UnsupportedOperationException.class, () -> diff.ignoredFiles().add("c"));
        assertThrows(UnsupportedOperationException.class, () -> diff.omittedFiles().add("c"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\n", " \t\n "})
    @DisplayName("isEmpty é verdadeiro quando o conteúdo está vazio ou só tem espaços")
    void isEmptyWhenContentIsBlank(String content) {
        // Arrange
        FilteredDiff diff = new FilteredDiff(content, List.of("img/logo.png"), List.of(), false);

        // Act / Assert
        assertTrue(diff.isEmpty());
    }

    @Test
    @DisplayName("isEmpty é falso quando sobrou diff para revisar")
    void isNotEmptyWhenContentHasText() {
        // Arrange
        FilteredDiff diff = new FilteredDiff("diff --git a/A.java b/A.java\n", null, null, false);

        // Act / Assert
        assertFalse(diff.isEmpty());
    }

    @Test
    @DisplayName("isReduced é falso quando nada foi omitido nem cortado")
    void isNotReducedByDefault() {
        // Arrange
        FilteredDiff diff = new FilteredDiff("x", List.of("img/logo.png"), List.of(), false);

        // Act / Assert
        assertFalse(diff.isReduced());
    }

    @Test
    @DisplayName("isReduced é verdadeiro quando algum arquivo foi omitido")
    void isReducedWhenFilesWereOmitted() {
        // Arrange
        FilteredDiff diff = new FilteredDiff("x", List.of(), List.of("src/Grande.java"), false);

        // Act / Assert
        assertTrue(diff.isReduced());
    }

    @Test
    @DisplayName("isReduced é verdadeiro quando um arquivo foi cortado")
    void isReducedWhenTruncated() {
        // Arrange
        FilteredDiff diff = new FilteredDiff("x", List.of(), List.of(), true);

        // Act / Assert
        assertTrue(diff.isReduced());
    }
}
