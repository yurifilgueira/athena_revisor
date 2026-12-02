package br.com.athena.revisor.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FakeLlmClientTest {

    @Test
    @DisplayName("devolve a resposta configurada")
    void returnsConfiguredResponse() {
        // Arrange
        FakeLlmClient client = FakeLlmClient.returning("{\"resumo\":\"ok\"}");

        // Act
        String answer = client.complete("sistema", "usuário");

        // Assert
        assertEquals("{\"resumo\":\"ok\"}", answer);
    }

    @Test
    @DisplayName("lança a exceção configurada")
    void throwsConfiguredException() {
        // Arrange
        LlmTimeoutException failure = new LlmTimeoutException("demorou");
        FakeLlmClient client = FakeLlmClient.throwing(failure);

        // Act
        LlmException error = assertThrows(LlmException.class, () -> client.complete("s", "u"));

        // Assert
        assertSame(failure, error);
    }

    @Test
    @DisplayName("registra as últimas mensagens e o número de chamadas")
    void recordsMessagesAndCallCount() {
        // Arrange
        FakeLlmClient client = FakeLlmClient.returning("x");

        // Act
        client.complete("sistema 1", "usuário 1");
        client.complete("sistema 2", "usuário 2");

        // Assert
        assertEquals("sistema 2", client.lastSystemMessage());
        assertEquals("usuário 2", client.lastUserMessage());
        assertEquals(2, client.callCount());
    }

    @Test
    @DisplayName("registra a chamada mesmo quando lança exceção")
    void recordsCallEvenWhenThrowing() {
        // Arrange
        FakeLlmClient client = FakeLlmClient.throwing(new LlmConnectionException("sem rede"));

        // Act
        assertThrows(LlmConnectionException.class, () -> client.complete("s", "u"));

        // Assert
        assertEquals(1, client.callCount());
        assertEquals("u", client.lastUserMessage());
    }

    @Test
    @DisplayName("começa sem chamadas registradas")
    void startsWithoutCalls() {
        // Act
        FakeLlmClient client = FakeLlmClient.returning("x");

        // Assert
        assertEquals(0, client.callCount());
        assertNull(client.lastSystemMessage());
        assertNull(client.lastUserMessage());
    }

    @Test
    @DisplayName("informa o modelo padrão ou o modelo configurado")
    void reportsModel() {
        // Arrange
        FakeLlmClient client = FakeLlmClient.returning("x");

        // Act
        FakeLlmClient custom = client.withModel("outro/modelo");

        // Assert
        assertEquals(FakeLlmClient.DEFAULT_MODEL, client.model());
        assertEquals("outro/modelo", custom.model());
    }
}
