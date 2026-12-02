package br.com.athena.revisor.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class LlmExceptionTest {

    static Stream<Arguments> messageOnly() {
        return Stream.of(
                Arguments.of("LlmException", (Function<String, LlmException>) LlmException::new),
                Arguments.of("MissingApiKeyException",
                        (Function<String, LlmException>) MissingApiKeyException::new),
                Arguments.of("LlmTimeoutException",
                        (Function<String, LlmException>) LlmTimeoutException::new),
                Arguments.of("LlmConnectionException",
                        (Function<String, LlmException>) LlmConnectionException::new),
                Arguments.of("LlmResponseException",
                        (Function<String, LlmException>) LlmResponseException::new),
                Arguments.of("LlmHttpException",
                        (Function<String, LlmException>) m -> new LlmHttpException(500, m)));
    }

    static Stream<Arguments> messageAndCause() {
        return Stream.of(
                Arguments.of("LlmException",
                        (BiFunction<String, Throwable, LlmException>) LlmException::new),
                Arguments.of("MissingApiKeyException",
                        (BiFunction<String, Throwable, LlmException>) MissingApiKeyException::new),
                Arguments.of("LlmTimeoutException",
                        (BiFunction<String, Throwable, LlmException>) LlmTimeoutException::new),
                Arguments.of("LlmConnectionException",
                        (BiFunction<String, Throwable, LlmException>) LlmConnectionException::new),
                Arguments.of("LlmResponseException",
                        (BiFunction<String, Throwable, LlmException>) LlmResponseException::new));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("messageOnly")
    @DisplayName("guarda a mensagem, não tem causa e é uma LlmException não verificada")
    void keepsMessageWithoutCause(String name, Function<String, LlmException> factory) {
        // Act
        LlmException error = factory.apply("Falhou.");

        // Assert
        assertEquals("Falhou.", error.getMessage());
        assertNull(error.getCause());
        assertInstanceOf(RuntimeException.class, error);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("messageAndCause")
    @DisplayName("guarda a mensagem e a causa recebidas")
    void keepsMessageAndCause(String name, BiFunction<String, Throwable, LlmException> factory) {
        // Arrange
        IOException cause = new IOException("rede caiu");

        // Act
        LlmException error = factory.apply("Falhou.", cause);

        // Assert
        assertEquals("Falhou.", error.getMessage());
        assertSame(cause, error.getCause());
    }

    @Test
    @DisplayName("LlmHttpException guarda o código de status HTTP")
    void httpExceptionKeepsStatusCode() {
        // Act
        LlmHttpException error = new LlmHttpException(429, "limite");

        // Assert
        assertEquals(429, error.statusCode());
    }
}
