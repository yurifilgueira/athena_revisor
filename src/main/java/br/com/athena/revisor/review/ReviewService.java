package br.com.athena.revisor.review;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;

import br.com.athena.revisor.feedback.Feedback;
import br.com.athena.revisor.feedback.FeedbackHistory;
import br.com.athena.revisor.feedback.FeedbackHistoryException;
import br.com.athena.revisor.feedback.FeedbackParser;
import br.com.athena.revisor.feedback.FeedbackPrinter;
import br.com.athena.revisor.git.CommitInfo;
import br.com.athena.revisor.git.CommitSource;
import br.com.athena.revisor.git.DiffFilter;
import br.com.athena.revisor.git.FilteredDiff;
import br.com.athena.revisor.llm.LlmClient;
import br.com.athena.revisor.prompt.Prompt;
import br.com.athena.revisor.prompt.PromptBuilder;

/**
 * Revisa o commit atual: lê o commit, filtra o diff, monta o prompt, chama o LLM, interpreta
 * a resposta, mostra o feedback e salva no histórico.
 *
 * <p>Erros esperados (git, LLM, resposta inválida) são lançados como exceções; quem chama
 * (o {@code Main}) transforma qualquer erro em um aviso curto, sem quebrar o commit.
 */
public class ReviewService {

    static final String WAITING_MESSAGE = "Athena Revisor está analisando seu commit";
    static final String MERGE_SKIPPED = "Athena Revisor: commit de merge não é revisado "
            + "(as mudanças já foram revisadas commit a commit na branch de origem).";
    static final String NOTHING_TO_REVIEW = "Athena Revisor: nada para revisar neste commit "
            + "(ele não altera arquivos de código: está vazio ou só tem binários e arquivos "
            + "gerados).";

    private final CommitSource commits;
    private final DiffFilter diffFilter;
    private final PromptBuilder promptBuilder;
    private final LlmClient llm;
    private final FeedbackParser parser;
    private final FeedbackPrinter printer;
    private final FeedbackHistory history;
    private final WaitingIndicator waiting;
    private final PrintStream out;

    public ReviewService(CommitSource commits, DiffFilter diffFilter, PromptBuilder promptBuilder,
                         LlmClient llm, FeedbackParser parser, FeedbackPrinter printer,
                         FeedbackHistory history, WaitingIndicator waiting, PrintStream out) {
        this.commits = commits;
        this.diffFilter = diffFilter;
        this.promptBuilder = promptBuilder;
        this.llm = llm;
        this.parser = parser;
        this.printer = printer;
        this.history = history;
        this.waiting = waiting;
        this.out = out;
    }

    public void review() {
        CommitInfo commit = commits.readHeadCommit();
        if (commit.mergeCommit()) {
            out.println(MERGE_SKIPPED);
            return;
        }
        FilteredDiff diff = diffFilter.filter(commit.diff());
        if (diff.isEmpty()) {
            out.println(NOTHING_TO_REVIEW);
            return;
        }
        warnIfReduced(diff);
        Feedback feedback = askLlm(commit, diff);
        printer.print(feedback);
        saveToHistory(commit, feedback);
    }

    private Feedback askLlm(CommitInfo commit, FilteredDiff diff) {
        Prompt prompt = promptBuilder.build(commit.message(), diff);
        String response = waiting.during(WAITING_MESSAGE,
                () -> llm.complete(prompt.system(), prompt.user()));
        return parser.parse(response);
    }

    /** O aluno precisa saber que a revisão não cobre o commit inteiro. */
    private void warnIfReduced(FilteredDiff diff) {
        if (!diff.isReduced()) {
            return;
        }
        List<String> left = diff.omittedFiles();
        String detail = left.isEmpty() ? "um arquivo grande foi revisado só em parte"
                : left.size() + " arquivo(s) ficaram de fora: " + String.join(", ", left);
        out.println("Athena Revisor: este commit é grande, então " + detail
                + ". Commits menores recebem revisões mais completas.");
    }

    /** O feedback já foi exibido: uma falha ao salvar vira só um aviso. */
    private void saveToHistory(CommitInfo commit, Feedback feedback) {
        try {
            List<Path> files = history.save(commit, llm.model(), feedback);
            out.println("Feedback salvo em " + files.getFirst());
        } catch (FeedbackHistoryException e) {
            out.println("Athena Revisor: " + e.getMessage());
        }
    }
}
