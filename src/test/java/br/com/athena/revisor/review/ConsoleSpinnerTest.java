package br.com.athena.revisor.review;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConsoleSpinnerTest {

    private static final String MESSAGE = "Analisando";

    private ByteArrayOutputStream buffer;
    private PrintStream out;

    @BeforeEach
    void setUp() {
        buffer = new ByteArrayOutputStream();
        out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
    }

    // ---------- sem animação ----------

    @Test
    @DisplayName("sem animação: imprime a mensagem com reticências uma única vez")
    void withoutAnimationPrintsMessageOnce() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, false);

        // Act
        spinner.during(MESSAGE, () -> "ok");

        // Assert
        assertEquals(MESSAGE + "..." + System.lineSeparator(), output());
    }

    @Test
    @DisplayName("sem animação: devolve o resultado da tarefa")
    void withoutAnimationReturnsTaskResult() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, false);

        // Act
        String result = spinner.during(MESSAGE, () -> "resultado");

        // Assert
        assertEquals("resultado", result);
    }

    @Test
    @DisplayName("sem animação: executa a tarefa uma única vez")
    void withoutAnimationRunsTaskOnce() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, false);
        AtomicInteger calls = new AtomicInteger();

        // Act
        spinner.during(MESSAGE, calls::incrementAndGet);

        // Assert
        assertEquals(1, calls.get());
    }

    @Test
    @DisplayName("sem animação: exceção da tarefa é propagada")
    void withoutAnimationPropagatesException() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, false);
        IllegalStateException failure = new IllegalStateException("falhou");

        // Act
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> spinner.during(MESSAGE, () -> {
                    throw failure;
                }));

        // Assert
        assertSame(failure, thrown);
    }

    // ---------- com animação ----------

    @Test
    @DisplayName("com animação: devolve o resultado da tarefa")
    void withAnimationReturnsTaskResult() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, true);

        // Act
        String result = spinner.during(MESSAGE, () -> "resultado");

        // Assert
        assertEquals("resultado", result);
    }

    @Test
    @DisplayName("com animação: mostra um quadro da animação e a mensagem")
    void withAnimationShowsFrameAndMessage() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, true);

        // Act
        spinner.during(MESSAGE, slowTask(3));

        // Assert
        String output = output();
        assertAll(
                () -> assertTrue(output.contains(MESSAGE + "..."), output),
                () -> assertTrue(output.chars().anyMatch(c -> ConsoleSpinner.FRAMES.indexOf(c) >= 0),
                        output));
    }

    @Test
    @DisplayName("com animação: termina apagando a linha com retorno de carro")
    void withAnimationEndsClearingLine() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, true);

        // Act
        spinner.during(MESSAGE, slowTask(2));

        // Assert
        String output = output();
        String expectedEnd = "\r" + " ".repeat(MESSAGE.length() + 16) + "\r";
        assertTrue(output.endsWith(expectedEnd), output);
    }

    @Test
    @DisplayName("com animação: a animação para quando a tarefa termina")
    void withAnimationStopsAfterTask() throws InterruptedException {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, true);
        spinner.during(MESSAGE, slowTask(3));
        int lengthAfterReturn = buffer.size();

        // Act
        Thread.sleep(ConsoleSpinner.FRAME_INTERVAL.multipliedBy(4));

        // Assert
        assertEquals(lengthAfterReturn, buffer.size(), output());
    }

    @Test
    @DisplayName("com animação: exceção da tarefa é propagada")
    void withAnimationPropagatesException() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, true);
        IllegalStateException failure = new IllegalStateException("falhou");

        // Act
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> spinner.during(MESSAGE, () -> {
                    sleepFrames(2);
                    throw failure;
                }));

        // Assert
        assertSame(failure, thrown);
    }

    @Test
    @DisplayName("com animação: a animação para mesmo quando a tarefa lança exceção")
    void withAnimationStopsAfterException() throws InterruptedException {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, true);
        assertThrows(IllegalStateException.class, () -> spinner.during(MESSAGE, () -> {
            sleepFrames(2);
            throw new IllegalStateException("falhou");
        }));
        int lengthAfterReturn = buffer.size();

        // Act
        Thread.sleep(ConsoleSpinner.FRAME_INTERVAL.multipliedBy(4));

        // Assert
        assertAll(
                () -> assertEquals(lengthAfterReturn, buffer.size(), output()),
                () -> assertTrue(output().endsWith("\r"), output()));
    }

    @Test
    @DisplayName("com animação: não imprime quebra de linha (a animação fica numa só linha)")
    void withAnimationDoesNotPrintNewLine() {
        // Arrange
        ConsoleSpinner spinner = new ConsoleSpinner(out, true);

        // Act
        spinner.during(MESSAGE, slowTask(2));

        // Assert
        assertFalse(output().contains("\n"), output());
    }

    // ---------- helpers ----------

    private String output() {
        return buffer.toString(StandardCharsets.UTF_8);
    }

    /** Tarefa que demora alguns quadros, para dar tempo de a animação aparecer. */
    private static java.util.function.Supplier<String> slowTask(int frames) {
        return () -> {
            sleepFrames(frames);
            return "ok";
        };
    }

    private static void sleepFrames(int frames) {
        try {
            Thread.sleep(ConsoleSpinner.FRAME_INTERVAL.multipliedBy(frames));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
