package br.com.athena.revisor.prompt;

/**
 * Template de prompt ausente ou inválido. Indica um erro na instalação do revisor, não no
 * commit do aluno.
 */
public class PromptTemplateException extends RuntimeException {

    public PromptTemplateException(String message) {
        super(message);
    }

    public PromptTemplateException(String message, Throwable cause) {
        super(message, cause);
    }
}
