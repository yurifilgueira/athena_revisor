package br.com.athena.revisor.feedback;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class FeedbackPrinterTest {

    private static final String NL = System.lineSeparator();
    private static final String ESC = "\u001B";
    private static final String RESET = "\u001B[0m";

    private static Suggestion suggestion(String file, Integer line) {
        return new Suggestion(file, line, "problema", "porque", "como");
    }

    private static Feedback fullFeedback() {
        return new Feedback(
                "Adiciona a classe Calculadora.",
                List.of("Bons nomes de variáveis"),
                List.of(new Suggestion("Calc.java", 10, "Divisão por zero",
                        "O programa quebra", "Verifique o divisor")),
                List.of("Tratamento de exceções"));
    }

    private static Feedback feedbackWithSuggestions(Suggestion... suggestions) {
        return new Feedback("resumo", List.of("ponto"), List.of(suggestions), List.of("tópico"));
    }

    private static String render(Feedback feedback, boolean useColors) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        new FeedbackPrinter(out, useColors).print(feedback);
        out.flush();
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private static String render(Feedback feedback) {
        return render(feedback, false);
    }

    @Test
    @DisplayName("exibe as quatro seções com seu conteúdo, na ordem Resumo, Pontos positivos, Sugestões, Para estudar")
    void printsFourSectionsInOrder() {
        // Arrange
        Feedback feedback = fullFeedback();

        // Act
        String output = render(feedback);

        // Assert
        int summary = output.indexOf(NL + "Resumo" + NL + "  Adiciona a classe Calculadora.");
        int strengths = output.indexOf(NL + "Pontos positivos" + NL + "  + Bons nomes de variáveis");
        int suggestions = output.indexOf(NL + "Sugestões" + NL + "  1. Calc.java:10");
        int topics = output.indexOf(NL + "Para estudar" + NL + "  - Tratamento de exceções");
        assertTrue(summary >= 0, output);
        assertTrue(strengths > summary, output);
        assertTrue(suggestions > strengths, output);
        assertTrue(topics > suggestions, output);
    }

    @Test
    @DisplayName("exibe o título do feedback")
    void printsTitle() {
        // Arrange
        Feedback feedback = fullFeedback();

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains(FeedbackPrinter.TITLE + NL), output);
    }

    @Test
    @DisplayName("mostra a localização da sugestão como arquivo:linha")
    void showsFileAndLine() {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(suggestion("src/Main.java", 42));

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains("  1. src/Main.java:42" + NL), output);
    }

    @Test
    @DisplayName("mostra só o arquivo quando a linha é nula")
    void showsOnlyFileWhenLineIsNull() {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(suggestion("src/Main.java", null));

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains("  1. src/Main.java" + NL), output);
        assertFalse(output.contains("src/Main.java:"), output);
    }

    @ParameterizedTest(name = "arquivo = \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    @DisplayName("mostra o texto de sugestão geral quando o arquivo é nulo ou em branco")
    void showsGeneralSuggestionWhenFileIsBlank(String file) {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(suggestion(file, 3));

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains("  1. " + FeedbackPrinter.GENERAL_SUGGESTION + NL), output);
    }

    @Test
    @DisplayName("exibe os detalhes Problema, Por que importa e Como melhorar, nessa ordem")
    void printsSuggestionDetailsInOrder() {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(
                new Suggestion("A.java", 1, "Nome vago", "Dificulta a leitura", "Use nomes descritivos"));

        // Act
        String output = render(feedback);

        // Assert
        String expected = "     Problema: Nome vago" + NL
                + "     Por que importa: Dificulta a leitura" + NL
                + "     Como melhorar: Use nomes descritivos" + NL;
        assertTrue(output.contains(expected), output);
    }

    @ParameterizedTest(name = "problema = \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "\n"})
    @DisplayName("omite o detalhe Problema quando ele é nulo ou em branco")
    void omitsBlankProblem(String problem) {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(new Suggestion("A.java", 1, problem, "porque", "como"));

        // Act
        String output = render(feedback);

        // Assert
        assertFalse(output.contains("Problema:"), output);
        assertTrue(output.contains("Por que importa: porque"), output);
    }

    @ParameterizedTest(name = "por que importa = \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("omite o detalhe Por que importa quando ele é nulo ou em branco")
    void omitsBlankWhyItMatters(String whyItMatters) {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(new Suggestion("A.java", 1, "problema", whyItMatters, "como"));

        // Act
        String output = render(feedback);

        // Assert
        assertFalse(output.contains("Por que importa:"), output);
        assertTrue(output.contains("Problema: problema"), output);
    }

    @ParameterizedTest(name = "como melhorar = \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("omite o detalhe Como melhorar quando ele é nulo ou em branco")
    void omitsBlankHowToImprove(String howToImprove) {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(new Suggestion("A.java", 1, "problema", "porque", howToImprove));

        // Act
        String output = render(feedback);

        // Assert
        assertFalse(output.contains("Como melhorar:"), output);
        assertTrue(output.contains("Por que importa: porque"), output);
    }

    @Test
    @DisplayName("numera as sugestões em ordem a partir de 1")
    void numbersSuggestionsInOrder() {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(
                suggestion("Primeiro.java", 1), suggestion("Segundo.java", 2), suggestion("Terceiro.java", 3));

        // Act
        String output = render(feedback);

        // Assert
        int first = output.indexOf("  1. Primeiro.java:1" + NL);
        int second = output.indexOf("  2. Segundo.java:2" + NL);
        int third = output.indexOf("  3. Terceiro.java:3" + NL);
        assertTrue(first >= 0, output);
        assertTrue(second > first, output);
        assertTrue(third > second, output);
    }

    @Test
    @DisplayName("exibe a mensagem de nenhuma sugestão quando a lista de sugestões está vazia")
    void printsNoSuggestionsMessage() {
        // Arrange
        Feedback feedback = new Feedback("resumo", List.of("ponto"), List.of(), List.of("tópico"));

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains("Sugestões" + NL + "  " + FeedbackPrinter.NO_SUGGESTIONS + NL), output);
    }

    @Test
    @DisplayName("omite a seção Pontos positivos quando não há pontos positivos")
    void omitsStrengthsSectionWhenEmpty() {
        // Arrange
        Feedback feedback = new Feedback("resumo", List.of(), List.of(), List.of("tópico"));

        // Act
        String output = render(feedback);

        // Assert
        assertFalse(output.contains("Pontos positivos"), output);
    }

    @Test
    @DisplayName("omite a seção Para estudar quando não há tópicos")
    void omitsTopicsSectionWhenEmpty() {
        // Arrange
        Feedback feedback = new Feedback("resumo", List.of("ponto"), List.of(), List.of());

        // Act
        String output = render(feedback);

        // Assert
        assertFalse(output.contains("Para estudar"), output);
    }

    @Test
    @DisplayName("alinha as linhas seguintes do resumo com várias linhas ao recuo da primeira")
    void indentsMultiLineSummary() {
        // Arrange
        Feedback feedback = new Feedback("Primeira linha\nSegunda linha", List.of(), List.of(), List.of());

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains("  Primeira linha" + NL + "  Segunda linha" + NL), output);
    }

    @Test
    @DisplayName("alinha as linhas seguintes de um item de lista com várias linhas após o marcador")
    void indentsMultiLineBulletItem() {
        // Arrange
        Feedback feedback = new Feedback("resumo", List.of("Linha um\r\nLinha dois"), List.of(), List.of());

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains("  + Linha um" + NL + "    Linha dois" + NL), output);
    }

    @Test
    @DisplayName("alinha as linhas seguintes de um detalhe com várias linhas após o rótulo")
    void indentsMultiLineDetail() {
        // Arrange
        Feedback feedback = feedbackWithSuggestions(
                new Suggestion("A.java", 1, "Linha um\nLinha dois", null, null));
        String prefix = "     Problema: ";

        // Act
        String output = render(feedback);

        // Assert
        String expected = prefix + "Linha um" + NL + " ".repeat(prefix.length()) + "Linha dois" + NL;
        assertTrue(output.contains(expected), output);
    }

    @Test
    @DisplayName("não lança exceção quando o resumo é nulo")
    void doesNotThrowWhenSummaryIsNull() {
        // Arrange
        Feedback feedback = new Feedback(null, List.of(), List.of(), List.of());

        // Act / Assert
        String output = assertDoesNotThrow(() -> render(feedback));
        assertTrue(output.contains("Resumo" + NL), output);
        assertFalse(output.contains("null"), output);
    }

    @Test
    @DisplayName("preserva acentos na saída em UTF-8")
    void preservesAccents() {
        // Arrange
        Feedback feedback = new Feedback("Esta ação é importante.", List.of("Atenção à indentação"),
                List.of(), List.of("Programação orientada a objetos"));

        // Act
        String output = render(feedback);

        // Assert
        assertTrue(output.contains("Esta ação é importante."), output);
        assertTrue(output.contains("Atenção à indentação"), output);
        assertTrue(output.contains("Programação orientada a objetos"), output);
    }

    @Test
    @DisplayName("não emite códigos ANSI quando as cores estão desativadas")
    void noAnsiCodesWithoutColors() {
        // Arrange
        Feedback feedback = fullFeedback();

        // Act
        String output = render(feedback, false);

        // Assert
        assertFalse(output.contains(ESC), output);
    }

    @Test
    @DisplayName("envolve os títulos das seções com código ANSI e reset quando as cores estão ativadas")
    void headingsHaveAnsiCodesWithColors() {
        // Arrange
        Feedback feedback = fullFeedback();

        // Act
        String output = render(feedback, true);

        // Assert
        for (String heading : List.of("Resumo", "Pontos positivos", "Sugestões", "Para estudar")) {
            assertTrue(output.matches("(?s).*\u001B\\[\\d+m" + heading + "\u001B\\[0m.*"),
                    "título sem cor: " + heading);
        }
        assertTrue(output.contains(RESET), output);
    }
}
