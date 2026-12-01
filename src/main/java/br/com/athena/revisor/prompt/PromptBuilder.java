package br.com.athena.revisor.prompt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import br.com.athena.revisor.git.FilteredDiff;

/**
 * Monta o {@link Prompt} de um commit a partir dos templates em
 * {@code src/main/resources/prompts/}.
 *
 * <p>O template do usuário tem os placeholders {@code {{mensagem_do_commit}}},
 * {@code {{observacoes}}} e {@code {{diff}}}. A substituição é feita numa passada só, sobre
 * o template: um {@code {{...}}} que apareça no código do aluno nunca é substituído.
 */
public class PromptBuilder {

    static final String SYSTEM_TEMPLATE = "/prompts/system.md";
    static final String USER_TEMPLATE = "/prompts/user.md";

    static final String EMPTY_MESSAGE = "(commit sem mensagem)";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([a-z_]+)}}");
    /** Qualquer coisa entre chaves duplas, para achar placeholders malformados. */
    private static final Pattern ANY_PLACEHOLDER = Pattern.compile("\\{\\{([^}]*)}}");
    private static final Set<String> REQUIRED_PLACEHOLDERS =
            Set.of("mensagem_do_commit", "observacoes", "diff");

    /** Marcações que delimitam os dados no prompt; não podem ser imitadas pelo conteúdo. */
    private static final Pattern DELIMITER_TAG = Pattern.compile(
            "(?i)<\\s*(/?)\\s*(diff|mensagem_do_commit|observacoes)\\b[^>]*>");

    private final String systemTemplate;
    private final String userTemplate;

    /** Usa os templates empacotados no jar. */
    public PromptBuilder() {
        this(loadResource(SYSTEM_TEMPLATE), loadResource(USER_TEMPLATE));
    }

    public PromptBuilder(String systemTemplate, String userTemplate) {
        this.systemTemplate = requireText(systemTemplate, "do sistema");
        this.userTemplate = requireText(userTemplate, "do usuário");
        validatePlaceholders(this.userTemplate);
    }

    public Prompt build(String commitMessage, FilteredDiff diff) {
        Objects.requireNonNull(diff, "O diff filtrado não pode ser nulo.");
        Map<String, String> values = Map.of(
                "mensagem_do_commit", neutralize(messageOrDefault(commitMessage)),
                "observacoes", notesAbout(diff),
                "diff", neutralize(diff.content().strip()));
        return new Prompt(systemTemplate.strip(), fill(userTemplate, values).strip());
    }

    /** Avisos para o LLM sobre o que não está no diff. Vazio quando o diff está completo. */
    private static String notesAbout(FilteredDiff diff) {
        StringBuilder notes = new StringBuilder();
        if (!diff.ignoredFiles().isEmpty()) {
            notes.append("Arquivos do commit que não foram enviados por serem binários ou ")
                    .append("gerados automaticamente (isso é normal; não comente o conteúdo ")
                    .append("deles nem sugira removê-los): ")
                    .append(join(diff.ignoredFiles())).append("\n\n");
        }
        if (!diff.omittedFiles().isEmpty()) {
            notes.append("O commit é grande, e estes arquivos ficaram de fora do diff por ")
                    .append("causa do tamanho (não comente o conteúdo deles; considere ")
                    .append("sugerir commits menores): ")
                    .append(join(diff.omittedFiles())).append("\n\n");
        }
        if (diff.truncated()) {
            notes.append("Um arquivo foi cortado no meio por ser grande demais. O trecho ")
                    .append("termina na marcação de corte; não comente o que não aparece.\n\n");
        }
        if (notes.isEmpty()) {
            return "";
        }
        return "<observacoes>\n" + neutralize(notes.toString().strip())
                + "\n</observacoes>\n\n";
    }

    private static String fill(String template, Map<String, String> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String value = values.get(matcher.group(1));
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /** Impede que o diff ou a mensagem "fechem" a marcação e escrevam fora dela. */
    private static String neutralize(String text) {
        // Escapa só os sinais < e >: o resto do texto do aluno chega intacto ao LLM.
        return DELIMITER_TAG.matcher(text).replaceAll(match -> Matcher.quoteReplacement(
                "&lt;" + match.group().substring(1, match.group().length() - 1) + "&gt;"));
    }

    private static String messageOrDefault(String commitMessage) {
        return commitMessage == null || commitMessage.isBlank()
                ? EMPTY_MESSAGE
                : commitMessage.strip();
    }

    private static String join(List<String> files) {
        return String.join(", ", files);
    }

    private static void validatePlaceholders(String template) {
        Matcher matcher = ANY_PLACEHOLDER.matcher(template);
        Set<String> found = new HashSet<>();
        while (matcher.find()) {
            String name = matcher.group(1);
            if (!REQUIRED_PLACEHOLDERS.contains(name)) {
                throw new PromptTemplateException(
                        "O template do usuário tem um placeholder desconhecido: {{" + name + "}}");
            }
            found.add(name);
        }
        for (String required : REQUIRED_PLACEHOLDERS) {
            if (!found.contains(required)) {
                throw new PromptTemplateException(
                        "O template do usuário não tem o placeholder {{" + required + "}}");
            }
        }
    }

    private static String requireText(String template, String description) {
        if (template == null || template.isBlank()) {
            throw new PromptTemplateException("O template " + description + " está vazio.");
        }
        return template;
    }

    static String loadResource(String path) {
        try (InputStream stream = PromptBuilder.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new PromptTemplateException("Template de prompt não encontrado: " + path);
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new PromptTemplateException("Não foi possível ler o template " + path, e);
        }
    }
}
