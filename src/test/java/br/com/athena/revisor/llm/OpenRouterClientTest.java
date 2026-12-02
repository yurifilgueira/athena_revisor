package br.com.athena.revisor.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Testa o cliente contra um servidor HTTP local (127.0.0.1, porta aleatória). Nenhum teste
 * acessa a internet nem o OpenRouter real.
 */
class OpenRouterClientTest {

    private static final String KEY = "chave-de-teste-123";
    private static final String MODEL = "modelo/de-teste";
    private static final String PATH = "/api/v1/chat/completions";
    private static final Duration DEFAULT_TEST_TIMEOUT = Duration.ofSeconds(5);

    private final ObjectMapper mapper = JsonMapper.builder().build();

    private HttpServer server;
    private ExecutorService executor;

    // Resposta que o servidor local devolve
    private volatile int responseStatus = 200;
    private volatile String responseBody = okBody("feedback");
    private volatile long responseDelayMillis = 0;

    // Último pedido recebido pelo servidor local
    private volatile String receivedMethod;
    private volatile String receivedPath;
    private volatile Headers receivedHeaders;
    private volatile String receivedBody;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            receivedMethod = exchange.getRequestMethod();
            receivedPath = exchange.getRequestURI().getPath();
            receivedHeaders = exchange.getRequestHeaders();
            receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (responseDelayMillis > 0) {
                try {
                    Thread.sleep(responseDelayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    exchange.close();
                    return;
                }
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(responseStatus, bytes.length == 0 ? -1 : bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
        executor.shutdownNow();
    }

    // ---------- auxiliares ----------

    private URI endpoint() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + PATH);
    }

    private OpenRouterClient client(Duration timeout) {
        OpenRouterConfig config = new OpenRouterConfig(KEY, MODEL, endpoint(), timeout);
        return new OpenRouterClient(config, HttpClient.newHttpClient());
    }

    private OpenRouterClient client() {
        return client(DEFAULT_TEST_TIMEOUT);
    }

    private void respond(int status, String body) {
        responseStatus = status;
        responseBody = body;
    }

    private static String okBody(String content) {
        return "{\"id\":\"gen-1\",\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\","
                + "\"content\":" + quote(content) + "}}]}";
    }

    private static String quote(String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void assertNoKey(Throwable error) {
        assertNotNull(error.getMessage());
        assertFalse(error.getMessage().contains(KEY), "a mensagem não pode conter a chave da API");
    }

    // ---------- caminho feliz ----------

    @Test
    @DisplayName("devolve o conteúdo de choices[0].message.content")
    void returnsContent() {
        // Arrange
        respond(200, okBody("{\"resumo\":\"Adiciona uma classe.\"}"));

        // Act
        String answer = client().complete("sistema", "usuário");

        // Assert
        assertEquals("{\"resumo\":\"Adiciona uma classe.\"}", answer);
    }

    @Test
    @DisplayName("preserva acentos da resposta do modelo")
    void responseKeepsAccents() {
        // Arrange
        respond(200, okBody("Ótima função, parabéns! Ação concluída."));

        // Act
        String answer = client().complete("s", "u");

        // Assert
        assertEquals("Ótima função, parabéns! Ação concluída.", answer);
    }

    @Test
    @DisplayName("model() devolve o modelo da configuração")
    void modelFromConfig() {
        // Act
        String model = client().model();

        // Assert
        assertEquals(MODEL, model);
    }

    // ---------- formato do pedido ----------

    @Test
    @DisplayName("envia um POST para o endpoint configurado")
    void sendsPostToEndpoint() {
        // Act
        client().complete("s", "u");

        // Assert
        assertEquals("POST", receivedMethod);
        assertEquals(PATH, receivedPath);
    }

    @Test
    @DisplayName("envia os cabeçalhos Authorization, Content-Type e X-Title")
    void sendsHeaders() {
        // Act
        client().complete("s", "u");

        // Assert
        assertEquals("Bearer " + KEY, receivedHeaders.getFirst("Authorization"));
        assertEquals("application/json", receivedHeaders.getFirst("Content-Type"));
        assertEquals(OpenRouterClient.APP_TITLE, receivedHeaders.getFirst("X-Title"));
    }

    @Test
    @DisplayName("o corpo JSON tem o modelo e pede resposta em json_object")
    void bodyHasModelAndResponseFormat() {
        // Act
        client().complete("s", "u");

        // Assert
        JsonNode body = mapper.readTree(receivedBody);
        assertEquals(MODEL, body.path("model").stringValue());
        assertEquals("json_object", body.path("response_format").path("type").stringValue());
    }

    @Test
    @DisplayName("o corpo JSON tem a mensagem de sistema e depois a do usuário, com acentos em UTF-8")
    void bodyHasSystemThenUserMessages() {
        // Arrange
        String system = "Você é um revisor didático. Explique o porquê.";
        String user = "Mensagem do commit: \"Corrige função de cálculo\"\n+ int ação = 1;";

        // Act
        client().complete(system, user);

        // Assert
        JsonNode messages = mapper.readTree(receivedBody).path("messages");
        assertEquals(2, messages.size());
        assertEquals("system", messages.path(0).path("role").stringValue());
        assertEquals(system, messages.path(0).path("content").stringValue());
        assertEquals("user", messages.path(1).path("role").stringValue());
        assertEquals(user, messages.path(1).path("content").stringValue());
    }

    // ---------- erro HTTP ----------

    @ParameterizedTest(name = "status {0}")
    @ValueSource(ints = {400, 401, 402, 403, 404, 408, 418, 429, 500, 502, 503})
    @DisplayName("lança LlmHttpException com o status e mensagem em português para erros HTTP")
    void httpErrorThrows(int status) {
        // Arrange
        respond(status, "{}");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertEquals(status, error.statusCode());
        assertTrue(error.getMessage().startsWith("O OpenRouter respondeu com erro " + status + ":"),
                error.getMessage());
        assertNoKey(error);
    }

    @ParameterizedTest(name = "status {0}")
    @ValueSource(ints = {401, 403})
    @DisplayName("erro 401/403 orienta a conferir a OPENROUTER_API_KEY sem mostrar a chave")
    void authErrorMentionsVariable(int status) {
        // Arrange
        respond(status, "{\"error\":{\"message\":\"No auth credentials found\"}}");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("OPENROUTER_API_KEY"));
        assertNoKey(error);
    }

    @Test
    @DisplayName("erro 404 cita o modelo configurado")
    void notFoundMentionsModel() {
        // Arrange
        respond(404, "{}");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains(MODEL));
    }

    @Test
    @DisplayName("erro 402 informa falta de créditos")
    void paymentRequiredMentionsCredits() {
        // Arrange
        respond(402, "{}");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("créditos"));
    }

    @Test
    @DisplayName("inclui o detalhe do erro enviado pelo OpenRouter")
    void includesErrorDetail() {
        // Arrange
        respond(429, "{\"error\":{\"message\":\"Rate limit exceeded: free-models-per-min\"}}");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("Detalhe: Rate limit exceeded: free-models-per-min"));
        assertNoKey(error);
    }

    @Test
    @DisplayName("trunca o detalhe do erro quando ele é longo")
    void truncatesLongErrorDetail() {
        // Arrange
        String longDetail = "x".repeat(1000);
        respond(500, "{\"error\":{\"message\":\"" + longDetail + "\"}}");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("Detalhe: " + "x".repeat(200) + "..."));
        assertFalse(error.getMessage().contains("x".repeat(201)));
        assertNoKey(error);
    }

    @Test
    @DisplayName("troca a chave da API por *** quando o servidor a repete na mensagem de erro")
    void hidesKeyEchoedByServer() {
        // Arrange
        respond(401, "{\"error\":{\"message\":\"Invalid key: " + KEY + " (key " + KEY + ")\"}}");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("Invalid key: *** (key ***)"), error.getMessage());
        assertNoKey(error);
    }

    @Test
    @DisplayName("erro HTTP com corpo que não é JSON não inclui detalhe")
    void httpErrorWithNonJsonBody() {
        // Arrange
        respond(502, "<html>Bad Gateway</html>");

        // Act
        LlmHttpException error = assertThrows(LlmHttpException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertEquals(502, error.statusCode());
        assertFalse(error.getMessage().contains("Detalhe"));
        assertNoKey(error);
    }

    // ---------- timeout ----------

    @Test
    @DisplayName("lança LlmTimeoutException quando o servidor demora mais que o timeout")
    void timeoutThrows() {
        // Arrange
        responseDelayMillis = 3_000;
        OpenRouterClient client = client(Duration.ofMillis(300));

        // Act
        LlmTimeoutException error = assertThrows(LlmTimeoutException.class,
                () -> client.complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("não respondeu"));
        assertNoKey(error);
    }

    // ---------- erro de rede ----------

    @Test
    @DisplayName("lança LlmConnectionException quando não há nada escutando no endpoint")
    void connectionErrorThrows() {
        // Arrange
        OpenRouterClient client = client();
        server.stop(0);

        // Act
        LlmConnectionException error = assertThrows(LlmConnectionException.class,
                () -> client.complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("Não foi possível conectar"));
        assertInstanceOf(IOException.class, error.getCause());
        assertNoKey(error);
    }

    // ---------- JSON inválido ----------

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {
            "isto não é JSON",
            "<html>ok</html>",
            "{\"choices\": [",
            "",
            "[]",
            "\"texto solto\"",
            "{}",
            "{\"choices\":[]}",
            "{\"choices\":[{\"message\":{}}]}",
            "{\"choices\":[{\"message\":{\"content\":null}}]}",
            "{\"choices\":[{\"message\":{\"content\":\"   \"}}]}",
            "{\"choices\":[{\"message\":{\"content\":42}}]}",
            "{\"error\":{\"message\":\"Provider returned error\",\"code\":502}}"
    })
    @DisplayName("lança LlmResponseException quando a resposta 200 não tem o texto do modelo")
    void invalidResponseThrows(String body) {
        // Arrange
        respond(200, body);

        // Act
        LlmResponseException error = assertThrows(LlmResponseException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertNoKey(error);
    }

    @Test
    @DisplayName("resposta 200 com erro inclui o detalhe sem a chave")
    void errorInOkResponseIncludesSanitizedDetail() {
        // Arrange
        respond(200, "{\"error\":{\"message\":\"upstream failed for " + KEY + "\"}}");

        // Act
        LlmResponseException error = assertThrows(LlmResponseException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertTrue(error.getMessage().contains("Detalhe: upstream failed for ***"), error.getMessage());
        assertNoKey(error);
    }

    @Test
    @DisplayName("resposta 200 que não é JSON gera mensagem clara")
    void nonJsonMessage() {
        // Arrange
        respond(200, "isto não é JSON");

        // Act
        LlmResponseException error = assertThrows(LlmResponseException.class,
                () -> client().complete("s", "u"));

        // Assert
        assertEquals("O OpenRouter devolveu uma resposta que não é JSON.", error.getMessage());
    }
}
