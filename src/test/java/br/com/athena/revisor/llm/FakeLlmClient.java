package br.com.athena.revisor.llm;

/**
 * {@link LlmClient} falso para testes: devolve uma resposta fixa ou lança uma exceção
 * configurada, sem rede. Registra as últimas mensagens recebidas e quantas chamadas houve.
 */
public class FakeLlmClient implements LlmClient {

    public static final String DEFAULT_MODEL = "modelo/fake";

    private final String response;
    private final LlmException failure;
    private final String model;

    private String lastSystemMessage;
    private String lastUserMessage;
    private int callCount;

    private FakeLlmClient(String response, LlmException failure, String model) {
        this.response = response;
        this.failure = failure;
        this.model = model;
    }

    /** Cliente que sempre devolve {@code response}. */
    public static FakeLlmClient returning(String response) {
        return new FakeLlmClient(response, null, DEFAULT_MODEL);
    }

    /** Cliente que sempre lança {@code failure}. */
    public static FakeLlmClient throwing(LlmException failure) {
        return new FakeLlmClient(null, failure, DEFAULT_MODEL);
    }

    /** Cópia deste cliente que informa outro modelo. */
    public FakeLlmClient withModel(String otherModel) {
        return new FakeLlmClient(response, failure, otherModel);
    }

    @Override
    public String complete(String systemMessage, String userMessage) {
        callCount++;
        lastSystemMessage = systemMessage;
        lastUserMessage = userMessage;
        if (failure != null) {
            throw failure;
        }
        return response;
    }

    @Override
    public String model() {
        return model;
    }

    public String lastSystemMessage() {
        return lastSystemMessage;
    }

    public String lastUserMessage() {
        return lastUserMessage;
    }

    public int callCount() {
        return callCount;
    }
}
