package br.com.athena.revisor.feedback;

/**
 * Uma sugestão de melhoria apontada pelo revisor.
 *
 * @param file         arquivo a que a sugestão se refere; {@code null} quando é sobre o commit
 *                     como um todo (por exemplo, a mensagem do commit)
 * @param line         linha do arquivo; {@code null} quando não se aplica
 * @param problem      o que pode melhorar
 * @param whyItMatters por que isso importa
 * @param howToImprove como melhorar
 */
public record Suggestion(String file, Integer line, String problem, String whyItMatters,
                         String howToImprove) {
}
