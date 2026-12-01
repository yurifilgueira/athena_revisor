package br.com.athena.revisor.git;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CommitInfoTest {

    @Test
    @DisplayName("shortHash retorna os 7 primeiros caracteres do hash completo")
    void shortHashReturnsFirstSevenCharacters() {
        // Arrange
        CommitInfo info = new CommitInfo(
                "0123456789abcdef0123456789abcdef01234567", "msg", "", false);

        // Act
        String shortHash = info.shortHash();

        // Assert
        assertEquals("0123456", shortHash);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a", "abc123", "abc1234"})
    @DisplayName("shortHash devolve o hash inteiro quando ele tem 7 caracteres ou menos")
    void shortHashReturnsWholeHashWhenShort(String hash) {
        // Arrange
        CommitInfo info = new CommitInfo(hash, "msg", "", false);

        // Act
        String shortHash = info.shortHash();

        // Assert
        assertEquals(hash, shortHash);
    }
}
