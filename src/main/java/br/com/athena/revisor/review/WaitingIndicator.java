package br.com.athena.revisor.review;

import java.util.function.Supplier;

/**
 * Mostra ao aluno que algo demorado está acontecendo (a chamada ao LLM).
 */
public interface WaitingIndicator {

    /** Executa a tarefa mostrando a mensagem de espera, e devolve o resultado dela. */
    <T> T during(String message, Supplier<T> task);
}
