package br.com.athena.revisor;

import java.io.PrintStream;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;

import br.com.athena.revisor.feedback.FeedbackHistory;
import br.com.athena.revisor.feedback.FeedbackHistoryException;
import br.com.athena.revisor.feedback.FeedbackParseException;
import br.com.athena.revisor.feedback.FeedbackParser;
import br.com.athena.revisor.feedback.FeedbackPrinter;
import br.com.athena.revisor.git.DiffFilter;
import br.com.athena.revisor.git.GitException;
import br.com.athena.revisor.git.GitService;
import br.com.athena.revisor.llm.LlmException;
import br.com.athena.revisor.llm.OpenRouterClient;
import br.com.athena.revisor.llm.OpenRouterConfig;
import br.com.athena.revisor.prompt.PromptBuilder;
import br.com.athena.revisor.prompt.PromptTemplateException;
import br.com.athena.revisor.review.ConsoleSpinner;
import br.com.athena.revisor.review.ReviewService;

/**
 * Ponto de entrada do Athena Revisor. Só interpreta os argumentos, monta as dependências e
 * delega.
 *
 * <p>Regra crítica: no modo {@code review}, que roda dentro do hook {@code post-commit},
 * nenhum erro pode escapar. Qualquer falha vira um aviso curto, e o código de saída é 0.
 */
public class Main {

    static final String USAGE = """
            Uso: java -jar athena-revisor.jar <comando>

            Comandos:
              install   instala o git hook post-commit no repositório atual
              review    revisa o último commit
            """;

    /** Opção usada pelo hook quando a saída é um terminal, para ligar animação e cores. */
    static final String TERMINAL_OPTION = "--terminal";
    static final Path HISTORY_DIRECTORY = Path.of(".athena", "historico");
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    public static void main(String[] args) {
        int exitCode = run(args, System.out, System.getenv(), Path.of("").toAbsolutePath());
        System.exit(exitCode);
    }

    static int run(String[] args, PrintStream out, Map<String, String> environment,
                   Path workingDirectory) {
        if (args.length == 0) {
            out.print(USAGE);
            return 0;
        }
        return switch (args[0]) {
            case "review" -> review(Arrays.asList(args).contains(TERMINAL_OPTION) || isTerminal(),
                    out, environment, workingDirectory);
            case "install" -> {
                out.println("O comando install ainda não está disponível nesta versão.");
                yield 1;
            }
            default -> {
                out.println("Comando desconhecido: " + args[0]);
                out.print(USAGE);
                yield 1;
            }
        };
    }

    static int review(boolean terminal, PrintStream out, Map<String, String> environment,
                      Path workingDirectory) {
        try {
            createReviewService(terminal, out, environment, workingDirectory).review();
        } catch (Throwable e) {
            out.println();
            out.println("Athena Revisor não conseguiu revisar este commit: " + describe(e));
            out.println("(Se você acabou de fazer um commit, ele foi registrado normalmente.)");
        }
        return 0;
    }

    private static ReviewService createReviewService(boolean terminal, PrintStream out,
                                                     Map<String, String> environment,
                                                     Path workingDirectory) {
        GitService git = new GitService(workingDirectory);
        Path root = git.repositoryRoot();
        OpenRouterConfig config = OpenRouterConfig.fromEnvironment(environment);
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
        boolean colors = terminal && !environment.containsKey("NO_COLOR");
        return new ReviewService(
                git,
                new DiffFilter(),
                new PromptBuilder(),
                new OpenRouterClient(config, httpClient),
                new FeedbackParser(),
                new FeedbackPrinter(out, colors),
                new FeedbackHistory(root.resolve(HISTORY_DIRECTORY), Clock.systemDefaultZone()),
                new ConsoleSpinner(out, terminal),
                out);
    }

    /**
     * Erros esperados do projeto têm mensagem escrita para o aluno; os inesperados mostram
     * só o tipo, sem detalhes técnicos.
     */
    private static String describe(Throwable e) {
        boolean expected = e instanceof GitException || e instanceof LlmException
                || e instanceof FeedbackParseException || e instanceof FeedbackHistoryException
                || e instanceof PromptTemplateException;
        if (expected && e.getMessage() != null && !e.getMessage().isBlank()) {
            return e.getMessage();
        }
        return "erro inesperado (" + e.getClass().getSimpleName() + ").";
    }

    private static boolean isTerminal() {
        java.io.Console console = System.console();
        return console != null && console.isTerminal();
    }
}
