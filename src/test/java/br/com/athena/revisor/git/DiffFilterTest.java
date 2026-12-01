package br.com.athena.revisor.git;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DiffFilterTest {

    private static final String MARKER = DiffFilter.TRUNCATION_MARKER;

    // ---------------------------------------------------------------- construtor

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    @DisplayName("rejeita limite de tamanho zero ou negativo")
    void rejectsNonPositiveLimit(int limit) {
        // Arrange / Act / Assert
        assertThrows(IllegalArgumentException.class, () -> new DiffFilter(limit));
    }

    @Test
    @DisplayName("rejeita limite menor que o necessário para caber o marcador de corte")
    void rejectsLimitSmallerThanMarker() {
        // Arrange
        int limit = DiffFilter.MIN_MAX_CHARS - 1;

        // Act / Assert
        assertThrows(IllegalArgumentException.class, () -> new DiffFilter(limit));
    }

    @Test
    @DisplayName("aceita o menor limite possível e ainda respeita esse limite ao cortar")
    void acceptsMinimumLimit() {
        // Arrange
        DiffFilter filter = new DiffFilter(DiffFilter.MIN_MAX_CHARS);
        String diff = "diff --git a/A.java b/A.java\n--- a/A.java\n+++ b/A.java\n"
                + "@@ -1 +1 @@\n" + "+linha longa\n".repeat(50);

        // Act
        FilteredDiff result = filter.filter(diff);

        // Assert
        assertTrue(result.content().length() <= DiffFilter.MIN_MAX_CHARS);
    }

    // ---------------------------------------------------------------- diff vazio

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\n\n"})
    @DisplayName("diff nulo, vazio ou em branco gera resultado vazio, sem arquivos listados")
    void emptyOrNullDiffGivesEmptyResult(String diff) {
        // Arrange
        DiffFilter filter = new DiffFilter();

        // Act
        FilteredDiff result = filter.filter(diff);

        // Assert
        assertTrue(result.isEmpty());
        assertTrue(result.ignoredFiles().isEmpty());
        assertTrue(result.omittedFiles().isEmpty());
        assertFalse(result.truncated());
    }

    @Test
    @DisplayName("a fixture de commit vazio gera resultado vazio")
    void emptyFixtureGivesEmptyResult() {
        // Arrange
        String diff = fixture("vazio.diff");

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertTrue(result.isEmpty());
    }

    @Test
    @DisplayName("texto antes do primeiro cabeçalho \"diff --git\" é descartado")
    void discardsTextBeforeFirstFileHeader() {
        // Arrange
        String file = newFileDiff("src/A.java", 3);
        String diff = "lixo que não é diff\n" + file;

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertEquals(file, result.content());
    }

    // ---------------------------------------------------------------- binários

    @Test
    @DisplayName("diff só com binários fica vazio e lista o binário como ignorado")
    void onlyBinariesGivesEmptyResultWithIgnoredList() {
        // Arrange
        String diff = fixture("so-binarios.diff");

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertTrue(result.isEmpty());
        assertEquals(List.of("img/logo.png"), result.ignoredFiles());
        assertFalse(result.isReduced());
    }

    @Test
    @DisplayName("remove o binário e mantém o código quando os dois estão no mesmo commit")
    void removesBinaryAndKeepsCode() {
        // Arrange
        String code = fixture("java-simples.diff");
        String diff = code + fixture("so-binarios.diff");

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertEquals(code, result.content());
        assertEquals(List.of("img/logo.png"), result.ignoredFiles());
    }

    @Test
    @DisplayName("reconhece binário no formato \"GIT binary patch\" (git show --binary)")
    void detectsGitBinaryPatch() {
        // Arrange
        String diff = """
                diff --git a/img/foto.jpg b/img/foto.jpg
                new file mode 100644
                index 0000000..cb7a6be
                GIT binary patch
                literal 4
                LcmZ?wbhEOd

                literal 0
                HcmV?d00001

                """;

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertTrue(result.isEmpty());
        assertEquals(List.of("img/foto.jpg"), result.ignoredFiles());
    }

    // ---------------------------------------------------------------- arquivos gerados

    @ParameterizedTest
    @ValueSource(strings = {
            "package-lock.json", "frontend/package-lock.json", "yarn.lock", "pnpm-lock.yaml",
            "Cargo.lock", "CARGO.LOCK", "Gemfile.lock", "Pipfile.lock", "poetry.lock",
            "composer.lock", "go.sum", "api/deps/packages.lock.json"})
    @DisplayName("remove lockfiles em qualquer pasta, sem diferenciar maiúsculas")
    void removesLockfiles(String path) {
        assertIgnoredAsGenerated(path);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "target/classes/app.properties", "build/relatorio.txt", "dist/app.js",
            "node_modules/lodash/index.js", "modulo/target/gerado.txt",
            "web/app/node_modules/x/index.js", "a/b/build/saida.txt", "Target/x.txt",
            "out/production/Main.txt", "coverage/lcov.info"})
    @DisplayName("remove arquivos dentro de pastas geradas, em qualquer profundidade")
    void removesFilesInsideGeneratedDirectories(String path) {
        assertIgnoredAsGenerated(path);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "web/app.min.js", "web/estilo.min.css", "web/app.js.map", "src/Main.class",
            "scripts/util.pyc"})
    @DisplayName("remove arquivos minificados ou derivados pelo sufixo")
    void removesGeneratedSuffixes(String path) {
        assertIgnoredAsGenerated(path);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "build.gradle", "src/build.gradle", "docs/targets.md", "src/distance/Calc.java",
            "src/Target.java", "src/target", "src/builder/Builder.java", "web/app.js",
            "src/Mapa.java", "sitemap.xml", "lock.json"})
    @DisplayName("mantém arquivos com nome parecido com os gerados, mas que não são")
    void keepsLookAlikes(String path) {
        // Arrange
        String diff = newFileDiff(path, 2);

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertEquals(diff, result.content());
        assertTrue(result.ignoredFiles().isEmpty());
    }

    @Test
    @DisplayName("remove o lockfile da fixture real e mantém só o código Java")
    void removesLockfileFromRealFixture() {
        // Arrange
        String diff = fixture("codigo-e-lockfile.diff");
        String javaPart = diff.substring(diff.indexOf("diff --git a/src/"));

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertEquals(javaPart, result.content());
        assertEquals(List.of("package-lock.json"), result.ignoredFiles());
    }

    @Test
    @DisplayName("remove o arquivo em target/ da fixture real e mantém o código Java")
    void removesTargetFileFromRealFixture() {
        // Arrange
        String diff = fixture("arquivo-em-target.diff");
        String javaPart = diff.substring(0, diff.indexOf("diff --git a/target/"));

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertEquals(javaPart, result.content());
        assertEquals(List.of("target/classes/app.properties"), result.ignoredFiles());
    }

    // ---------------------------------------------------------------- caminhos

    @Test
    @DisplayName("no primeiro commit (todos os arquivos novos) mantém o diff inteiro")
    void keepsWholeFirstCommit() {
        // Arrange
        String diff = fixture("primeiro-commit.diff");

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertEquals(diff, result.content());
        assertFalse(result.isReduced());
    }

    @Test
    @DisplayName("detecta o caminho de arquivo apagado (+++ /dev/null) pela linha \"--- a/\"")
    void detectsPathOfDeletedFile() {
        // Act
        List<String> omitted = omittedPathsOf(fixture("arquivo-apagado.diff"));

        // Assert
        assertEquals(List.of("README.md"), omitted);
    }

    @Test
    @DisplayName("detecta o caminho novo de uma renomeação pura (sem linhas ---/+++)")
    void detectsPathOfPureRename() {
        // Act
        List<String> omitted = omittedPathsOf(fixture("renomeacao.diff"));

        // Assert
        assertEquals(List.of("src/Aluno.java"), omitted);
    }

    @Test
    @DisplayName("detecta o caminho de arquivo novo pela linha \"+++ b/\"")
    void detectsPathOfNewFile() {
        // Act
        List<String> omitted = omittedPathsOf(newFileDiff("src/Novo.java", 2));

        // Assert
        assertEquals(List.of("src/Novo.java"), omitted);
    }

    @Test
    @DisplayName("detecta caminho com espaço e acento sem caracteres extras")
    void detectsPathWithSpacesAndAccents() {
        // Act
        List<String> omitted = omittedPathsOf(fixture("caminho-com-espaco.diff"));

        // Assert
        assertEquals(List.of("src/exercícios da aula/Olá Mundo.java"), omitted);
    }

    @Test
    @DisplayName("ignora binário com espaço no caminho usando o cabeçalho \"diff --git\"")
    void detectsBinaryPathWithSpacesFromHeader() {
        // Arrange
        String diff = """
                diff --git a/img/minha foto.png b/img/minha foto.png
                new file mode 100644
                index 0000000..cb7a6be
                Binary files /dev/null and b/img/minha foto.png differ
                """;

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertEquals(List.of("img/minha foto.png"), result.ignoredFiles());
    }

    // ---------------------------------------------------------------- limite de tamanho

    @Test
    @DisplayName("abaixo do limite, o conteúdo é idêntico ao diff de entrada")
    void belowLimitContentIsIdentical() {
        // Arrange
        String diff = fixture("java-simples.diff");

        // Act
        FilteredDiff result = new DiffFilter(diff.length()).filter(diff);

        // Assert
        assertEquals(diff, result.content());
        assertFalse(result.isReduced());
    }

    @Test
    @DisplayName("acima do limite, mantém arquivos inteiros em ordem e omite os que não cabem")
    void aboveLimitKeepsWholeFilesAndOmitsTheRest() {
        // Arrange
        String first = newFileDiff("src/A.java", 5);
        String second = newFileDiff("src/B.java", 5);
        String third = newFileDiff("src/C.java", 5);
        DiffFilter filter = new DiffFilter(first.length() + second.length());

        // Act
        FilteredDiff result = filter.filter(first + second + third);

        // Assert
        assertEquals(first + second, result.content());
        assertEquals(List.of("src/C.java"), result.omittedFiles());
        assertFalse(result.truncated());
        assertTrue(result.isReduced());
    }

    @Test
    @DisplayName("um arquivo menor depois de um omitido ainda entra se couber")
    void smallerLaterFileStillFits() {
        // Arrange
        String small = newFileDiff("src/Pequeno.java", 3);
        String big = newFileDiff("src/Grande.java", 200);
        String alsoSmall = newFileDiff("src/OutroPequeno.java", 3);
        DiffFilter filter = new DiffFilter(small.length() + alsoSmall.length() + 10);

        // Act
        FilteredDiff result = filter.filter(small + big + alsoSmall);

        // Assert
        assertEquals(small + alsoSmall, result.content());
        assertEquals(List.of("src/Grande.java"), result.omittedFiles());
        assertTrue(result.isReduced());
    }

    @Test
    @DisplayName("primeiro arquivo maior que o limite é cortado numa quebra de linha, com aviso")
    void firstFileLargerThanLimitIsCutAtLineBreak() {
        // Arrange
        String big = newFileDiff("src/Grande.java", 300);
        int limit = 1_000;

        // Act
        FilteredDiff result = new DiffFilter(limit).filter(big);

        // Assert
        String content = result.content();
        String kept = content.substring(0, content.length() - (MARKER + "\n").length());
        assertTrue(result.truncated());
        assertTrue(result.isReduced());
        assertTrue(content.endsWith(MARKER + "\n"));
        assertTrue(content.length() <= limit, "tamanho " + content.length());
        assertTrue(kept.endsWith("\n"));
        assertTrue(big.startsWith(kept));
    }

    @Test
    @DisplayName("arquivo cortado não é listado como omitido")
    void truncatedFileIsNotListedAsOmitted() {
        // Arrange
        String big = newFileDiff("src/Grande.java", 300);

        // Act
        FilteredDiff result = new DiffFilter(1_000).filter(big);

        // Assert
        assertTrue(result.omittedFiles().isEmpty());
    }

    @Test
    @DisplayName("depois de cortar o primeiro arquivo, os seguintes que não cabem são omitidos")
    void filesAfterTruncatedOneAreOmitted() {
        // Arrange
        String big = newFileDiff("src/Grande.java", 300);
        String next = newFileDiff("src/Outro.java", 50);

        // Act
        FilteredDiff result = new DiffFilter(1_000).filter(big + next);

        // Assert
        assertTrue(result.truncated());
        assertEquals(List.of("src/Outro.java"), result.omittedFiles());
    }

    @Test
    @DisplayName("sem quebra de linha dentro do limite, envia só o aviso de corte")
    void sendsOnlyMarkerWhenNoLineBreakFits() {
        // Arrange
        String hugeLine = "diff --git a/A.java b/A.java\n+" + "x".repeat(5_000) + "\n";
        int limit = MARKER.length() + 10;

        // Act
        FilteredDiff result = new DiffFilter(limit).filter(hugeLine);

        // Assert
        assertEquals(MARKER + "\n", result.content());
        assertTrue(result.truncated());
    }

    @Test
    @DisplayName("o corte nunca passa do limite, mesmo com a quebra de linha na última posição")
    void cutNeverExceedsLimitAtBoundary() {
        // Arrange
        int limit = MARKER.length() + 61;
        int budget = limit - MARKER.length() - 1;
        String header = "diff --git a/A.java b/A.java\n";
        String boundaryLine = "+" + "x".repeat(budget - header.length() - 1) + "\n";
        String diff = header + boundaryLine + "+mais uma linha\n".repeat(50);

        // Act
        FilteredDiff result = new DiffFilter(limit).filter(diff);

        // Assert
        assertTrue(result.content().length() <= limit,
                "tamanho " + result.content().length() + " > limite " + limit);
    }

    // ---------------------------------------------------------------- todas as fixtures

    static Stream<Arguments> fixturesAndLimits() {
        List<String> names = List.of(
                "java-simples.diff", "so-binarios.diff", "codigo-e-lockfile.diff",
                "arquivo-em-target.diff", "primeiro-commit.diff", "renomeacao.diff",
                "arquivo-apagado.diff", "vazio.diff", "caminho-com-espaco.diff");
        return names.stream().flatMap(name -> Stream.of(
                Arguments.of(name, DiffFilter.DEFAULT_MAX_CHARS),
                Arguments.of(name, 300)));
    }

    @ParameterizedTest(name = "{0} com limite {1}")
    @MethodSource("fixturesAndLimits")
    @DisplayName("filtrar qualquer fixture nunca lança exceção")
    void neverThrowsOnFixtures(String name, int limit) {
        // Arrange
        String diff = fixture(name);
        DiffFilter filter = new DiffFilter(limit);

        // Act / Assert
        assertDoesNotThrow(() -> filter.filter(diff));
    }

    @ParameterizedTest(name = "{0} com limite {1}")
    @MethodSource("fixturesAndLimits")
    @DisplayName("o conteúdo filtrado nunca passa do limite")
    void contentNeverExceedsLimitOnFixtures(String name, int limit) {
        // Act
        FilteredDiff result = new DiffFilter(limit).filter(fixture(name));

        // Assert
        assertTrue(result.content().length() <= limit);
    }

    @ParameterizedTest(name = "{0} com limite {1}")
    @MethodSource("fixturesAndLimits")
    @DisplayName("arquivos ignorados ou omitidos não aparecem no conteúdo")
    void ignoredAndOmittedFilesAreAbsentFromContent(String name, int limit) {
        // Act
        FilteredDiff result = new DiffFilter(limit).filter(fixture(name));

        // Assert
        Stream.concat(result.ignoredFiles().stream(), result.omittedFiles().stream())
                .forEach(path -> assertFalse(result.content().contains("b/" + path),
                        path + " ainda aparece no conteúdo"));
    }

    // ---------------------------------------------------------------- auxiliares

    private static void assertIgnoredAsGenerated(String path) {
        // Arrange
        String diff = newFileDiff(path, 2);

        // Act
        FilteredDiff result = new DiffFilter().filter(diff);

        // Assert
        assertTrue(result.isEmpty());
        assertEquals(List.of(path), result.ignoredFiles());
    }

    /**
     * Revela o caminho que o filtro detectou para o diff: coloca um arquivo antes que ocupa
     * todo o limite, de modo que o diff testado seja omitido e listado em omittedFiles.
     */
    private static List<String> omittedPathsOf(String diff) {
        String filler = newFileDiff("src/Preenchimento.java", 3);
        return new DiffFilter(filler.length()).filter(filler + diff).omittedFiles();
    }

    /** Diff de arquivo novo no mesmo formato do git show. */
    private static String newFileDiff(String path, int lines) {
        StringBuilder diff = new StringBuilder()
                .append("diff --git a/").append(path).append(" b/").append(path).append('\n')
                .append("new file mode 100644\n")
                .append("index 0000000..1234567\n")
                .append("--- /dev/null\n")
                .append("+++ b/").append(path).append('\n')
                .append("@@ -0,0 +1,").append(lines).append(" @@\n");
        for (int i = 1; i <= lines; i++) {
            diff.append("+        System.out.println(\"linha ").append(i).append("\");\n");
        }
        return diff.toString();
    }

    private static String fixture(String name) {
        try (InputStream in = DiffFilterTest.class.getResourceAsStream("/fixtures/" + name)) {
            assertNotNull(in, "fixture não encontrada: " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
