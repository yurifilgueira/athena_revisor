package br.com.athena.revisor.feedback;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import br.com.athena.revisor.git.CommitInfo;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Salva cada feedback em dois arquivos com o mesmo nome: um {@code .md}, para o aluno reler,
 * e um {@code .json}, com os dados e no mesmo formato que o LLM devolve (pode ser lido de
 * novo pelo {@link FeedbackParser}).
 *
 * <p>Os nomes seguem o padrão {@code AAAA-MM-DD_HH-mm-ss_<hash curto>}; se já existir um
 * arquivo com o mesmo nome, é acrescentado um sufixo {@code -2}, {@code -3}...
 */
public class FeedbackHistory {

    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final DateTimeFormatter DISPLAY_TIME =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final Path directory;
    private final Clock clock;
    private final ObjectMapper mapper = JsonMapper.builder().build();

    public FeedbackHistory(Path directory, Clock clock) {
        this.directory = directory;
        this.clock = clock;
    }

    /**
     * Salva o feedback e devolve os caminhos dos arquivos criados (Markdown e JSON).
     *
     * @param model modelo de LLM usado; pode ser {@code null}
     */
    public List<Path> save(CommitInfo commit, String model, Feedback feedback) {
        ZonedDateTime now = ZonedDateTime.now(clock);
        try {
            Files.createDirectories(directory);
            String baseName = now.format(FILE_TIME) + "_" + commit.shortHash();
            for (int attempt = 1; ; attempt++) {
                String name = attempt == 1 ? baseName : baseName + "-" + attempt;
                Path markdown = directory.resolve(name + ".md");
                Path json = directory.resolve(name + ".json");
                if (Files.exists(markdown) || Files.exists(json)) {
                    continue;
                }
                try {
                    writeNew(markdown, toMarkdown(commit, model, now, feedback));
                } catch (FileAlreadyExistsException e) {
                    continue; // outro processo criou o arquivo depois da checagem
                }
                writeNew(json, toJson(commit, model, now, feedback));
                return List.of(markdown, json);
            }
        } catch (IOException e) {
            throw new FeedbackHistoryException(
                    "Não foi possível salvar o feedback em " + directory + ".", e);
        }
    }

    private static void writeNew(Path file, String content) throws IOException {
        Files.writeString(file, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
    }

    String toMarkdown(CommitInfo commit, String model, ZonedDateTime when, Feedback feedback) {
        StringBuilder md = new StringBuilder();
        md.append("# Feedback do commit ").append(commit.shortHash()).append("\n\n");
        md.append("- **Data:** ").append(when.format(DISPLAY_TIME)).append("\n");
        if (model != null && !model.isBlank()) {
            md.append("- **Modelo:** ").append(model).append("\n");
        }
        md.append("- **Mensagem do commit:**\n\n");
        for (String line : commit.message().split("\\R", -1)) {
            md.append(line.isBlank() ? ">" : "> " + line).append("\n");
        }
        md.append("\n## Resumo\n\n").append(inline(feedback.summary())).append("\n");
        appendList(md, "Pontos positivos", feedback.strengths());
        appendSuggestions(md, feedback.suggestions());
        appendList(md, "Para estudar", feedback.topicsToStudy());
        return md.toString();
    }

    private static void appendList(StringBuilder md, String heading, List<String> items) {
        if (items.isEmpty()) {
            return;
        }
        md.append("\n## ").append(heading).append("\n\n");
        for (String item : items) {
            md.append("- ").append(inline(item)).append("\n");
        }
    }

    private static void appendSuggestions(StringBuilder md, List<Suggestion> suggestions) {
        md.append("\n## Sugestões\n\n");
        if (suggestions.isEmpty()) {
            md.append(FeedbackPrinter.NO_SUGGESTIONS).append("\n");
            return;
        }
        for (int i = 0; i < suggestions.size(); i++) {
            Suggestion suggestion = suggestions.get(i);
            md.append("### ").append(i + 1).append(". ").append(location(suggestion)).append("\n\n");
            appendDetail(md, "Problema", suggestion.problem());
            appendDetail(md, "Por que importa", suggestion.whyItMatters());
            appendDetail(md, "Como melhorar", suggestion.howToImprove());
        }
    }

    private static void appendDetail(StringBuilder md, String label, String value) {
        if (value != null && !value.isBlank()) {
            md.append("**").append(label).append(":** ").append(inline(value)).append("\n\n");
        }
    }

    private static String location(Suggestion suggestion) {
        if (suggestion.file() == null || suggestion.file().isBlank()) {
            return FeedbackPrinter.GENERAL_SUGGESTION;
        }
        String location = "`" + suggestion.file() + "`";
        return suggestion.line() == null ? location : location + ", linha " + suggestion.line();
    }

    /**
     * Junta as linhas de um texto do LLM numa só, para que uma quebra de linha seguida de
     * "##" ou "-" não crie títulos ou itens falsos no Markdown.
     */
    private static String inline(String value) {
        return value == null ? "" : value.strip().replaceAll("\\s*\\R\\s*", " ");
    }

    String toJson(CommitInfo commit, String model, ZonedDateTime when, Feedback feedback) {
        ObjectNode root = mapper.createObjectNode();
        ObjectNode commitNode = root.putObject("commit");
        commitNode.put("hash", commit.hash());
        commitNode.put("mensagem", commit.message());
        if (model == null || model.isBlank()) {
            root.putNull("modelo");
        } else {
            root.put("modelo", model);
        }
        root.put("data", when.toOffsetDateTime().toString());
        root.put("resumo", feedback.summary());
        addAll(root.putArray("pontos_positivos"), feedback.strengths());
        ArrayNode suggestions = root.putArray("sugestoes");
        for (Suggestion suggestion : feedback.suggestions()) {
            ObjectNode node = suggestions.addObject();
            node.put("arquivo", suggestion.file());
            node.put("linha", suggestion.line());
            node.put("problema", suggestion.problem());
            node.put("por_que_importa", suggestion.whyItMatters());
            node.put("como_melhorar", suggestion.howToImprove());
        }
        addAll(root.putArray("para_estudar"), feedback.topicsToStudy());
        return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
    }

    private static void addAll(ArrayNode array, List<String> items) {
        items.forEach(array::add);
    }
}
