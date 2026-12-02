package br.com.athena.revisor.git;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Lê o commit atual (HEAD) de um repositório git chamando o executável {@code git}.
 *
 * <p>Todos os comandos de uma leitura dividem um único prazo ({@link #DEFAULT_TIMEOUT} por
 * padrão), para que um git travado nunca prenda o terminal do aluno por mais que isso.
 */
public class GitService implements CommitSource {

    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    /**
     * Opções que neutralizam configurações pessoais do usuário que mudariam o formato da
     * saída: caminhos com acento sem escape, mensagens sempre em UTF-8 e sem linhas de
     * assinatura GPG misturadas à mensagem do commit.
     */
    private static final List<String> CONFIG_OVERRIDES = List.of(
            "-c", "core.quotePath=false",
            "-c", "i18n.logOutputEncoding=UTF-8",
            "-c", "log.showSignature=false");

    /**
     * Variáveis que fazem o git ignorar a pasta de trabalho e ler outro repositório. O git
     * define algumas delas ao rodar hooks; removê-las garante que quem decide o repositório
     * é sempre {@code workingDirectory}.
     */
    private static final List<String> REPOSITORY_ENV_VARS = List.of(
            "GIT_DIR", "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_OBJECT_DIRECTORY",
            "GIT_ALTERNATE_OBJECT_DIRECTORIES", "GIT_COMMON_DIR");

    /** Folga mínima para ler a saída de um processo que terminou bem no fim do prazo. */
    private static final long MIN_READ_MILLIS = 50;

    private final Path workingDirectory;
    private final Duration timeout;

    public GitService(Path workingDirectory) {
        this(workingDirectory, DEFAULT_TIMEOUT);
    }

    public GitService(Path workingDirectory, Duration timeout) {
        this.workingDirectory = workingDirectory;
        this.timeout = timeout;
    }

    /**
     * Pasta raiz do repositório (onde fica o {@code .git}), mesmo quando
     * {@code workingDirectory} é uma subpasta.
     */
    public Path repositoryRoot() {
        Deadline deadline = new Deadline(timeout);
        ensureInsideWorkTree(deadline);
        return Path.of(run(deadline, "rev-parse", "--show-toplevel").strip());
    }

    @Override
    public CommitInfo readHeadCommit() {
        Deadline deadline = new Deadline(timeout);
        ensureInsideWorkTree(deadline);
        ensureHasCommits(deadline);
        // Linha 1: hash; linha 2: hashes dos pais; restante: mensagem.
        String[] header = run(deadline, "show", "-s", "--format=%H%n%P%n%B", "HEAD")
                .split("\n", 3);
        return new CommitInfo(
                header[0].strip(),
                header.length > 2 ? header[2].strip() : "",
                readDiff(deadline),
                header.length > 1 && header[1].strip().contains(" "));
    }

    private void ensureInsideWorkTree(Deadline deadline) {
        Result result = execute(deadline, "rev-parse", "--is-inside-work-tree");
        if (!result.succeeded() || !result.output().strip().equals("true")) {
            throw new GitException("Esta pasta não é um repositório git: " + workingDirectory
                    + gitDetails(result));
        }
    }

    private void ensureHasCommits(Deadline deadline) {
        if (!execute(deadline, "rev-parse", "--verify", "--quiet", "HEAD").succeeded()) {
            throw new GitException("O repositório ainda não tem nenhum commit.");
        }
    }

    /**
     * Diff do HEAD contra o primeiro pai. No primeiro commit do repositório (sem pai),
     * {@code --root} faz o git mostrar todos os arquivos como adicionados. As opções
     * {@code --no-*} impedem que cores ou programas externos mudem o formato.
     */
    private String readDiff(Deadline deadline) {
        return run(deadline, "show", "--root", "--format=", "--patch", "--first-parent",
                "--no-color", "--no-ext-diff", "--no-textconv",
                "--src-prefix=a/", "--dst-prefix=b/", "HEAD");
    }

    /** Executa um comando que precisa dar certo e devolve a saída. */
    private String run(Deadline deadline, String... args) {
        Result result = execute(deadline, args);
        if (!result.succeeded()) {
            throw new GitException("O comando \"git " + args[0] + "\" falhou."
                    + gitDetails(result));
        }
        return result.output();
    }

    private static String gitDetails(Result result) {
        // Só a primeira linha: o aviso no terminal do aluno precisa ser curto.
        String error = result.error().strip().lines().findFirst().orElse("").strip();
        return error.isEmpty() ? "" : " Mensagem do git: " + error;
    }

    private Result execute(Deadline deadline, String... args) {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(CONFIG_OVERRIDES);
        command.addAll(List.of(args));

        Process process = start(command);
        closeQuietly(process);
        CompletableFuture<String> stdout = readAsync(process.getInputStream());
        CompletableFuture<String> stderr = readAsync(process.getErrorStream());
        try {
            if (!process.waitFor(deadline.remainingMillis(), TimeUnit.MILLISECONDS)) {
                throw timeoutException();
            }
            return new Result(process.exitValue(),
                    stdout.get(readMillis(deadline), TimeUnit.MILLISECONDS),
                    stderr.get(readMillis(deadline), TimeUnit.MILLISECONDS));
        } catch (TimeoutException e) {
            throw timeoutException();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitException("A leitura do repositório git foi interrompida.", e);
        } catch (ExecutionException e) {
            throw new GitException("Não foi possível ler a saída do git.", e.getCause());
        } finally {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }

    private static long readMillis(Deadline deadline) {
        return Math.max(MIN_READ_MILLIS, deadline.remainingMillis());
    }

    /** Fecha o stdin do git: ele nunca deve ficar esperando uma entrada do usuário. */
    private static void closeQuietly(Process process) {
        try {
            process.getOutputStream().close();
        } catch (IOException ignored) {
            // Sem stdin para fechar: nada a fazer.
        }
    }

    private GitException timeoutException() {
        return new GitException("O git demorou mais de " + describe(timeout)
                + " para responder.");
    }

    private Process start(List<String> command) {
        try {
            ProcessBuilder builder = new ProcessBuilder(command)
                    .directory(workingDirectory.toFile());
            builder.environment().keySet().removeAll(REPOSITORY_ENV_VARS);
            return builder.start();
        } catch (IOException e) {
            throw new GitException(
                    "Não foi possível executar o git. Ele está instalado e no PATH?", e);
        }
    }

    /** Lê o stream numa thread virtual própria, sem ocupar o pool comum do Java. */
    private static CompletableFuture<String> readAsync(InputStream stream) {
        CompletableFuture<String> future = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> {
            try (stream) {
                future.complete(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException e) {
                future.completeExceptionally(new UncheckedIOException(e));
            }
        });
        return future;
    }

    private static String describe(Duration duration) {
        if (duration.toMillis() < 1000) {
            return duration.toMillis() + " ms";
        }
        long seconds = duration.toSeconds();
        return seconds + (seconds == 1 ? " segundo" : " segundos");
    }

    private record Result(int exitCode, String output, String error) {
        boolean succeeded() {
            return exitCode == 0;
        }
    }

    /** Prazo único compartilhado pelos comandos de uma leitura. */
    private static final class Deadline {
        private final long endNanos;

        Deadline(Duration timeout) {
            this.endNanos = System.nanoTime() + timeout.toNanos();
        }

        long remainingMillis() {
            return Math.max(0, TimeUnit.NANOSECONDS.toMillis(endNanos - System.nanoTime()));
        }
    }
}
