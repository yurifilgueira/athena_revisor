package br.com.athena.revisor.feedback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class FeedbackParserTest {

    private static final String COMPLETE_JSON = """
            {
              "resumo": "Adiciona um filtro que ignora arquivos binários no diff.",
              "pontos_positivos": ["Nomes claros", "Método pequeno"],
              "sugestoes": [
                {
                  "arquivo": "src/main/java/DiffFilter.java",
                  "linha": 42,
                  "problema": "Número mágico no limite de tamanho",
                  "por_que_importa": "Dificulta entender e mudar o limite",
                  "como_melhorar": "Extraia para uma constante com nome"
                }
              ],
              "para_estudar": ["Constantes em Java", "Clean Code"]
            }
            """;

    private final FeedbackParser parser = new FeedbackParser();

    /** Monta um JSON mínimo válido com uma única sugestão cujo trecho é informado. */
    private static String withSuggestion(String suggestionJson) {
        return """
                {
                  "resumo": "Resumo",
                  "sugestoes": [ %s ]
                }
                """.formatted(suggestionJson);
    }

    private static String suggestionJson(int index) {
        return """
                {"arquivo": "A.java", "problema": "problema %d"}""".formatted(index);
    }

    // ---------- Casos de sucesso ----------

    @Test
    @DisplayName("mapeia o resumo do JSON para o campo summary")
    void mapsSummary() {
        // Act
        Feedback feedback = parser.parse(COMPLETE_JSON);

        // Assert
        assertEquals("Adiciona um filtro que ignora arquivos binários no diff.", feedback.summary());
    }

    @Test
    @DisplayName("mapeia pontos_positivos para strengths mantendo a ordem")
    void mapsStrengths() {
        // Act
        Feedback feedback = parser.parse(COMPLETE_JSON);

        // Assert
        assertEquals(List.of("Nomes claros", "Método pequeno"), feedback.strengths());
    }

    @Test
    @DisplayName("mapeia para_estudar para topicsToStudy mantendo a ordem")
    void mapsTopicsToStudy() {
        // Act
        Feedback feedback = parser.parse(COMPLETE_JSON);

        // Assert
        assertEquals(List.of("Constantes em Java", "Clean Code"), feedback.topicsToStudy());
    }

    @Test
    @DisplayName("mapeia todos os campos de uma sugestão completa")
    void mapsCompleteSuggestion() {
        // Arrange
        Suggestion expected = new Suggestion(
                "src/main/java/DiffFilter.java",
                42,
                "Número mágico no limite de tamanho",
                "Dificulta entender e mudar o limite",
                "Extraia para uma constante com nome");

        // Act
        Feedback feedback = parser.parse(COMPLETE_JSON);

        // Assert
        assertEquals(List.of(expected), feedback.suggestions());
    }

    @Test
    @DisplayName("usa linha nula quando a sugestão não tem o campo linha")
    void nullLineWhenMissing() {
        // Arrange
        String json = withSuggestion("""
                {"arquivo": "A.java", "problema": "p"}""");

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertNull(feedback.suggestions().getFirst().line());
    }

    @ParameterizedTest(name = "linha = {0}")
    @ValueSource(strings = {"\"12\"", "\" 12 \"", "12"})
    @DisplayName("converte linha numérica ou texto só com dígitos em inteiro")
    void parsesNumericLine(String lineValue) {
        // Arrange
        String json = withSuggestion("""
                {"arquivo": "A.java", "linha": %s, "problema": "p"}""".formatted(lineValue));

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertEquals(12, feedback.suggestions().getFirst().line());
    }

    @ParameterizedTest(name = "linha = {0}")
    @ValueSource(strings = {"0", "-3", "\"10-15\"", "\"0\"", "\"-3\"", "\"doze\"", "\"\"",
            "12.5", "null", "true", "[12]", "{\"n\": 12}", "99999999999"})
    @DisplayName("usa linha nula quando o valor de linha é inválido")
    void nullLineWhenInvalid(String lineValue) {
        // Arrange
        String json = withSuggestion("""
                {"arquivo": "A.java", "linha": %s, "problema": "p"}""".formatted(lineValue));

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertNull(feedback.suggestions().getFirst().line());
    }

    @Test
    @DisplayName("mantém a sugestão mesmo quando a linha é inválida")
    void keepsSuggestionWithInvalidLine() {
        // Arrange
        String json = withSuggestion("""
                {"arquivo": "A.java", "linha": "10-15", "problema": "p"}""");

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertEquals(1, feedback.suggestions().size());
    }

    @Test
    @DisplayName("extrai o JSON de dentro de um bloco ```json de markdown")
    void extractsJsonFromMarkdownBlock() {
        // Arrange
        String response = "```json\n" + COMPLETE_JSON + "```";

        // Act
        Feedback feedback = parser.parse(response);

        // Assert
        assertEquals(parser.parse(COMPLETE_JSON), feedback);
    }

    @Test
    @DisplayName("ignora texto antes e depois do objeto JSON")
    void ignoresTextAroundJson() {
        // Arrange
        String response = "Aqui está o feedback do seu commit:\n\n" + COMPLETE_JSON
                + "\nEspero que ajude! Bons estudos.";

        // Act
        Feedback feedback = parser.parse(response);

        // Assert
        assertEquals(parser.parse(COMPLETE_JSON), feedback);
    }

    @Test
    @DisplayName("ignora campos desconhecidos no objeto e nas sugestões")
    void ignoresUnknownFields() {
        // Arrange
        String json = """
                {
                  "resumo": "Resumo",
                  "nota": 9.5,
                  "extra": {"qualquer": "coisa"},
                  "sugestoes": [
                    {"arquivo": "A.java", "problema": "p", "severidade": "alta"}
                  ]
                }
                """;

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertEquals("Resumo", feedback.summary());
        assertEquals(List.of(new Suggestion("A.java", null, "p", null, null)), feedback.suggestions());
    }

    @Test
    @DisplayName("devolve listas vazias quando os campos opcionais estão ausentes")
    void emptyListsWhenOptionalFieldsMissing() {
        // Arrange
        String json = """
                {"resumo": "Só o resumo"}
                """;

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertTrue(feedback.strengths().isEmpty());
        assertTrue(feedback.suggestions().isEmpty());
        assertTrue(feedback.topicsToStudy().isEmpty());
    }

    @Test
    @DisplayName("devolve listas vazias quando os campos opcionais não são listas")
    void emptyListsWhenOptionalFieldsAreNotArrays() {
        // Arrange
        String json = """
                {
                  "resumo": "Resumo",
                  "pontos_positivos": "um texto solto",
                  "sugestoes": {"problema": "p"},
                  "para_estudar": null
                }
                """;

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertTrue(feedback.strengths().isEmpty());
        assertTrue(feedback.suggestions().isEmpty());
        assertTrue(feedback.topicsToStudy().isEmpty());
    }

    @Test
    @DisplayName("descarta itens em branco ou que não são texto nas listas de texto")
    void discardsBlankAndNonTextListItems() {
        // Arrange
        String json = """
                {
                  "resumo": "Resumo",
                  "pontos_positivos": ["Bom", "", "   ", 42, null, {"a": 1}],
                  "para_estudar": ["  ", "Records"]
                }
                """;

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertEquals(List.of("Bom"), feedback.strengths());
        assertEquals(List.of("Records"), feedback.topicsToStudy());
    }

    @ParameterizedTest(name = "sugestão = {0}")
    @ValueSource(strings = {
            "{\"arquivo\": \"A.java\", \"por_que_importa\": \"w\"}",
            "{\"arquivo\": \"A.java\", \"problema\": \"\"}",
            "{\"arquivo\": \"A.java\", \"problema\": \"   \"}",
            "{\"arquivo\": \"A.java\", \"problema\": 7}",
            "\"problema solto em texto\"",
            "null"})
    @DisplayName("descarta sugestões sem problema válido")
    void discardsSuggestionWithoutProblem(String suggestion) {
        // Arrange
        String json = withSuggestion(suggestion);

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertTrue(feedback.suggestions().isEmpty());
    }

    @Test
    @DisplayName("mantém sugestão sem arquivo (sobre a mensagem do commit) com arquivo nulo")
    void keepsSuggestionWithoutFile() {
        // Arrange
        String json = withSuggestion("""
                {
                  "problema": "A mensagem do commit é vaga",
                  "por_que_importa": "Ajuda a entender o histórico",
                  "como_melhorar": "Descreva o que mudou e por quê"
                }""");

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        Suggestion suggestion = feedback.suggestions().getFirst();
        assertNull(suggestion.file());
        assertEquals("A mensagem do commit é vaga", suggestion.problem());
    }

    @Test
    @DisplayName("mantém apenas as primeiras MAX_SUGGESTIONS sugestões, na ordem original")
    void keepsOnlyFirstSuggestionsInOrder() {
        // Arrange
        int total = FeedbackParser.MAX_SUGGESTIONS + 3;
        String items = String.join(",", IntStream.rangeClosed(1, total)
                .mapToObj(FeedbackParserTest::suggestionJson).toList());
        String json = withSuggestion(items);

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        List<String> problems = feedback.suggestions().stream().map(Suggestion::problem).toList();
        List<String> expected = IntStream.rangeClosed(1, FeedbackParser.MAX_SUGGESTIONS)
                .mapToObj(i -> "problema " + i).toList();
        assertEquals(expected, problems);
    }

    @Test
    @DisplayName("sugestões descartadas não contam para o limite de MAX_SUGGESTIONS")
    void discardedSuggestionsDoNotCountTowardsLimit() {
        // Arrange
        String invalid = "{\"arquivo\": \"A.java\"}";
        String valid = String.join(",", IntStream.rangeClosed(1, FeedbackParser.MAX_SUGGESTIONS)
                .mapToObj(FeedbackParserTest::suggestionJson).toList());
        String json = withSuggestion(invalid + "," + invalid + "," + valid);

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertEquals(FeedbackParser.MAX_SUGGESTIONS, feedback.suggestions().size());
    }

    @Test
    @DisplayName("remove espaços em branco no início e no fim dos textos")
    void stripsWhitespace() {
        // Arrange
        String json = """
                {
                  "resumo": "  Resumo com espaços \\n ",
                  "pontos_positivos": ["  Bom nome  "],
                  "sugestoes": [
                    {
                      "arquivo": " A.java ",
                      "problema": "\\t problema ",
                      "por_que_importa": " porque ",
                      "como_melhorar": " assim "
                    }
                  ],
                  "para_estudar": [" Records "]
                }
                """;

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertEquals("Resumo com espaços", feedback.summary());
        assertEquals(List.of("Bom nome"), feedback.strengths());
        assertEquals(List.of(new Suggestion("A.java", null, "problema", "porque", "assim")),
                feedback.suggestions());
        assertEquals(List.of("Records"), feedback.topicsToStudy());
    }

    @Test
    @DisplayName("usa nulo nos campos de texto opcionais em branco de uma sugestão")
    void blankOptionalSuggestionFieldsBecomeNull() {
        // Arrange
        String json = withSuggestion("""
                {"arquivo": "  ", "problema": "p", "por_que_importa": "", "como_melhorar": 3}""");

        // Act
        Feedback feedback = parser.parse(json);

        // Assert
        assertEquals(new Suggestion(null, null, "p", null, null), feedback.suggestions().getFirst());
    }

    // ---------- Casos de falha ----------

    @ParameterizedTest(name = "resposta = [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\n\t  \n"})
    @DisplayName("lança exceção com mensagem clara quando a resposta é nula ou vazia")
    void failsOnNullOrBlankResponse(String response) {
        // Act
        FeedbackParseException exception =
                assertThrows(FeedbackParseException.class, () -> parser.parse(response));

        // Assert
        assertEquals("O LLM devolveu uma resposta vazia.", exception.getMessage());
    }

    @ParameterizedTest(name = "resposta = {0}")
    @ValueSource(strings = {
            "Desculpe, não consegui analisar este commit.",
            "[\"sem\", \"objeto\"]",
            "} texto invertido {"})
    @DisplayName("lança exceção quando a resposta não contém um objeto JSON")
    void failsWhenNoJsonObject(String response) {
        // Act
        FeedbackParseException exception =
                assertThrows(FeedbackParseException.class, () -> parser.parse(response));

        // Assert
        assertEquals("A resposta do LLM não contém um objeto JSON.", exception.getMessage());
    }

    @ParameterizedTest(name = "resposta = {0}")
    @ValueSource(strings = {
            "{\"resumo\": \"sem fechar aspas}",
            "{\"resumo\": \"a\",, \"sugestoes\": []}",
            "{resumo: 'aspas simples'}",
            "{\"resumo\": \"a\"} {\"resumo\": \"b\"}"})
    @DisplayName("lança exceção de JSON inválido quando o JSON está malformado")
    void failsOnMalformedJson(String response) {
        // Act
        FeedbackParseException exception =
                assertThrows(FeedbackParseException.class, () -> parser.parse(response));

        // Assert
        assertEquals("A resposta do LLM não é um JSON válido.", exception.getMessage());
    }

    @Test
    @DisplayName("preserva a causa original quando o JSON é inválido")
    void keepsCauseOnMalformedJson() {
        // Arrange
        String response = "{\"resumo\": }";

        // Act
        FeedbackParseException exception =
                assertThrows(FeedbackParseException.class, () -> parser.parse(response));

        // Assert
        assertNotNull(exception.getCause());
    }

    @Test
    @DisplayName("lança exceção quando a resposta é uma lista JSON de objetos em vez de um objeto")
    void failsOnJsonArrayOfObjects() {
        // Arrange
        String response = "[{\"resumo\": \"a\"}, {\"resumo\": \"b\"}]";

        // Act
        FeedbackParseException exception =
                assertThrows(FeedbackParseException.class, () -> parser.parse(response));

        // Assert
        assertTrue(exception.getMessage().contains("JSON"), exception.getMessage());
    }

    @ParameterizedTest(name = "json = {0}")
    @ValueSource(strings = {
            "{\"pontos_positivos\": [\"bom\"]}",
            "{\"resumo\": \"\"}",
            "{\"resumo\": \"   \"}",
            "{\"resumo\": null}",
            "{\"resumo\": 42}",
            "{\"resumo\": [\"a\"]}"})
    @DisplayName("lança exceção citando o campo resumo quando ele está ausente, em branco ou não é texto")
    void failsWhenSummaryMissingOrBlank(String json) {
        // Act
        FeedbackParseException exception =
                assertThrows(FeedbackParseException.class, () -> parser.parse(json));

        // Assert
        assertEquals("A resposta do LLM não tem o campo obrigatório \"resumo\".", exception.getMessage());
    }
}
