package br.com.athena.revisor.review;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.athena.revisor.feedback.FeedbackHistory;
import br.com.athena.revisor.feedback.FeedbackParseException;
import br.com.athena.revisor.feedback.FeedbackParser;
import br.com.athena.revisor.feedback.FeedbackPrinter;
import br.com.athena.revisor.git.CommitInfo;
import br.com.athena.revisor.git.CommitSource;
import br.com.athena.revisor.git.DiffFilter;
import br.com.athena.revisor.llm.FakeLlmClient;
import br.com.athena.revisor.llm.LlmException;
import br.com.athena.revisor.llm.LlmHttpException;
import br.com.athena.revisor.llm.LlmTimeoutException;
import br.com.athena.revisor.llm.MissingApiKeyException;
import br.com.athena.revisor.prompt.PromptBuilder;
import tools.jackson.databind.json.JsonMapper;

/**
 * Testa a revisão de ponta a ponta com as classes reais de filtro, prompt, parser, impressão
 * e histórico; só o commit (fake de {@link CommitSource}) e o LLM ({@link FakeLlmClient})
 * são falsos. Nenhum teste usa rede ou git.
 */
class ReviewServiceTest {

    private static final String HASH = "0123456789abcdef0123456789abcdef01234567";
    private static final String MESSAGE = "Corrige divisão por zero";
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-03-10T14:30:00Z"), ZoneOffset.UTC);

    private static final String VALID_JSON = """
            {
              "resumo": "Evita a divisão por zero na calculadora.",
              "pontos_positivos": ["Tratou o caso de erro"],
              "sugestoes": [
                {
                  "arquivo": "src/Calculadora.java",
                  "linha": 5,
                  "problema": "Mensagem sem acento",
                  "por_que_importa": "O usuário lê a mensagem",
                  "como_melhorar": "Escreva a mensagem com acentos"
                }
              ],
              "para_estudar": ["Tratamento de exceções"]
            }
            """;

    @TempDir
    Path tempDir;

    private Path historyDir;
    private ByteArrayOutputStream buffer;
    private PrintStream out;
    private RecordingWaitingIndicator waiting;

    @BeforeEach
    void setUp() {
        historyDir = tempDir.resolve("historico");
        buffer = new ByteArrayOutputStream();
        out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        waiting = new RecordingWaitingIndicator();
    }

    // ---------- caminho feliz ----------

    @Test
    @DisplayName("chama o LLM uma única vez")
    void callsLlmOnce() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        assertEquals(1, llm.callCount());
    }

    @Test
    @DisplayName("envia ao LLM as mensagens system e user montadas pelo PromptBuilder")
    void sendsPromptBuiltByPromptBuilder() {
        // Arrange
        String diff = fixture("java-simples.diff");
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);
        var expected = new PromptBuilder().build(MESSAGE, new DiffFilter().filter(diff));

        // Act
        service(commit(diff), llm).review();

        // Assert
        assertAll(
                () -> assertEquals(expected.system(), llm.lastSystemMessage()),
                () -> assertEquals(expected.user(), llm.lastUserMessage()));
    }

    @Test
    @DisplayName("a mensagem user enviada ao LLM contém o diff e a mensagem do commit")
    void userMessageContainsDiffAndCommitMessage() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        assertAll(
                () -> assertTrue(llm.lastUserMessage().contains(
                        "System.out.println(\"Nao da pra dividir por zero\");"),
                        llm.lastUserMessage()),
                () -> assertTrue(llm.lastUserMessage().contains(MESSAGE),
                        llm.lastUserMessage()));
    }

    @Test
    @DisplayName("imprime o feedback interpretado da resposta do LLM")
    void printsFeedback() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        String output = output();
        assertAll(
                () -> assertTrue(output.contains("Resumo"), output),
                () -> assertTrue(output.contains("Evita a divisão por zero na calculadora."),
                        output),
                () -> assertTrue(output.contains("Tratou o caso de erro"), output),
                () -> assertTrue(output.contains("Mensagem sem acento"), output));
    }

    @Test
    @DisplayName("salva o feedback no histórico em um arquivo .md e um .json")
    void savesMarkdownAndJsonToHistory() throws IOException {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        List<String> names = historyFileNames();
        assertAll(
                () -> assertEquals(2, names.size(), names.toString()),
                () -> assertTrue(names.stream().anyMatch(n -> n.endsWith(".md")),
                        names.toString()),
                () -> assertTrue(names.stream().anyMatch(n -> n.endsWith(".json")),
                        names.toString()));
    }

    @Test
    @DisplayName("informa onde o feedback foi salvo")
    void printsWhereFeedbackWasSaved() throws IOException {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        Path markdown = historyFiles().stream()
                .filter(p -> p.toString().endsWith(".md")).findFirst().orElseThrow();
        assertTrue(output().contains("Feedback salvo em " + markdown), output());
    }

    @Test
    @DisplayName("registra no JSON do histórico o modelo informado pelo cliente do LLM")
    void recordsModelInHistoryJson() throws IOException {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON).withModel("modelo/teste");

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        Path json = historyFiles().stream()
                .filter(p -> p.toString().endsWith(".json")).findFirst().orElseThrow();
        String model = JsonMapper.builder().build().readTree(Files.readString(json))
                .get("modelo").stringValue();
        assertEquals("modelo/teste", model);
    }

    @Test
    @DisplayName("o indicador de espera recebe a mensagem de espera da revisão")
    void waitingIndicatorReceivesWaitingMessage() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        assertEquals(List.of(ReviewService.WAITING_MESSAGE), waiting.messages);
    }

    @ParameterizedTest
    @ValueSource(strings = {"java-simples.diff", "primeiro-commit.diff", "renomeacao.diff",
            "codigo-e-lockfile.diff", "arquivo-em-target.diff", "caminho-com-espaco.diff",
            "arquivo-apagado.diff"})
    @DisplayName("revisa normalmente os diffs de exemplo que têm código")
    void reviewsFixturesWithCode(String fixtureName) {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture(fixtureName)), llm).review();

        // Assert
        assertAll(
                () -> assertEquals(1, llm.callCount()),
                () -> assertTrue(output().contains("Feedback salvo em"), output()));
    }

    // ---------- primeiro commit ----------

    @Test
    @DisplayName("no primeiro commit revisa normalmente e envia os arquivos novos ao LLM")
    void reviewsFirstCommit() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("primeiro-commit.diff")), llm).review();

        // Assert
        assertAll(
                () -> assertEquals(1, llm.callCount()),
                () -> assertTrue(llm.lastUserMessage().contains("+public class Calculadora {"),
                        llm.lastUserMessage()),
                () -> assertTrue(output().contains("Resumo"), output()));
    }

    // ---------- nada para revisar ----------

    @ParameterizedTest
    @ValueSource(strings = {"vazio.diff", "so-binarios.diff"})
    @DisplayName("diff vazio ou só com binários: avisa que não há nada para revisar")
    void warnsNothingToReview(String fixtureName) {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture(fixtureName)), llm).review();

        // Assert
        assertTrue(output().contains(ReviewService.NOTHING_TO_REVIEW), output());
    }

    @ParameterizedTest
    @ValueSource(strings = {"vazio.diff", "so-binarios.diff"})
    @DisplayName("diff vazio ou só com binários: não chama o LLM nem cria histórico")
    void nothingToReviewSkipsLlmAndHistory(String fixtureName) {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture(fixtureName)), llm).review();

        // Assert
        assertAll(
                () -> assertEquals(0, llm.callCount()),
                () -> assertTrue(waiting.messages.isEmpty()),
                () -> assertFalse(Files.exists(historyDir)));
    }

    // ---------- merge ----------

    @Test
    @DisplayName("commit de merge: avisa que não é revisado e não chama o LLM")
    void skipsMergeCommit() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);
        CommitInfo merge = new CommitInfo(HASH, "Merge branch 'feature'",
                fixture("java-simples.diff"), true);

        // Act
        service(merge, llm).review();

        // Assert
        assertAll(
                () -> assertTrue(output().contains(ReviewService.MERGE_SKIPPED), output()),
                () -> assertEquals(0, llm.callCount()),
                () -> assertFalse(Files.exists(historyDir)));
    }

    // ---------- diff reduzido ----------

    @Test
    @DisplayName("diff grande demais: avisa quais arquivos ficaram de fora")
    void warnsAboutOmittedFiles() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);
        String diff = fileDiff("A.java") + fileDiff("B.java") + fileDiff("C.java");
        int limit = fileDiff("A.java").length() + 10;

        // Act
        service(commit(diff), llm, new DiffFilter(limit)).review();

        // Assert
        String output = output();
        assertAll(
                () -> assertTrue(output.contains("2 arquivo(s) ficaram de fora: B.java, C.java"),
                        output),
                () -> assertTrue(output.contains("Commits menores"), output));
    }

    @Test
    @DisplayName("diff grande demais: ainda chama o LLM com a parte que coube")
    void reducedDiffStillCallsLlm() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);
        String diff = fileDiff("A.java") + fileDiff("B.java") + fileDiff("C.java");
        int limit = fileDiff("A.java").length() + 10;

        // Act
        service(commit(diff), llm, new DiffFilter(limit)).review();

        // Assert
        assertAll(
                () -> assertEquals(1, llm.callCount()),
                () -> assertTrue(llm.lastUserMessage().contains("a/A.java"),
                        llm.lastUserMessage()),
                () -> assertFalse(llm.lastUserMessage().contains("+linha de B.java"),
                        llm.lastUserMessage()));
    }

    @Test
    @DisplayName("arquivo único grande demais: avisa que foi revisado só em parte")
    void warnsAboutTruncatedFile() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);
        String diff = fileDiff("A.java");

        // Act
        service(commit(diff), llm, new DiffFilter(diff.length() - 20)).review();

        // Assert
        assertTrue(output().contains("um arquivo grande foi revisado só em parte"), output());
    }

    @Test
    @DisplayName("diff dentro do limite: não mostra aviso de commit grande")
    void noWarningWhenDiffFits() {
        // Arrange
        FakeLlmClient llm = FakeLlmClient.returning(VALID_JSON);

        // Act
        service(commit(fixture("java-simples.diff")), llm).review();

        // Assert
        assertFalse(output().contains("este commit é grande"), output());
    }

    // ---------- falhas do LLM ----------

    static Stream<Named<LlmException>> llmFailures() {
        return Stream.of(
                Named.of("sem chave", new MissingApiKeyException("sem chave da API")),
                Named.of("timeout", new LlmTimeoutException("demorou demais")),
                Named.of("erro HTTP", new LlmHttpException(503, "serviço fora do ar")));
    }

    @ParameterizedTest
    @MethodSource("llmFailures")
    @DisplayName("falha do LLM é propagada como exceção, sem ser engolida")
    void propagatesLlmFailure(LlmException failure) {
        // Arrange
        ReviewService service = service(commit(fixture("java-simples.diff")),
                FakeLlmClient.throwing(failure));

        // Act
        LlmException thrown = assertThrows(LlmException.class, service::review);

        // Assert
        assertSame(failure, thrown);
    }

    @ParameterizedTest
    @MethodSource("llmFailures")
    @DisplayName("falha do LLM: não imprime feedback nem cria histórico")
    void llmFailureDoesNotPrintOrSave(LlmException failure) {
        // Arrange
        ReviewService service = service(commit(fixture("java-simples.diff")),
                FakeLlmClient.throwing(failure));

        // Act
        assertThrows(LlmException.class, service::review);

        // Assert
        assertAll(
                () -> assertFalse(output().contains("Resumo"), output()),
                () -> assertFalse(output().contains("Feedback salvo em"), output()),
                () -> assertFalse(Files.exists(historyDir)));
    }

    // ---------- JSON inválido ----------

    @ParameterizedTest
    @ValueSource(strings = {"isto não é JSON", "{\"resumo\": ", "", "[]"})
    @DisplayName("JSON inválido do LLM: propaga FeedbackParseException")
    void propagatesParseExceptionOnInvalidJson(String response) {
        // Arrange
        ReviewService service = service(commit(fixture("java-simples.diff")),
                FakeLlmClient.returning(response));

        // Act
        FeedbackParseException thrown = assertThrows(FeedbackParseException.class,
                service::review);

        // Assert
        assertNotNull(thrown.getMessage());
    }

    @Test
    @DisplayName("JSON inválido do LLM: não imprime feedback nem cria histórico")
    void invalidJsonDoesNotPrintOrSave() {
        // Arrange
        ReviewService service = service(commit(fixture("java-simples.diff")),
                FakeLlmClient.returning("isto não é JSON"));

        // Act
        assertThrows(FeedbackParseException.class, service::review);

        // Assert
        assertAll(
                () -> assertFalse(output().contains("Resumo"), output()),
                () -> assertFalse(Files.exists(historyDir)));
    }

    // ---------- falha no histórico ----------

    @Test
    @DisplayName("falha ao salvar o histórico não lança exceção")
    void historyFailureDoesNotThrow() throws IOException {
        // Arrange
        Files.writeString(historyDir, "não sou uma pasta");
        ReviewService service = service(commit(fixture("java-simples.diff")),
                FakeLlmClient.returning(VALID_JSON));

        // Act / Assert
        assertDoesNotThrow(service::review);
    }

    @Test
    @DisplayName("falha ao salvar o histórico: o feedback é exibido e aparece um aviso")
    void historyFailurePrintsFeedbackAndWarning() throws IOException {
        // Arrange
        Files.writeString(historyDir, "não sou uma pasta");
        ReviewService service = service(commit(fixture("java-simples.diff")),
                FakeLlmClient.returning(VALID_JSON));

        // Act
        service.review();

        // Assert
        String output = output();
        assertAll(
                () -> assertTrue(output.contains("Evita a divisão por zero na calculadora."),
                        output),
                () -> assertTrue(output.contains("Athena Revisor: Não foi possível salvar o "
                        + "feedback em " + historyDir), output),
                () -> assertFalse(output.contains("Feedback salvo em"), output));
    }

    // ---------- helpers ----------

    private ReviewService service(CommitInfo commit, FakeLlmClient llm) {
        return service(commit, llm, new DiffFilter());
    }

    private ReviewService service(CommitInfo commit, FakeLlmClient llm, DiffFilter filter) {
        CommitSource source = () -> commit;
        return new ReviewService(source, filter, new PromptBuilder(), llm,
                new FeedbackParser(), new FeedbackPrinter(out, false),
                new FeedbackHistory(historyDir, FIXED_CLOCK), waiting, out);
    }

    private static CommitInfo commit(String diff) {
        return new CommitInfo(HASH, MESSAGE, diff, false);
    }

    private String output() {
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private List<Path> historyFiles() throws IOException {
        try (Stream<Path> files = Files.list(historyDir)) {
            return files.toList();
        }
    }

    private List<String> historyFileNames() throws IOException {
        return historyFiles().stream().map(p -> p.getFileName().toString()).toList();
    }

    /** Diff de um arquivo novo com algumas linhas, para testar o limite de tamanho. */
    private static String fileDiff(String path) {
        StringBuilder diff = new StringBuilder()
                .append("diff --git a/").append(path).append(" b/").append(path).append("\n")
                .append("new file mode 100644\n")
                .append("--- /dev/null\n")
                .append("+++ b/").append(path).append("\n")
                .append("@@ -0,0 +1,5 @@\n");
        for (int i = 1; i <= 5; i++) {
            diff.append("+linha de ").append(path).append(" número ").append(i).append("\n");
        }
        return diff.toString();
    }

    private static String fixture(String name) {
        try (InputStream in = ReviewServiceTest.class.getResourceAsStream("/fixtures/" + name)) {
            assertNotNull(in, "fixture não encontrada: " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Indicador de espera que só executa a tarefa e anota as mensagens recebidas. */
    private static final class RecordingWaitingIndicator implements WaitingIndicator {

        final List<String> messages = new ArrayList<>();

        @Override
        public <T> T during(String message, Supplier<T> task) {
            messages.add(message);
            return task.get();
        }
    }
}
