package br.com.athena.revisor.llm;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

/**
 * Configuração do OpenRouter, lida das variáveis de ambiente.
 *
 * <ul>
 *   <li>{@code OPENROUTER_API_KEY}: obrigatória;</li>
 *   <li>{@code OPENROUTER_MODEL}: opcional; sem ela, vale {@link #DEFAULT_MODEL}.</li>
 * </ul>
 *
 * <p>O {@link #toString()} nunca mostra a chave.
 */
public record OpenRouterConfig(String apiKey, String model, URI endpoint, Duration timeout) {

    public static final String API_KEY_VARIABLE = "OPENROUTER_API_KEY";
    public static final String MODEL_VARIABLE = "OPENROUTER_MODEL";

    /** Único lugar onde o modelo padrão é definido. */
    public static final String DEFAULT_MODEL = "google/gemma-4-31b-it:free";
    public static final URI DEFAULT_ENDPOINT =
            URI.create("https://openrouter.ai/api/v1/chat/completions");
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

    public OpenRouterConfig {
        requireText(apiKey, "a chave da API");
        requireText(model, "o modelo");
        if (endpoint == null || timeout == null || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("Endpoint e timeout positivos são obrigatórios.");
        }
    }

    private static void requireText(String value, String description) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Informe " + description + ".");
        }
    }

    /**
     * Lê a configuração de um mapa de variáveis (normalmente {@code System.getenv()}).
     *
     * @throws MissingApiKeyException se a chave não estiver definida
     */
    public static OpenRouterConfig fromEnvironment(Map<String, String> environment) {
        String apiKey = environment.get(API_KEY_VARIABLE);
        if (apiKey == null || apiKey.isBlank()) {
            throw new MissingApiKeyException("A variável " + API_KEY_VARIABLE
                    + " não está definida. Crie uma chave em https://openrouter.ai/keys e "
                    + "exporte-a no seu terminal para o Athena Revisor funcionar.");
        }
        String model = environment.get(MODEL_VARIABLE);
        return new OpenRouterConfig(apiKey.strip(),
                model == null || model.isBlank() ? DEFAULT_MODEL : model.strip(),
                DEFAULT_ENDPOINT, DEFAULT_TIMEOUT);
    }

    @Override
    public String toString() {
        return "OpenRouterConfig[model=" + model + ", endpoint=" + endpoint
                + ", timeout=" + timeout + ", apiKey=***]";
    }
}
