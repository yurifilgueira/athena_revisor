package br.com.athena.revisor.llm;

/**
 * Falha ao obter a resposta do LLM. As subclasses indicam o motivo. As mensagens são
 * escritas para o aluno e nunca contêm a chave da API.
 */
public class LlmException extends RuntimeException {

    public LlmException(String message) {
        super(message);
    }

    public LlmException(String message, Throwable cause) {
        super(message, cause);
    }
}
