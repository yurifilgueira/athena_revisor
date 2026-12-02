package br.com.athena.revisor.git;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Prepara o diff de um commit para o LLM: remove arquivos binários e gerados
 * automaticamente e, se o resultado for grande demais, reduz o tamanho.
 *
 * <p>Para reduzir, mantém arquivos inteiros, na ordem do diff, enquanto couberem no limite;
 * os que não cabem são omitidos (e listados). Só quando um arquivo sozinho passa do limite
 * ele é cortado no meio, numa quebra de linha.
 */
public class DiffFilter {

    /** Limite padrão de caracteres do diff enviado ao LLM. */
    public static final int DEFAULT_MAX_CHARS = 20_000;

    static final String TRUNCATION_MARKER = "[... diff cortado: arquivo grande demais ...]";

    /** Menor limite aceito: precisa caber ao menos o marcador de corte. */
    static final int MIN_MAX_CHARS = TRUNCATION_MARKER.length() + 2;

    private static final String FILE_HEADER = "diff --git ";

    /** Arquivos de lock de gerenciadores de dependências: gerados, nunca escritos à mão. */
    private static final Set<String> GENERATED_FILE_NAMES = Set.of(
            "package-lock.json", "npm-shrinkwrap.json", "yarn.lock", "pnpm-lock.yaml",
            "bun.lockb", "poetry.lock", "pipfile.lock", "uv.lock", "cargo.lock",
            "composer.lock", "gemfile.lock", "go.sum", "packages.lock.json");

    /** Pastas de saída de build e de dependências baixadas. */
    private static final Set<String> GENERATED_DIRECTORIES = Set.of(
            "target", "build", "dist", "out", "node_modules", "vendor", ".gradle",
            "__pycache__", ".next", ".nuxt", "coverage");

    /** Arquivos minificados ou derivados de outros. */
    private static final List<String> GENERATED_SUFFIXES = List.of(
            ".min.js", ".min.css", ".map", ".pyc", ".class");

    private final int maxChars;

    public DiffFilter() {
        this(DEFAULT_MAX_CHARS);
    }

    public DiffFilter(int maxChars) {
        if (maxChars < MIN_MAX_CHARS) {
            throw new IllegalArgumentException(
                    "O limite do diff precisa ter pelo menos " + MIN_MAX_CHARS + " caracteres.");
        }
        this.maxChars = maxChars;
    }

    public FilteredDiff filter(String diff) {
        List<String> ignored = new ArrayList<>();
        List<FileDiff> relevant = new ArrayList<>();
        for (FileDiff file : splitByFile(diff)) {
            if (file.isBinary() || isGenerated(file.path())) {
                ignored.add(file.path());
            } else {
                relevant.add(file);
            }
        }
        return fitToLimit(relevant, ignored);
    }

    private FilteredDiff fitToLimit(List<FileDiff> files, List<String> ignored) {
        StringBuilder content = new StringBuilder();
        List<String> omitted = new ArrayList<>();
        boolean truncated = false;
        for (FileDiff file : files) {
            int available = maxChars - content.length();
            if (file.text().length() <= available) {
                content.append(file.text());
            } else if (content.isEmpty()) {
                content.append(cutAtLineBreak(file.text(), maxChars));
                truncated = true;
            } else {
                omitted.add(file.path());
            }
        }
        return new FilteredDiff(content.toString(), ignored, omitted, truncated);
    }

    private static String cutAtLineBreak(String text, int maxChars) {
        // O texto mantido (até o '\n', inclusive) + marcador + '\n' final cabem em maxChars.
        int budget = maxChars - TRUNCATION_MARKER.length() - 2;
        int cut = text.lastIndexOf('\n', budget);
        String kept = cut > 0 ? text.substring(0, cut + 1) : "";
        return kept + TRUNCATION_MARKER + "\n";
    }

    static boolean isGenerated(String path) {
        String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        String[] segments = normalized.split("/");
        String fileName = segments[segments.length - 1];
        if (GENERATED_FILE_NAMES.contains(fileName)) {
            return true;
        }
        for (int i = 0; i < segments.length - 1; i++) {
            if (GENERATED_DIRECTORIES.contains(segments[i])) {
                return true;
            }
        }
        return GENERATED_SUFFIXES.stream().anyMatch(fileName::endsWith);
    }

    /** Divide o diff unificado em um bloco por arquivo (cada um começa em "diff --git"). */
    private static List<FileDiff> splitByFile(String diff) {
        List<FileDiff> files = new ArrayList<>();
        if (diff == null || diff.isBlank()) {
            return files;
        }
        StringBuilder current = null;
        for (String line : diff.split("(?<=\n)")) {
            if (line.startsWith(FILE_HEADER)) {
                if (current != null) {
                    files.add(FileDiff.of(current.toString()));
                }
                current = new StringBuilder();
            }
            if (current != null) {
                current.append(line);
            }
        }
        if (current != null) {
            files.add(FileDiff.of(current.toString()));
        }
        return files;
    }

    /** O trecho do diff referente a um arquivo. */
    private record FileDiff(String path, String text, boolean isBinary) {

        static FileDiff of(String text) {
            List<String> lines = text.lines().toList();
            return new FileDiff(pathOf(lines), text, isBinary(lines));
        }

        private static boolean isBinary(List<String> lines) {
            return lines.stream().anyMatch(line ->
                    (line.startsWith("Binary files ") && line.endsWith(" differ"))
                            || line.equals("GIT binary patch"));
        }

        /**
         * Caminho do arquivo, na ordem de confiabilidade: "+++ b/" (estado novo),
         * "--- a/" (arquivo apagado), "rename to"/"copy to", e por fim o cabeçalho
         * "diff --git". Limitação: nomes com TAB, aspas ou barra invertida, que o git ainda
         * põe entre aspas, saem com as aspas.
         */
        private static String pathOf(List<String> lines) {
            for (String line : lines) {
                if (line.startsWith("+++ b/")) {
                    return withoutTrailingTab(line.substring("+++ b/".length()));
                }
            }
            for (String line : lines) {
                if (line.startsWith("--- a/")) {
                    return withoutTrailingTab(line.substring("--- a/".length()));
                }
                if (line.startsWith("rename to ")) {
                    return line.substring("rename to ".length());
                }
                if (line.startsWith("copy to ")) {
                    return line.substring("copy to ".length());
                }
            }
            return pathFromHeader(lines.getFirst());
        }

        /** O git termina as linhas "---"/"+++" com um TAB quando o caminho tem espaços. */
        private static String withoutTrailingTab(String path) {
            return path.endsWith("\t") ? path.substring(0, path.length() - 1) : path;
        }

        /** "diff --git a/X b/X": com os dois lados iguais, X ocupa metade do resto. */
        private static String pathFromHeader(String header) {
            String rest = header.substring(FILE_HEADER.length());
            int half = (rest.length() - 1) / 2;
            if (rest.length() % 2 == 1 && rest.startsWith("a/") && half > 2) {
                return rest.substring(half + 1 + 2);
            }
            return rest;
        }
    }
}
