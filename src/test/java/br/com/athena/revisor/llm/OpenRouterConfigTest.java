package br.com.athena.revisor.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OpenRouterConfigTest {

    private static final String KEY = "chave-de-teste-123";

    private static Map<String, String> env(String key, String model) {
        Map<String, String> environment = new HashMap<>();
        if (key != null) {
            environment.put(OpenRouterConfig.API_KEY_VARIABLE, key);
        }
        if (model != null) {
            environment.put(OpenRouterConfig.MODEL_VARIABLE, model);
        }
        return environment;
    }

    @Test
    @DisplayName("lança MissingApiKeyException citando a variável quando a chave não está definida")
    void missingKeyThrows() {
        // Arrange
        Map<String, String> environment = Map.of();

        // Act
        MissingApiKeyException error = assertThrows(MissingApiKeyException.class,
                () -> OpenRouterConfig.fromEnvironment(environment));

        // Assert
        assertTrue(error.getMessage().contains("OPENROUTER_API_KEY"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   \t\n"})
    @DisplayName("lança MissingApiKeyException quando a chave está em branco")
    void blankKeyThrows(String blank) {
        // Arrange
        Map<String, String> environment = env(blank, "algum/modelo");

        // Act
        MissingApiKeyException error = assertThrows(MissingApiKeyException.class,
                () -> OpenRouterConfig.fromEnvironment(environment));

        // Assert
        assertTrue(error.getMessage().contains(OpenRouterConfig.API_KEY_VARIABLE));
    }

    @Test
    @DisplayName("usa o modelo padrão quando OPENROUTER_MODEL não está definida")
    void defaultModelWhenMissing() {
        // Act
        OpenRouterConfig config = OpenRouterConfig.fromEnvironment(env(KEY, null));

        // Assert
        assertEquals(OpenRouterConfig.DEFAULT_MODEL, config.model());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\t"})
    @DisplayName("usa o modelo padrão quando OPENROUTER_MODEL está em branco")
    void defaultModelWhenBlank(String blank) {
        // Act
        OpenRouterConfig config = OpenRouterConfig.fromEnvironment(env(KEY, blank));

        // Assert
        assertEquals(OpenRouterConfig.DEFAULT_MODEL, config.model());
    }

    @Test
    @DisplayName("usa o modelo definido em OPENROUTER_MODEL, sem espaços nas pontas")
    void customModelStripped() {
        // Act
        OpenRouterConfig config = OpenRouterConfig.fromEnvironment(env(KEY, "  outro/modelo:free \n"));

        // Assert
        assertEquals("outro/modelo:free", config.model());
    }

    @Test
    @DisplayName("remove espaços nas pontas da chave")
    void keyStripped() {
        // Act
        OpenRouterConfig config = OpenRouterConfig.fromEnvironment(env("  " + KEY + "\n", null));

        // Assert
        assertEquals(KEY, config.apiKey());
    }

    @Test
    @DisplayName("usa o endpoint e o timeout padrão")
    void defaultEndpointAndTimeout() {
        // Act
        OpenRouterConfig config = OpenRouterConfig.fromEnvironment(env(KEY, null));

        // Assert
        assertEquals(URI.create("https://openrouter.ai/api/v1/chat/completions"), config.endpoint());
        assertEquals(OpenRouterConfig.DEFAULT_ENDPOINT, config.endpoint());
        assertEquals(Duration.ofSeconds(60), config.timeout());
        assertEquals(OpenRouterConfig.DEFAULT_TIMEOUT, config.timeout());
    }

    @Test
    @DisplayName("toString nunca mostra a chave, mas mostra o modelo")
    void toStringHidesKey() {
        // Arrange
        OpenRouterConfig config = OpenRouterConfig.fromEnvironment(env(KEY, "outro/modelo"));

        // Act
        String text = config.toString();

        // Assert
        assertFalse(text.contains(KEY));
        assertTrue(text.contains("outro/modelo"));
        assertTrue(text.contains("***"));
    }
}
