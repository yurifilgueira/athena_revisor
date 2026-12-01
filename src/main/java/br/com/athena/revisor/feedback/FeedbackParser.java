package br.com.athena.revisor.feedback;

import java.util.ArrayList;
import java.util.List;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Converte o texto devolvido pelo LLM em {@link Feedback}.
 *
 * <p>O LLM deve devolver um objeto JSON com os campos {@code resumo}, {@code pontos_positivos},
 * {@code sugestoes} e {@code para_estudar}. O parser é tolerante com o que não compromete o
 * feedback (texto antes ou depois do JSON, campos opcionais ausentes, sugestões incompletas),
 * mas falha quando não há JSON válido ou quando falta o {@code resumo}.
 */
public class FeedbackParser {

    /** Máximo de sugestões exibidas ao aluno; as demais são descartadas. */
    public static final int MAX_SUGGESTIONS = 5;

    /** Rejeita conteúdo depois do objeto (ex.: dois objetos seguidos) em vez de ler só o primeiro. */
    private final ObjectMapper mapper = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    public Feedback parse(String llmResponse) {
        JsonNode root = readJsonObject(llmResponse);
        return new Feedback(
                requiredText(root, "resumo"),
                textList(root, "pontos_positivos"),
                suggestions(root),
                textList(root, "para_estudar"));
    }

    private JsonNode readJsonObject(String llmResponse) {
        if (llmResponse == null || llmResponse.isBlank()) {
            throw new FeedbackParseException("O LLM devolveu uma resposta vazia.");
        }
        String json = extractJsonObject(llmResponse);
        try {
            JsonNode root = mapper.readTree(json);
            // Proteção: o recorte sempre começa em '{', então o Jackson lê um objeto ou falha antes.
            if (root == null || !root.isObject()) {
                throw new FeedbackParseException("A resposta do LLM não é um objeto JSON.");
            }
            return root;
        } catch (JacksonException e) {
            throw new FeedbackParseException("A resposta do LLM não é um JSON válido.", e);
        }
    }

    /**
     * Recorta do primeiro '{' ao último '}', descartando texto ou blocos de markdown
     * (```json ... ```) que o LLM às vezes coloca em volta do JSON.
     */
    private String extractJsonObject(String text) {
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new FeedbackParseException("A resposta do LLM não contém um objeto JSON.");
        }
        return text.substring(start, end + 1);
    }

    private String requiredText(JsonNode node, String field) {
        String value = optionalText(node, field);
        if (value == null) {
            throw new FeedbackParseException(
                    "A resposta do LLM não tem o campo obrigatório \"" + field + "\".");
        }
        return value;
    }

    private String optionalText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.stringValue().isBlank()) {
            return null;
        }
        return value.stringValue().strip();
    }

    private List<String> textList(JsonNode root, String field) {
        List<String> result = new ArrayList<>();
        for (JsonNode item : arrayItems(root, field)) {
            if (item.isString() && !item.stringValue().isBlank()) {
                result.add(item.stringValue().strip());
            }
        }
        return result;
    }

    private List<Suggestion> suggestions(JsonNode root) {
        List<Suggestion> result = new ArrayList<>();
        for (JsonNode item : arrayItems(root, "sugestoes")) {
            if (result.size() == MAX_SUGGESTIONS) {
                break;
            }
            if (item.isObject() && optionalText(item, "problema") != null) {
                result.add(toSuggestion(item));
            }
        }
        return result;
    }

    private Suggestion toSuggestion(JsonNode item) {
        return new Suggestion(
                optionalText(item, "arquivo"),
                lineNumber(item.get("linha")),
                optionalText(item, "problema"),
                optionalText(item, "por_que_importa"),
                optionalText(item, "como_melhorar"));
    }

    /** Aceita número inteiro positivo ou texto só com dígitos; qualquer outra coisa vira null. */
    private Integer lineNumber(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isIntegralNumber() && node.canConvertToInt() && node.intValue() > 0) {
            return node.intValue();
        }
        if (node.isString() && node.stringValue().strip().matches("[1-9]\\d{0,8}")) {
            return Integer.parseInt(node.stringValue().strip());
        }
        return null;
    }

    private Iterable<JsonNode> arrayItems(JsonNode root, String field) {
        JsonNode value = root.get(field);
        if (value == null || !value.isArray()) {
            return List.of();
        }
        return value.values();
    }
}
