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

/**
 * Lê o commit atual (HEAD) de um repositório git chamando o executável {@code git}.
 */
public class GitService {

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

    private final Path workingDirectory;
    private final Duration timeout;

    public GitService(Path workingDirectory) {
        this(workingDirectory, DEFAULT_TIMEOUT);
    }

    public GitService(Path workingDirectory, Duration timeout) {
        this.workingDirectory = workingDirectory;
        this.timeout = timeout;
    }

    public CommitInfo readHeadCommit() {
        ensureInsideRepository();
        ensureHasCommits();
        return new CommitInfo(
                run("rev-parse", "HEAD").output().strip(),
                run("log", "-1", "--format=%B", "HEAD").output().strip(),
                readDiff(),
                parentCount() > 1);
    }

    private void ensureInsideRepository() {
        if (!run("rev-parse", "--is-inside-work-tree").succeeded()) {
            throw new GitException("Esta pasta não é um repositório git: " + workingDirectory);
        }
    }

    private void ensureHasCommits() {
        if (!run("rev-parse", "--verify", "--quiet", "HEAD").succeeded()) {
            throw new GitException("O repositório ainda não tem nenhum commit.");
        }
    }

    /**
     * Diff do HEAD contra o primeiro pai. No primeiro commit do repositório (sem pai),
     * {@code --root} faz o git mostrar todos os arquivos como adicionados.
     */
    private String readDiff() {
        return run("show", "--root", "--format=", "--patch", "--first-parent",
                "--no-color", "--no-ext-diff", "--src-prefix=a/", "--dst-prefix=b/",
                "HEAD").output();
    }

    private int parentCount() {
        String line = run("rev-list", "--parents", "-n", "1", "HEAD").output().strip();
        return line.split("\\s+").length - 1;
    }

    /** Executa um comando git e falha se ele não terminar com sucesso. */
    private Result run(String... args) {
        Result result = execute(args);
        if (!result.succeeded() && !isCheck(args)) {
            throw new GitException("O comando \"git " + args[0] + "\" falhou: "
                    + result.error().strip());
        }
        return result;
    }

    /** Comandos de verificação: a falha é uma resposta ("não"), não um erro. */
    private boolean isCheck(String... args) {
        return args[0].equals("rev-parse") && args.length > 1 && args[1].startsWith("--");
    }

    private Result execute(String... args) {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(CONFIG_OVERRIDES);
        command.addAll(List.of(args));

        Process process = start(command);
        CompletableFuture<String> stdout = readAsync(process.getInputStream());
        CompletableFuture<String> stderr = readAsync(process.getErrorStream());
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new GitException("O git demorou mais de " + describe(timeout)
                        + " para responder.");
            }
            return new Result(process.exitValue(), stdout.get(), stderr.get());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new GitException("A leitura do repositório git foi interrompida.", e);
        } catch (ExecutionException e) {
            throw new GitException("Não foi possível ler a saída do git.", e.getCause());
        }
    }

    private Process start(List<String> command) {
        try {
            return new ProcessBuilder(command)
                    .directory(workingDirectory.toFile())
                    .start();
        } catch (IOException e) {
            throw new GitException(
                    "Não foi possível executar o git. Ele está instalado e no PATH?", e);
        }
    }

    private static String describe(Duration duration) {
        if (duration.toMillis() < 1000) {
            return duration.toMillis() + " ms";
        }
        long seconds = duration.toSeconds();
        return seconds + (seconds == 1 ? " segundo" : " segundos");
    }

    private static CompletableFuture<String> readAsync(InputStream stream) {
        return CompletableFuture.supplyAsync(() -> {
            try (stream) {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private record Result(int exitCode, String output, String error) {
        boolean succeeded() {
            return exitCode == 0;
        }
    }
}
