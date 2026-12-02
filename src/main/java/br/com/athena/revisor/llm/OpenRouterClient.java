package br.com.athena.revisor.llm;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * {@link LlmClient} que chama a API de chat do OpenRouter (formato compatível com a OpenAI).
 * É a única classe do projeto que conhece o OpenRouter.
 */
public class OpenRouterClient implements LlmClient {

    /** Identifica o aplicativo no painel do OpenRouter; não contém dados do usuário. */
    static final String APP_TITLE = "Athena Revisor";
    private static final int MAX_ERROR_DETAIL = 200;

    private final OpenRouterConfig config;
    private final HttpClient httpClient;
    private final ObjectMapper mapper = JsonMapper.builder().build();

    public OpenRouterClient(OpenRouterConfig config, HttpClient httpClient) {
        this.config = config;
        this.httpClient = httpClient;
    }

    @Override
    public String model() {
        return config.model();
    }

    @Override
    public String complete(String systemMessage, String userMessage) {
        HttpResponse<String> response = send(buildRequest(systemMessage, userMessage));
        if (response.statusCode() / 100 != 2) {
            throw httpError(response.statusCode(), response.body());
        }
        return extractContent(response.body());
    }

    HttpRequest buildRequest(String systemMessage, String userMessage) {
        return HttpRequest.newBuilder(config.endpoint())
                .timeout(config.timeout())
                .header("Authorization", "Bearer " + config.apiKey())
                .header("Content-Type", "application/json")
                .header("X-Title", APP_TITLE)
                .POST(HttpRequest.BodyPublishers.ofString(
                        requestBody(systemMessage, userMessage), StandardCharsets.UTF_8))
                .build();
    }

    String requestBody(String systemMessage, String userMessage) {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", config.model());
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemMessage);
        messages.addObject().put("role", "user").put("content", userMessage);
        body.putObject("response_format").put("type", "json_object");
        return mapper.writeValueAsString(body);
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new LlmTimeoutException("O OpenRouter não respondeu em "
                    + describe(config.timeout()) + ". Tente de novo mais tarde.", e);
        } catch (IOException e) {
            throw new LlmConnectionException(
                    "Não foi possível conectar ao OpenRouter. Verifique sua internet.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmConnectionException("A chamada ao OpenRouter foi interrompida.", e);
        }
    }

    private LlmHttpException httpError(int status, String body) {
        String reason = switch (status) {
            case 400 -> "o pedido foi recusado (o modelo \"" + config.model() + "\" existe?)";
            case 401, 403 -> "a chave da API foi recusada; confira a OPENROUTER_API_KEY";
            case 402 -> "a conta do OpenRouter está sem créditos";
            case 404 -> "o modelo \"" + config.model() + "\" não foi encontrado";
            case 408 -> "o OpenRouter demorou demais para responder";
            case 429 -> "limite de uso atingido; espere um pouco e tente de novo";
            default -> status >= 500
                    ? "o serviço está com problemas no momento; tente mais tarde"
                    : "erro inesperado";
        };
        return new LlmHttpException(status,
                "O OpenRouter respondeu com erro " + status + ": " + reason + "."
                        + errorDetail(body));
    }

    /** Mensagem de erro do próprio OpenRouter, curta e sem a chave. */
    private String errorDetail(String body) {
        try {
            JsonNode message = mapper.readTree(body).path("error").path("message");
            if (!message.isString() || message.stringValue().isBlank()) {
                return "";
            }
            String detail = sanitize(message.stringValue().strip());
            if (detail.length() > MAX_ERROR_DETAIL) {
                detail = detail.substring(0, MAX_ERROR_DETAIL) + "...";
            }
            return " Detalhe: " + detail;
        } catch (JacksonException | IllegalArgumentException e) {
            return "";
        }
    }

    private String extractContent(String body) {
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JacksonException e) {
            throw new LlmResponseException("O OpenRouter devolveu uma resposta que não é JSON.", e);
        }
        if (root == null || !root.isObject()) {
            throw new LlmResponseException("O OpenRouter devolveu uma resposta vazia.");
        }
        if (root.has("error")) {
            throw new LlmResponseException("O OpenRouter devolveu um erro."
                    + errorDetail(body));
        }
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (!content.isString() || content.stringValue().isBlank()) {
            throw new LlmResponseException("A resposta do OpenRouter não tem o texto do modelo.");
        }
        return content.stringValue();
    }

    private static String describe(Duration duration) {
        if (duration.toMillis() < 1000) {
            return duration.toMillis() + " ms";
        }
        long seconds = duration.toSeconds();
        return seconds + (seconds == 1 ? " segundo" : " segundos");
    }

    /** Garante que a chave nunca apareça numa mensagem, mesmo que o servidor a repita. */
    private String sanitize(String text) {
        return text.replace(config.apiKey(), "***");
    }
}
