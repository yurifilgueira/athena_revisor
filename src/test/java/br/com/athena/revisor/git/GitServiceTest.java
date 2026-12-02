package br.com.athena.revisor.git;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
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

/**
 * Testes com repositórios git reais e temporários (sem rede). Os comandos de preparação
 * neutralizam a configuração global do usuário (identidade, assinatura, hooks).
 */
class GitServiceTest {

    private static final List<String> ENV_POINTING_TO_A_REPO = List.of(
            "GIT_DIR", "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_OBJECT_DIRECTORY",
            "GIT_ALTERNATE_OBJECT_DIRECTORIES");

    @TempDir
    Path repo;

    // ---------- commit normal ----------

    @Test
    @DisplayName("retorna o hash completo do HEAD")
    void returnsHeadHash() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        String expectedHash = git("rev-parse", "HEAD").strip();

        // Act
        CommitInfo info = new GitService(repo).readHeadCommit();

        // Assert
        assertEquals(expectedHash, info.hash());
    }

    @Test
    @DisplayName("retorna a mensagem do commit")
    void returnsCommitMessage() throws IOException {
        // Arrange
        createRepoWithTwoCommits();

        // Act
        CommitInfo info = new GitService(repo).readHeadCommit();

        // Assert
        assertEquals("Change second file", info.message());
    }

    @Test
    @DisplayName("o diff contém só o arquivo alterado, com os prefixos a/ e b/")
    void diffContainsOnlyChangedFileWithPrefixes() throws IOException {
        // Arrange
        createRepoWithTwoCommits();

        // Act
        String diff = new GitService(repo).readHeadCommit().diff();

        // Assert
        assertAll(
                () -> assertTrue(diff.contains("diff --git a/segundo.txt b/segundo.txt"), diff),
                () -> assertTrue(diff.contains("+linha nova"), diff),
                () -> assertFalse(diff.contains("primeiro.txt"), diff));
    }

    @Test
    @DisplayName("commit com um único pai não é marcado como merge")
    void regularCommitIsNotMerge() throws IOException {
        // Arrange
        createRepoWithTwoCommits();

        // Act
        CommitInfo info = new GitService(repo).readHeadCommit();

        // Assert
        assertFalse(info.mergeCommit());
    }

    // ---------- primeiro commit ----------

    @Test
    @DisplayName("no primeiro commit do repositório mostra os arquivos como novos, sem erro")
    void firstCommitShowsFilesAsNew() throws IOException {
        // Arrange
        initRepo();
        commitFile("primeiro.txt", "olá\n", "Initial commit");

        // Act
        CommitInfo info = assertDoesNotThrow(() -> new GitService(repo).readHeadCommit());

        // Assert
        assertAll(
                () -> assertTrue(info.diff().contains("diff --git a/primeiro.txt b/primeiro.txt"),
                        info.diff()),
                () -> assertTrue(info.diff().contains("new file mode"), info.diff()),
                () -> assertTrue(info.diff().contains("+olá"), info.diff()),
                () -> assertFalse(info.mergeCommit()));
    }

    // ---------- erros de repositório ----------

    @Test
    @DisplayName("lança GitException clara quando o repositório não tem commits")
    void throwsWhenRepositoryHasNoCommits() {
        // Arrange
        initRepo();
        GitService service = new GitService(repo);

        // Act
        GitException exception = assertThrows(GitException.class, service::readHeadCommit);

        // Assert
        assertEquals("O repositório ainda não tem nenhum commit.", exception.getMessage());
    }

    @Test
    @DisplayName("lança GitException quando a pasta não está dentro de um repositório git")
    void throwsWhenOutsideRepository() {
        // Arrange
        Assumptions.assumeFalse(isInsideSomeRepository(repo),
                "a pasta temporária está dentro de outro repositório git");
        GitService service = new GitService(repo);

        // Act
        GitException exception = assertThrows(GitException.class, service::readHeadCommit);

        // Assert
        assertTrue(exception.getMessage().contains("não é um repositório git"),
                exception.getMessage());
    }

    @Test
    @DisplayName("lança GitException quando executado de dentro da pasta .git")
    void throwsWhenRunFromInsideGitDirectory() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        GitService service = new GitService(repo.resolve(".git"));

        // Act
        GitException exception = assertThrows(GitException.class, service::readHeadCommit);

        // Assert
        assertTrue(exception.getMessage().contains("não é um repositório git"),
                exception.getMessage());
    }

    @Test
    @DisplayName("lança GitException quando o repositório é bare (sem pasta de trabalho)")
    void throwsWhenRepositoryIsBare() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        Path bare = repo.resolve("copia.git");
        git("clone", "-q", "--bare", repo.toString(), bare.toString());
        GitService service = new GitService(bare);

        // Act
        GitException exception = assertThrows(GitException.class, service::readHeadCommit);

        // Assert
        assertTrue(exception.getMessage().contains("não é um repositório git"),
                exception.getMessage());
    }

    @Test
    @DisplayName("lança GitException com 'falhou' quando um comando do git falha (objeto corrompido)")
    void throwsWhenGitCommandFails() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        git("config", "gc.auto", "0");
        String blob = git("rev-parse", "HEAD:segundo.txt").strip();
        Path looseObject = repo.resolve(".git/objects")
                .resolve(blob.substring(0, 2)).resolve(blob.substring(2));
        Assumptions.assumeTrue(Files.exists(looseObject),
                "o blob não está como objeto solto (foi compactado)");
        Files.delete(looseObject);
        GitService service = new GitService(repo);

        // Act
        GitException exception = assertThrows(GitException.class, service::readHeadCommit);

        // Assert
        assertTrue(exception.getMessage().contains("falhou"), exception.getMessage());
    }

    // ---------- mensagem e caminhos com acento ----------

    @Test
    @DisplayName("no primeiro commit (sem pais) lê o hash e a mensagem corretamente")
    void firstCommitHasCorrectHashAndMessage() throws IOException {
        // Arrange
        initRepo();
        String message = "Primeiro commit\n\nCorpo com acentuação.";
        commitFile("primeiro.txt", "olá\n", message);
        String expectedHash = git("rev-parse", "HEAD").strip();

        // Act
        CommitInfo info = new GitService(repo).readHeadCommit();

        // Assert
        assertAll(
                () -> assertEquals(expectedHash, info.hash()),
                () -> assertEquals(message, info.message()));
    }

    @Test
    @DisplayName("preserva mensagem com várias linhas e acentos, sem espaços nas pontas")
    void preservesMultilineAccentedMessage() throws IOException {
        // Arrange
        initRepo();
        String message = "Adiciona função de validação\n\nCorrige a exibição de "
                + "caracteres como ç, ã e é.\nSegunda linha do corpo.";
        commitFile("arquivo.txt", "x\n", "\n  " + message + "  \n\n");

        // Act
        CommitInfo info = new GitService(repo).readHeadCommit();

        // Assert
        assertEquals(message, info.message());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ação.txt", "configuração/índice.md", "você é ótimo.txt"})
    @DisplayName("caminho com acento aparece sem escape no diff")
    void accentedPathIsNotEscaped(String path) throws IOException {
        // Arrange
        initRepo();
        commitFile(path, "conteúdo\n", "Add accented file");

        // Act
        String diff = new GitService(repo).readHeadCommit().diff();

        // Assert
        assertAll(
                () -> assertTrue(diff.contains("b/" + path), diff),
                () -> assertFalse(diff.contains("\\303"), diff));
    }

    // ---------- binários e diff vazio ----------

    @Test
    @DisplayName("commit só com arquivo binário gera diff com o marcador 'Binary files'")
    void binaryOnlyCommitHasBinaryMarker() throws IOException {
        // Arrange
        initRepo();
        Files.write(repo.resolve("imagem.png"),
                new byte[] {(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 13, 0, 1, 2, 3, (byte) 0xFF});
        git("add", "imagem.png");
        git("commit", "-q", "-m", "Add image");

        // Act
        String diff = new GitService(repo).readHeadCommit().diff();

        // Assert
        assertTrue(diff.contains("Binary files /dev/null and b/imagem.png differ"), diff);
    }

    @Test
    @DisplayName("commit sem alterações de arquivos (--allow-empty) gera diff vazio")
    void emptyCommitHasEmptyDiff() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        git("commit", "-q", "--allow-empty", "-m", "Empty commit");

        // Act
        CommitInfo info = new GitService(repo).readHeadCommit();

        // Assert
        assertAll(
                () -> assertTrue(info.diff().isBlank(), info.diff()),
                () -> assertEquals("Empty commit", info.message()));
    }

    // ---------- merge ----------

    @Test
    @DisplayName("commit de merge é marcado como merge")
    void mergeCommitIsMarkedAsMerge() throws IOException {
        // Arrange
        createMergeCommit();

        // Act
        CommitInfo info = new GitService(repo).readHeadCommit();

        // Assert
        assertTrue(info.mergeCommit());
    }

    @Test
    @DisplayName("diff do merge mostra as mudanças trazidas pela branch (contra o primeiro pai)")
    void mergeDiffShowsMergedBranchChanges() throws IOException {
        // Arrange
        createMergeCommit();

        // Act
        String diff = new GitService(repo).readHeadCommit().diff();

        // Assert
        assertAll(
                () -> assertTrue(diff.contains("diff --git a/feature.txt b/feature.txt"), diff),
                () -> assertTrue(diff.contains("+da feature"), diff),
                () -> assertFalse(diff.contains("main.txt"), diff));
    }

    // ---------- timeout ----------

    @Test
    @DisplayName("lança GitException mencionando o tempo limite quando o git demora demais")
    void throwsWhenGitExceedsTimeout() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        GitService service = new GitService(repo, Duration.ofNanos(1));

        // Act
        GitException exception = assertThrows(GitException.class, service::readHeadCommit);

        // Assert
        assertTrue(exception.getMessage().contains("demorou mais de"), exception.getMessage());
    }

    // ---------- configuração do usuário ----------

    @Test
    @DisplayName("color.ui=always e diff.noprefix=true no repositório não mudam o formato do diff")
    void userConfigDoesNotChangeDiffFormat() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        git("config", "color.ui", "always");
        git("config", "color.diff", "always");
        git("config", "diff.noprefix", "true");

        // Act
        String diff = new GitService(repo).readHeadCommit().diff();

        // Assert
        assertAll(
                () -> assertFalse(diff.contains("\u001B["), "diff com códigos ANSI: " + diff),
                () -> assertTrue(diff.contains("diff --git a/segundo.txt b/segundo.txt"), diff),
                () -> assertTrue(diff.contains("--- a/segundo.txt"), diff),
                () -> assertTrue(diff.contains("+++ b/segundo.txt"), diff));
    }

    @Test
    @DisplayName("textconv configurado via .gitattributes não é aplicado ao diff")
    void textconvIsNotApplied() throws IOException {
        // Arrange
        initRepo();
        Files.writeString(repo.resolve(".gitattributes"), "*.txt diff=maiusculas\n");
        git("config", "diff.maiusculas.textconv", "tr a-z A-Z <");
        commitFile("texto.txt", "conteudo original\n", "Add text file");
        assertTrue(git("show", "--format=", "HEAD").contains("+CONTEUDO ORIGINAL"),
                "pré-condição: o textconv de teste deveria valer para o git show comum");

        // Act
        String diff = new GitService(repo).readHeadCommit().diff();

        // Assert
        assertAll(
                () -> assertTrue(diff.contains("+conteudo original"), diff),
                () -> assertFalse(diff.contains("CONTEUDO ORIGINAL"), diff));
    }

    // ---------- raiz do repositório ----------

    @Test
    @DisplayName("repositoryRoot devolve a raiz quando executado na raiz do repositório")
    void repositoryRootFromRoot() throws IOException {
        // Arrange
        createRepoWithTwoCommits();

        // Act
        Path root = new GitService(repo).repositoryRoot();

        // Assert
        assertEquals(repo.toRealPath(), root.toRealPath());
    }

    @Test
    @DisplayName("repositoryRoot devolve a raiz quando executado de uma subpasta")
    void repositoryRootFromSubdirectory() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        Path subdirectory = Files.createDirectories(repo.resolve("src/main/java"));

        // Act
        Path root = new GitService(subdirectory).repositoryRoot();

        // Assert
        assertEquals(repo.toRealPath(), root.toRealPath());
    }

    @Test
    @DisplayName("repositoryRoot funciona em repositório ainda sem commits")
    void repositoryRootWithoutCommits() throws IOException {
        // Arrange
        initRepo();

        // Act
        Path root = new GitService(repo).repositoryRoot();

        // Assert
        assertEquals(repo.toRealPath(), root.toRealPath());
    }

    @Test
    @DisplayName("repositoryRoot lança GitException fora de um repositório git")
    void repositoryRootThrowsOutsideRepository() {
        // Arrange
        Assumptions.assumeFalse(isInsideSomeRepository(repo),
                "a pasta temporária está dentro de outro repositório git");
        GitService service = new GitService(repo);

        // Act
        GitException exception = assertThrows(GitException.class, service::repositoryRoot);

        // Assert
        assertTrue(exception.getMessage().contains("não é um repositório git"),
                exception.getMessage());
    }

    @Test
    @DisplayName("GitService pode ser usado como CommitSource")
    void gitServiceIsCommitSource() throws IOException {
        // Arrange
        createRepoWithTwoCommits();
        CommitSource source = new GitService(repo);

        // Act
        CommitInfo info = source.readHeadCommit();

        // Assert
        assertEquals("Change second file", info.message());
    }

    // ---------- helpers ----------

    private void initRepo() {
        git("init", "-q", "-b", "main");
    }

    private void createRepoWithTwoCommits() throws IOException {
        initRepo();
        Files.writeString(repo.resolve("primeiro.txt"), "um\n");
        Files.writeString(repo.resolve("segundo.txt"), "dois\n");
        git("add", ".");
        git("commit", "-q", "-m", "Initial commit");
        Files.writeString(repo.resolve("segundo.txt"), "dois\nlinha nova\n");
        git("add", "segundo.txt");
        git("commit", "-q", "-m", "Change second file");
    }

    private void createMergeCommit() throws IOException {
        initRepo();
        commitFile("main.txt", "base\n", "Initial commit");
        git("checkout", "-q", "-b", "feature");
        commitFile("feature.txt", "da feature\n", "Add feature file");
        git("checkout", "-q", "main");
        commitFile("main.txt", "base\nmudança na main\n", "Change main file");
        git("merge", "-q", "--no-ff", "--no-edit", "feature");
    }

    private void commitFile(String path, String content, String message) throws IOException {
        Path file = repo.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        git("add", "--", path);
        git("commit", "-q", "--cleanup=verbatim", "-m", message);
    }

    private boolean isInsideSomeRepository(Path dir) {
        return runGit(dir, List.of("rev-parse", "--is-inside-work-tree")).exitCode() == 0;
    }

    /** Executa git no repositório temporário e falha o teste se o comando não der certo. */
    private String git(String... args) {
        GitRun run = runGit(repo, List.of(args));
        if (run.exitCode() != 0) {
            throw new IllegalStateException("git " + String.join(" ", args)
                    + " falhou: " + run.output());
        }
        return run.output();
    }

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
        // Dentro de um git hook essas variáveis apontam para o repositório real.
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
