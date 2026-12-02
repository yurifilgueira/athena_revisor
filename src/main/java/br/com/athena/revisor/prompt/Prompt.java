package br.com.athena.revisor.prompt;

/**
 * Prompt pronto para o LLM, no formato de chat.
 *
 * @param system instruções fixas (papel, regras pedagógicas, formato JSON da resposta)
 * @param user   o pedido deste commit: mensagem, observações e diff
 */
public record Prompt(String system, String user) {
}
