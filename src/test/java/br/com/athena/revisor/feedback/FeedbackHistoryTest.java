package br.com.athena.revisor.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.athena.revisor.git.CommitInfo;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class FeedbackHistoryTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-01T18:30:15Z"), ZoneId.of("America/Sao_Paulo"));
    private static final String HASH = "abc1234def5678abc1234def5678abc1234def56";
    private static final String BASE_NAME = "2026-12-01_15-30-15_abc1234";
    private static final String MODEL = "openai/gpt-4o-mini";

    @TempDir
    Path tempDir;

    private static CommitInfo commit(String message) {
        return new CommitInfo(HASH, message, "diff", false);
    }

    private static CommitInfo commit() {
        return commit("Adiciona calculadora");
    }

    private static Feedback feedback(List<String> strengths, List<Suggestion> suggestions,
                                     List<String> topics) {
        return new Feedback("Adiciona a classe Calculadora.", strengths, suggestions, topics);
    }

    private static Feedback fullFeedback() {
        return feedback(
                List.of("Bons nomes de variáveis"),
                List.of(new Suggestion("Calc.java", 10, "Divisão por zero",
                        "O programa quebra", "Verifique o divisor")),
                List.of("Tratamento de exceções"));
    }

    private static Feedback feedbackWithSuggestions(Suggestion... suggestions) {
        return feedback(List.of("ponto"), List.of(suggestions), List.of("tópico"));
    }

    private String saveMarkdown(CommitInfo commit, String model, Feedback feedback)
            throws IOException {
        List<Path> paths = new FeedbackHistory(tempDir, CLOCK).save(commit, model, feedback);
        return Files.readString(paths.get(0), StandardCharsets.UTF_8);
    }

    private String saveJson(CommitInfo commit, String model, Feedback feedback) throws IOException {
        List<Path> paths = new FeedbackHistory(tempDir, CLOCK).save(commit, model, feedback);
        return Files.readString(paths.get(1), StandardCharsets.UTF_8);
    }

    private JsonNode saveJsonTree(CommitInfo commit, String model, Feedback feedback)
            throws IOException {
        return JsonMapper.builder().build().readTree(saveJson(commit, model, feedback));
    }

    // ---------- diretório e nomes de arquivo ----------

    @Test
    @DisplayName("cria o diretório do histórico, inclusive os pais, quando ele não existe")
    void createsMissingDirectories() {
        // Arrange
        Path directory = tempDir.resolve(".athena").resolve("historico");
        FeedbackHistory history = new FeedbackHistory(directory, CLOCK);

        // Act
        history.save(commit(), MODEL, fullFeedback());

        // Assert
        assertTrue(Files.isDirectory(directory));
    }

    @Test
    @DisplayName("devolve os caminhos .md e .json com data, hora no fuso do relógio e hash curto")
    void returnsMarkdownAndJsonPathsNamedByTimeAndShortHash() {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);

        // Act
        List<Path> paths = history.save(commit(), MODEL, fullFeedback());

        // Assert
        assertEquals(List.of(tempDir.resolve(BASE_NAME + ".md"), tempDir.resolve(BASE_NAME + ".json")),
                paths);
    }

    @Test
    @DisplayName("cria os dois arquivos no disco")
    void createsBothFiles() {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);

        // Act
        List<Path> paths = history.save(commit(), MODEL, fullFeedback());

        // Assert
        assertTrue(Files.isRegularFile(paths.get(0)));
        assertTrue(Files.isRegularFile(paths.get(1)));
    }

    @Test
    @DisplayName("usa o hash inteiro no nome quando ele tem menos de 7 caracteres")
    void usesWholeHashWhenShorterThanSeven() {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);

        // Act
        List<Path> paths = history.save(
                new CommitInfo("abc", "msg", "", false), MODEL, fullFeedback());

        // Assert
        assertEquals("2026-12-01_15-30-15_abc.md", paths.get(0).getFileName().toString());
    }

    @Test
    @DisplayName("acrescenta o sufixo -2 quando já existe um feedback com o mesmo nome")
    void addsSuffixTwoOnNameCollision() {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);
        history.save(commit(), MODEL, fullFeedback());

        // Act
        List<Path> second = history.save(commit(), MODEL, fullFeedback());

        // Assert
        assertEquals(List.of(tempDir.resolve(BASE_NAME + "-2.md"),
                tempDir.resolve(BASE_NAME + "-2.json")), second);
    }

    @Test
    @DisplayName("acrescenta o sufixo -3 no terceiro feedback com o mesmo nome")
    void addsSuffixThreeOnSecondCollision() {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);
        history.save(commit(), MODEL, fullFeedback());
        history.save(commit(), MODEL, fullFeedback());

        // Act
        List<Path> third = history.save(commit(), MODEL, fullFeedback());

        // Assert
        assertEquals(List.of(tempDir.resolve(BASE_NAME + "-3.md"),
                tempDir.resolve(BASE_NAME + "-3.json")), third);
    }

    @Test
    @DisplayName("não sobrescreve o feedback anterior quando o nome se repete")
    void doesNotOverwriteExistingFeedback() throws IOException {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);
        List<Path> first = history.save(commit("Primeira mensagem"), MODEL, fullFeedback());
        String firstMarkdown = Files.readString(first.get(0));
        String firstJson = Files.readString(first.get(1));

        // Act
        history.save(commit("Segunda mensagem"), MODEL, fullFeedback());

        // Assert
        assertEquals(firstMarkdown, Files.readString(first.get(0)));
        assertEquals(firstJson, Files.readString(first.get(1)));
    }

    @Test
    @DisplayName("pula o nome quando só o .json com aquele nome já existe")
    void skipsNameWhenOnlyJsonExists() throws IOException {
        // Arrange
        Files.writeString(tempDir.resolve(BASE_NAME + ".json"), "{}");
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);

        // Act
        List<Path> paths = history.save(commit(), MODEL, fullFeedback());

        // Assert
        assertEquals(tempDir.resolve(BASE_NAME + "-2.md"), paths.get(0));
        assertEquals("{}", Files.readString(tempDir.resolve(BASE_NAME + ".json")));
    }

    // ---------- Markdown ----------

    @Test
    @DisplayName("Markdown tem título com o hash curto do commit")
    void markdownHasTitleWithShortHash() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL, fullFeedback());

        // Assert
        assertTrue(md.startsWith("# Feedback do commit abc1234\n"), md);
    }

    @Test
    @DisplayName("Markdown mostra a data no formato dd/MM/yyyy HH:mm no fuso do relógio")
    void markdownShowsDisplayDate() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL, fullFeedback());

        // Assert
        assertTrue(md.contains("- **Data:** 01/12/2026 15:30\n"), md);
    }

    @Test
    @DisplayName("Markdown mostra o modelo quando ele foi informado")
    void markdownShowsModel() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL, fullFeedback());

        // Assert
        assertTrue(md.contains("- **Modelo:** " + MODEL + "\n"), md);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("Markdown omite a linha do modelo quando ele é nulo ou em branco")
    void markdownOmitsBlankModel(String model) throws IOException {
        // Act
        String md = saveMarkdown(commit(), model, fullFeedback());

        // Assert
        assertFalse(md.contains("Modelo"), md);
    }

    @Test
    @DisplayName("Markdown mostra a mensagem do commit com várias linhas como citação")
    void markdownQuotesMultilineCommitMessage() throws IOException {
        // Arrange
        CommitInfo commit = commit("Adiciona calculadora\n\nInclui soma e subtração");

        // Act
        String md = saveMarkdown(commit, MODEL, fullFeedback());

        // Assert
        assertTrue(md.contains("- **Mensagem do commit:**\n\n"
                + "> Adiciona calculadora\n>\n> Inclui soma e subtração\n"), md);
    }

    @Test
    @DisplayName("Markdown tem as seções Resumo, Pontos positivos, Sugestões e Para estudar, nessa ordem")
    void markdownHasSectionsInOrder() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL, fullFeedback());

        // Assert
        int summary = md.indexOf("\n## Resumo\n\nAdiciona a classe Calculadora.\n");
        int strengths = md.indexOf("\n## Pontos positivos\n\n- Bons nomes de variáveis\n");
        int suggestions = md.indexOf("\n## Sugestões\n\n");
        int topics = md.indexOf("\n## Para estudar\n\n- Tratamento de exceções\n");
        assertTrue(summary >= 0 && summary < strengths && strengths < suggestions
                && suggestions < topics, md);
    }

    @Test
    @DisplayName("Markdown omite a seção Pontos positivos quando a lista está vazia")
    void markdownOmitsEmptyStrengths() throws IOException {
        // Arrange
        Feedback feedback = feedback(List.of(), List.of(), List.of("tópico"));

        // Act
        String md = saveMarkdown(commit(), MODEL, feedback);

        // Assert
        assertFalse(md.contains("## Pontos positivos"), md);
    }

    @Test
    @DisplayName("Markdown omite a seção Para estudar quando a lista está vazia")
    void markdownOmitsEmptyTopics() throws IOException {
        // Arrange
        Feedback feedback = feedback(List.of("ponto"), List.of(), List.of());

        // Act
        String md = saveMarkdown(commit(), MODEL, feedback);

        // Assert
        assertFalse(md.contains("## Para estudar"), md);
    }

    @Test
    @DisplayName("Markdown mantém a seção Sugestões com aviso quando não há sugestões")
    void markdownShowsNoSuggestionsMessage() throws IOException {
        // Arrange
        Feedback feedback = feedback(List.of("ponto"), List.of(), List.of("tópico"));

        // Act
        String md = saveMarkdown(commit(), MODEL, feedback);

        // Assert
        assertTrue(md.contains("## Sugestões\n\n" + FeedbackPrinter.NO_SUGGESTIONS + "\n"), md);
    }

    @Test
    @DisplayName("Markdown mostra arquivo e linha no título da sugestão")
    void markdownShowsFileAndLine() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL,
                feedbackWithSuggestions(new Suggestion("Calc.java", 10, "p", "w", "h")));

        // Assert
        assertTrue(md.contains("### 1. `Calc.java`, linha 10\n"), md);
    }

    @Test
    @DisplayName("Markdown mostra só o arquivo quando a sugestão não tem linha")
    void markdownShowsFileOnly() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL,
                feedbackWithSuggestions(new Suggestion("Calc.java", null, "p", "w", "h")));

        // Assert
        assertTrue(md.contains("### 1. `Calc.java`\n"), md);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("Markdown mostra sugestão geral quando a sugestão não tem arquivo")
    void markdownShowsGeneralSuggestion(String file) throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL,
                feedbackWithSuggestions(new Suggestion(file, 3, "p", "w", "h")));

        // Assert
        assertTrue(md.contains("### 1. " + FeedbackPrinter.GENERAL_SUGGESTION + "\n"), md);
    }

    @Test
    @DisplayName("Markdown numera as sugestões na ordem recebida")
    void markdownNumbersSuggestions() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL, feedbackWithSuggestions(
                new Suggestion("A.java", null, "p", "w", "h"),
                new Suggestion("B.java", null, "p", "w", "h")));

        // Assert
        assertTrue(md.indexOf("### 1. `A.java`") < md.indexOf("### 2. `B.java`"), md);
    }

    @Test
    @DisplayName("Markdown mostra problema, por que importa e como melhorar de cada sugestão")
    void markdownShowsSuggestionDetails() throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL, fullFeedback());

        // Assert
        assertTrue(md.contains("**Problema:** Divisão por zero\n\n"
                + "**Por que importa:** O programa quebra\n\n"
                + "**Como melhorar:** Verifique o divisor\n\n"), md);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("Markdown omite os detalhes da sugestão que estão vazios")
    void markdownOmitsBlankDetails(String blank) throws IOException {
        // Act
        String md = saveMarkdown(commit(), MODEL,
                feedbackWithSuggestions(new Suggestion("A.java", 1, "Problema real", blank, blank)));

        // Assert
        assertTrue(md.contains("**Problema:** Problema real"), md);
        assertFalse(md.contains("Por que importa"), md);
        assertFalse(md.contains("Como melhorar"), md);
    }

    @Test
    @DisplayName("Markdown é gravado em UTF-8 preservando acentos")
    void markdownPreservesAccentsInUtf8() throws IOException {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);

        // Act
        List<Path> paths = history.save(commit("Corrige função de ação"), MODEL, fullFeedback());

        // Assert
        String md = new String(Files.readAllBytes(paths.get(0)), StandardCharsets.UTF_8);
        assertTrue(md.contains("> Corrige função de ação"), md);
        assertTrue(md.contains("- Tratamento de exceções"), md);
    }

    // ---------- JSON ----------

    @Test
    @DisplayName("JSON guarda o hash completo e a mensagem do commit")
    void jsonHasCommitData() throws IOException {
        // Act
        JsonNode json = saveJsonTree(commit("Linha 1\n\nLinha 2"), MODEL, fullFeedback());

        // Assert
        assertEquals(HASH, json.get("commit").get("hash").stringValue());
        assertEquals("Linha 1\n\nLinha 2", json.get("commit").get("mensagem").stringValue());
    }

    @Test
    @DisplayName("JSON guarda o modelo usado")
    void jsonHasModel() throws IOException {
        // Act
        JsonNode json = saveJsonTree(commit(), MODEL, fullFeedback());

        // Assert
        assertEquals(MODEL, json.get("modelo").stringValue());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("JSON grava modelo como null quando ele é nulo ou em branco")
    void jsonHasNullModelWhenBlank(String model) throws IOException {
        // Act
        JsonNode json = saveJsonTree(commit(), model, fullFeedback());

        // Assert
        assertTrue(json.has("modelo"));
        assertTrue(json.get("modelo").isNull());
    }

    @Test
    @DisplayName("JSON guarda a data em ISO 8601 com o deslocamento do fuso")
    void jsonHasIsoOffsetDate() throws IOException {
        // Act
        JsonNode json = saveJsonTree(commit(), MODEL, fullFeedback());

        // Assert
        String date = json.get("data").stringValue();
        assertEquals("2026-12-01T15:30:15-03:00", date);
        assertEquals(Instant.parse("2026-12-01T18:30:15Z"), OffsetDateTime.parse(date).toInstant());
    }

    @Test
    @DisplayName("JSON usa os mesmos nomes de campo do feedback devolvido pelo LLM")
    void jsonHasFeedbackFields() throws IOException {
        // Act
        JsonNode json = saveJsonTree(commit(), MODEL, fullFeedback());

        // Assert
        assertEquals("Adiciona a classe Calculadora.", json.get("resumo").stringValue());
        assertEquals("Bons nomes de variáveis", json.get("pontos_positivos").get(0).stringValue());
        assertEquals("Tratamento de exceções", json.get("para_estudar").get(0).stringValue());
        JsonNode suggestion = json.get("sugestoes").get(0);
        assertEquals("Calc.java", suggestion.get("arquivo").stringValue());
        assertEquals(10, suggestion.get("linha").intValue());
        assertEquals("Divisão por zero", suggestion.get("problema").stringValue());
        assertEquals("O programa quebra", suggestion.get("por_que_importa").stringValue());
        assertEquals("Verifique o divisor", suggestion.get("como_melhorar").stringValue());
    }

    @Test
    @DisplayName("JSON grava listas vazias como arrays vazios")
    void jsonWritesEmptyListsAsEmptyArrays() throws IOException {
        // Act
        JsonNode json = saveJsonTree(commit(), MODEL, feedback(List.of(), List.of(), List.of()));

        // Assert
        assertTrue(json.get("pontos_positivos").isArray() && json.get("pontos_positivos").isEmpty());
        assertTrue(json.get("sugestoes").isArray() && json.get("sugestoes").isEmpty());
        assertTrue(json.get("para_estudar").isArray() && json.get("para_estudar").isEmpty());
    }

    @Test
    @DisplayName("JSON salvo é lido de volta pelo FeedbackParser com o mesmo conteúdo")
    void jsonRoundTripsThroughParser() throws IOException {
        // Arrange
        Feedback original = fullFeedback();

        // Act
        Feedback parsed = new FeedbackParser().parse(saveJson(commit(), MODEL, original));

        // Assert
        assertEquals(original, parsed);
    }

    @Test
    @DisplayName("JSON mantém arquivo e linha nulos ao ser lido de volta pelo FeedbackParser")
    void jsonRoundTripKeepsNullFileAndLine() throws IOException {
        // Arrange
        Feedback original = feedbackWithSuggestions(
                new Suggestion(null, null, "Mensagem vaga", "Dificulta o histórico", "Seja específico"),
                new Suggestion("Calc.java", null, "Sem testes", "Bugs passam", "Escreva testes"));

        // Act
        Feedback parsed = new FeedbackParser().parse(saveJson(commit(), MODEL, original));

        // Assert
        assertEquals(original, parsed);
    }

    @Test
    @DisplayName("JSON é gravado em UTF-8 preservando acentos")
    void jsonPreservesAccentsInUtf8() throws IOException {
        // Arrange
        FeedbackHistory history = new FeedbackHistory(tempDir, CLOCK);

        // Act
        List<Path> paths = history.save(commit("Corrige função de ação"), MODEL, fullFeedback());

        // Assert
        String json = new String(Files.readAllBytes(paths.get(1)), StandardCharsets.UTF_8);
        assertTrue(json.contains("Corrige função de ação"), json);
    }

    // ---------- falhas ----------

    @Test
    @DisplayName("lança FeedbackHistoryException quando o caminho do histórico é um arquivo comum")
    void throwsWhenDirectoryIsARegularFile() throws IOException {
        // Arrange
        Path notADirectory = Files.writeString(tempDir.resolve("historico"), "não sou pasta");
        FeedbackHistory history = new FeedbackHistory(notADirectory, CLOCK);

        // Act
        FeedbackHistoryException error = assertThrows(FeedbackHistoryException.class,
                () -> history.save(commit(), MODEL, fullFeedback()));

        // Assert
        assertEquals("Não foi possível salvar o feedback em " + notADirectory + ".",
                error.getMessage());
        assertInstanceOf(IOException.class, error.getCause());
    }

    @Test
    @DisplayName("não altera o arquivo comum que estava no lugar do diretório")
    void keepsRegularFileUntouchedOnFailure() throws IOException {
        // Arrange
        Path notADirectory = Files.writeString(tempDir.resolve("historico"), "não sou pasta");
        FeedbackHistory history = new FeedbackHistory(notADirectory, CLOCK);

        // Act
        assertThrows(FeedbackHistoryException.class,
                () -> history.save(commit(), MODEL, fullFeedback()));

        // Assert
        assertEquals("não sou pasta", Files.readString(notADirectory));
    }
}
