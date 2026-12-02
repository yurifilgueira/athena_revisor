package br.com.athena.revisor.llm;

/**
 * Cliente de um modelo de linguagem no formato de chat. O resto do código depende só desta
 * interface; os testes usam uma implementação fake, sem rede.
 */
public interface LlmClient {

    /**
     * Envia as mensagens e devolve o texto da resposta do modelo.
     *
     * @throws LlmException se não for possível obter uma resposta
     */
    String complete(String systemMessage, String userMessage);

    /** Identificador do modelo usado, para registro no histórico. */
    String model();
}
