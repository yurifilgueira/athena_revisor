package br.com.athena.revisor.feedback;

import java.io.PrintStream;
import java.util.List;

/**
 * Exibe um {@link Feedback} no terminal, em texto simples.
 *
 * <p>As cores ANSI são opcionais: quem cria o printer decide se a saída é um terminal que
 * entende cores. Sem cores, a saída é texto puro (útil em testes e quando a saída é
 * redirecionada para um arquivo).
 */
public class FeedbackPrinter {

    static final String TITLE = "Athena Revisor — feedback do seu commit";
    static final String NO_SUGGESTIONS = "Nenhuma sugestão desta vez. Bom trabalho!";
    static final String GENERAL_SUGGESTION = "Geral (commit como um todo)";

    private static final String BOLD = "\u001B[1m";
    private static final String GREEN = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String CYAN = "\u001B[36m";
    private static final String RESET = "\u001B[0m";

    private static final String INDENT = "  ";
    private static final String DETAIL_INDENT = "     ";

    private final PrintStream out;
    private final boolean useColors;

    public FeedbackPrinter(PrintStream out, boolean useColors) {
        this.out = out;
        this.useColors = useColors;
    }

    public void print(Feedback feedback) {
        out.println();
        out.println(style(BOLD, TITLE));
        out.println(style(BOLD, "=".repeat(TITLE.length())));
        printSummary(feedback.summary());
        printBulletList("Pontos positivos", GREEN, "+", feedback.strengths());
        printSuggestions(feedback.suggestions());
        printBulletList("Para estudar", CYAN, "-", feedback.topicsToStudy());
        out.println();
    }

    private void printSummary(String summary) {
        printHeading("Resumo", BOLD);
        out.println(INDENT + indentContinuation(summary, INDENT));
    }

    private void printBulletList(String heading, String color, String bullet, List<String> items) {
        if (items.isEmpty()) {
            return;
        }
        printHeading(heading, color);
        String prefix = INDENT + bullet + " ";
        for (String item : items) {
            out.println(prefix + indentContinuation(item, " ".repeat(prefix.length())));
        }
    }

    private void printSuggestions(List<Suggestion> suggestions) {
        printHeading("Sugestões", YELLOW);
        if (suggestions.isEmpty()) {
            out.println(INDENT + NO_SUGGESTIONS);
            return;
        }
        for (int i = 0; i < suggestions.size(); i++) {
            printSuggestion(i + 1, suggestions.get(i));
        }
    }

    private void printSuggestion(int number, Suggestion suggestion) {
        out.println(INDENT + style(BOLD, number + ". " + location(suggestion)));
        printDetail("Problema", suggestion.problem());
        printDetail("Por que importa", suggestion.whyItMatters());
        printDetail("Como melhorar", suggestion.howToImprove());
    }

    private void printDetail(String label, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        String prefix = DETAIL_INDENT + label + ": ";
        out.println(prefix + indentContinuation(text, " ".repeat(prefix.length())));
    }

    private String location(Suggestion suggestion) {
        if (suggestion.file() == null || suggestion.file().isBlank()) {
            return GENERAL_SUGGESTION;
        }
        if (suggestion.line() == null) {
            return suggestion.file();
        }
        return suggestion.file() + ":" + suggestion.line();
    }

    private void printHeading(String heading, String color) {
        out.println();
        out.println(style(color, heading));
    }

    /** Alinha as linhas seguintes de um texto com várias linhas ao recuo da primeira. */
    private String indentContinuation(String text, String indent) {
        if (text == null) {
            return "";
        }
        return text.strip().replace("\r\n", "\n").replace("\n", System.lineSeparator() + indent);
    }

    private String style(String ansiCode, String text) {
        return useColors ? ansiCode + text + RESET : text;
    }
}
