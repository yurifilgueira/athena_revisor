package br.com.athena.revisor.git;

import java.util.List;

/**
 * Diff pronto para ser enviado ao LLM.
 *
 * @param content       o diff filtrado (e, se preciso, reduzido)
 * @param ignoredFiles  arquivos removidos por serem binários ou gerados automaticamente
 * @param omittedFiles  arquivos removidos porque o diff passaria do limite de tamanho
 * @param truncated     se algum arquivo foi cortado no meio por ser grande demais sozinho
 */
public record FilteredDiff(String content, List<String> ignoredFiles, List<String> omittedFiles,
                           boolean truncated) {

    public FilteredDiff {
        content = content == null ? "" : content;
        ignoredFiles = ignoredFiles == null ? List.of() : List.copyOf(ignoredFiles);
        omittedFiles = omittedFiles == null ? List.of() : List.copyOf(omittedFiles);
    }

    /** Não sobrou nada para revisar (diff vazio, ou só binários e arquivos gerados). */
    public boolean isEmpty() {
        return content.isBlank();
    }

    /** O diff enviado não é o commit inteiro (arquivos omitidos ou cortados). */
    public boolean isReduced() {
        return truncated || !omittedFiles.isEmpty();
    }
}
