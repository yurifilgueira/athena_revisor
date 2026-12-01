package br.com.athena.revisor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MainTest {

    private static String runAndCapture(String... args) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);

        Main.run(args, out);

        return buffer.toString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("exibe mensagem de uso quando não recebe argumentos")
    void printsUsageWhenNoArguments() {
        // Arrange
        String[] args = {};

        // Act
        String output = runAndCapture(args);

        // Assert
        assertEquals(Main.USAGE, output);
    }

    @Test
    @DisplayName("mensagem de uso lista o comando install")
    void usageListsInstallCommand() {
        // Arrange
        String[] args = {};

        // Act
        String output = runAndCapture(args);

        // Assert
        assertTrue(output.contains("install"), "a mensagem de uso deveria citar o comando install");
    }

    @Test
    @DisplayName("mensagem de uso lista o comando review")
    void usageListsReviewCommand() {
        // Arrange
        String[] args = {};

        // Act
        String output = runAndCapture(args);

        // Assert
        assertTrue(output.contains("review"), "a mensagem de uso deveria citar o comando review");
    }
}
