package br.com.athena.revisor;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import br.com.athena.revisor.llm.OpenRouterConfig;

/**
 * Testes do ponto de entrada. Nenhum teste chega à rede: o modo {@code review} só é
 * exercitado em situações que falham antes da chamada ao LLM (fora de um repositório, ou
 * sem a chave da API no mapa de ambiente passado ao {@code Main}).
 */
class MainTest {

    private static final List<String> ENV_POINTING_TO_A_REPO = List.of(
            "GIT_DIR", "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_OBJECT_DIRECTORY",
            "GIT_ALTERNATE_OBJECT_DIRECTORIES", "GIT_COMMON_DIR");

    /** Ambiente sem {@code OPENROUTER_API_KEY}, independente do ambiente real. */
    private static final Map<String, String> ENV_WITHOUT_KEY = Map.of("NO_COLOR", "1");

    private static final String REVIEW_FAILED = "não conseguiu revisar";

    @TempDir
    Path tempDir;

    // ---------- argumentos ----------

    @Test
    @DisplayName("sem argumentos exibe a mensagem de uso")
    void printsUsageWhenNoArguments() {
        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY);

        // Assert
        assertEquals(Main.USAGE, result.output());
    }

    @Test
    @DisplayName("sem argumentos retorna código 0")
    void returnsZeroWhenNoArguments() {
        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY);

        // Assert
        assertEquals(0, result.exitCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {"install", "review"})
    @DisplayName("a mensagem de uso lista os comandos disponíveis")
    void usageListsCommand(String command) {
        // Act / Assert
        assertTrue(Main.USAGE.contains(command), Main.USAGE);
    }

    @Test
    @DisplayName("comando desconhecido mostra o comando recebido e a mensagem de uso")
    void unknownCommandPrintsMessageAndUsage() {
        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY, "voar");

        // Assert
        assertEquals("Comando desconhecido: voar" + System.lineSeparator() + Main.USAGE,
                result.output());
    }

    @Test
    @DisplayName("comando desconhecido retorna código 1")
    void unknownCommandReturnsOne() {
        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY, "voar");

        // Assert
        assertEquals(1, result.exitCode());
    }

    @Test
    @DisplayName("install avisa que ainda não está disponível e retorna código 1")
    void installIsNotAvailableYet() {
        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY, "install");

        // Assert
        assertAll(
                () -> assertTrue(result.output().contains("ainda não está disponível"),
                        result.output()),
                () -> assertEquals(1, result.exitCode()));
    }

    // ---------- review fora de um repositório ----------

    @Test
    @DisplayName("review fora de um repositório git mostra um aviso curto")
    void reviewOutsideRepositoryWarns() {
        // Arrange
        assumeNotInsideRepository(tempDir);

        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY, "review");

        // Assert
        assertAll(
                () -> assertTrue(result.output().contains(REVIEW_FAILED), result.output()),
                () -> assertTrue(result.output().contains("não é um repositório git"),
                        result.output()),
                () -> assertTrue(result.output().contains("registrado normalmente"),
                        result.output()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", Main.TERMINAL_OPTION})
    @DisplayName("review fora de um repositório git retorna código 0 (não quebra o commit)")
    void reviewOutsideRepositoryReturnsZero(String option) {
        // Arrange
        assumeNotInsideRepository(tempDir);
        String[] args = option.isEmpty() ? new String[] {"review"}
                : new String[] {"review", option};

        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY, args);

        // Assert
        assertEquals(0, result.exitCode());
    }

    @Test
    @DisplayName("review fora de um repositório não mostra stack trace")
    void reviewOutsideRepositoryHasNoStackTrace() {
        // Arrange
        assumeNotInsideRepository(tempDir);

        // Act
        Result result = run(tempDir, ENV_WITHOUT_KEY, "review");

        // Assert
        assertAll(
                () -> assertFalse(result.output().contains("Exception"), result.output()),
                () -> assertFalse(result.output().contains("\tat "), result.output()));
    }

    // ---------- review sem chave da API ----------

    @Test
    @DisplayName("review sem a chave da API mostra um aviso citando OPENROUTER_API_KEY")
    void reviewWithoutApiKeyWarns() throws IOException {
        // Arrange
        Path repo = createRepoWithCommit();

        // Act
        Result result = run(repo, ENV_WITHOUT_KEY, "review");

        // Assert
        assertAll(
                () -> assertTrue(result.output().contains(REVIEW_FAILED), result.output()),
                () -> assertTrue(result.output().contains(OpenRouterConfig.API_KEY_VARIABLE),
                        result.output()));
    }

    @Test
    @DisplayName("review sem a chave da API retorna código 0")
    void reviewWithoutApiKeyReturnsZero() throws IOException {
        // Arrange
        Path repo = createRepoWithCommit();

        // Act
        Result result = run(repo, ENV_WITHOUT_KEY, "review");

        // Assert
        assertEquals(0, result.exitCode());
    }

    @Test
    @DisplayName("review sem a chave da API para antes de chamar o LLM e de salvar histórico")
    void reviewWithoutApiKeyNeverReachesLlm() throws IOException {
        // Arrange
        Path repo = createRepoWithCommit();

        // Act
        Result result = assertTimeoutPreemptively(Duration.ofSeconds(20),
                () -> run(repo, ENV_WITHOUT_KEY, "review"));

        // Assert
        assertAll(
                () -> assertFalse(result.output().contains("está analisando"), result.output()),
                () -> assertFalse(result.output().contains("Feedback salvo em"),
                        result.output()),
                () -> assertFalse(Files.exists(repo.resolve(Main.HISTORY_DIRECTORY))));
    }

    @Test
    @DisplayName("review com a chave em branco é tratada como chave ausente")
    void reviewWithBlankApiKeyWarns() throws IOException {
        // Arrange
        Path repo = createRepoWithCommit();
        Map<String, String> env = Map.of(OpenRouterConfig.API_KEY_VARIABLE, "   ");

        // Act
        Result result = run(repo, env, "review");

        // Assert
        assertAll(
                () -> assertTrue(result.output().contains(OpenRouterConfig.API_KEY_VARIABLE),
                        result.output()),
                () -> assertEquals(0, result.exitCode()));
    }

    // ---------- review nunca lança exceção ----------

    @Test
    @DisplayName("review não lança exceção nem quando a pasta de trabalho não existe")
    void reviewNeverThrows() {
        // Arrange
        Path missing = tempDir.resolve("nao-existe");

        // Act
        Result result = assertDoesNotThrow(() -> run(missing, ENV_WITHOUT_KEY, "review"));

        // Assert
        assertAll(
                () -> assertEquals(0, result.exitCode()),
                () -> assertTrue(result.output().contains(REVIEW_FAILED), result.output()));
    }

    // ---------- helpers ----------

    private static Result run(Path workingDirectory, Map<String, String> env, String... args) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);

        int exitCode = Main.run(args, out, env, workingDirectory);

        return new Result(exitCode, buffer.toString(StandardCharsets.UTF_8));
    }

    private record Result(int exitCode, String output) {
    }

    private static void assumeNotInsideRepository(Path dir) {
        Assumptions.assumeFalse(runGit(dir, List.of("rev-parse", "--is-inside-work-tree"))
                .exitCode() == 0, "a pasta temporária está dentro de outro repositório git");
    }

    private Path createRepoWithCommit() throws IOException {
        Path repo = Files.createDirectories(tempDir.resolve("repo"));
        git(repo, "init", "-q", "-b", "main");
        Files.writeString(repo.resolve("Ola.java"), "class Ola {}\n");
        git(repo, "add", "Ola.java");
        git(repo, "commit", "-q", "-m", "Add Ola class");
        return repo;
    }

    private static String git(Path dir, String... args) {
        GitRun run = runGit(dir, List.of(args));
        if (run.exitCode() != 0) {
            throw new IllegalStateException("git " + String.join(" ", args)
                    + " falhou: " + run.output());
        }
        return run.output();
    }

    /** Executa git isolado da configuração do usuário e de variáveis de um hook em andamento. */
    private static GitRun runGit(Path dir, List<String> args) {
        List<String> command = new ArrayList<>(List.of("git",
                "-c", "user.name=Teste",
                "-c", "user.email=teste@example.com",
                "-c", "commit.gpgsign=false",
                "-c", "core.hooksPath=/dev/null",
                "-c", "init.defaultBranch=main"));
        command.addAll(args);
        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(dir.toFile())
                .redirectErrorStream(true);
        Map<String, String> env = builder.environment();
        ENV_POINTING_TO_A_REPO.forEach(env::remove);
        env.put("GIT_CONFIG_GLOBAL", "/dev/null");
        env.put("GIT_CONFIG_NOSYSTEM", "1");
        env.put("GIT_EDITOR", "true");
        try {
            Process process = builder.start();
            String output = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IllegalStateException("git demorou demais: " + args);
            }
            return new GitRun(process.exitValue(), output);
        } catch (IOException e) {
            throw new IllegalStateException("não foi possível executar o git", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private record GitRun(int exitCode, String output) {
    }
}
