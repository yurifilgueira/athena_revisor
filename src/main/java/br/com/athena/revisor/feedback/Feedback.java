package br.com.athena.revisor.feedback;

import java.util.List;

/**
 * Feedback educacional sobre um commit.
 *
 * @param summary       o que o commit faz, em linguagem simples
 * @param strengths     o que foi bem feito
 * @param suggestions   sugestões de melhoria, das mais importantes para as menos
 * @param topicsToStudy conceitos relacionados para o aluno pesquisar
 */
public record Feedback(String summary, List<String> strengths, List<Suggestion> suggestions,
                       List<String> topicsToStudy) {

    public Feedback {
        strengths = strengths == null ? List.of() : List.copyOf(strengths);
        suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
        topicsToStudy = topicsToStudy == null ? List.of() : List.copyOf(topicsToStudy);
    }
}
