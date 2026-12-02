package br.com.athena.revisor.review;

import java.io.PrintStream;
import java.time.Duration;
import java.util.function.Supplier;

/**
 * Animação de espera no terminal: um caractere girando e os segundos decorridos, na mesma
 * linha. Quando a saída não é um terminal (arquivo, pipe), a animação viraria lixo, então só
 * a mensagem é impressa, uma vez.
 */
public class ConsoleSpinner implements WaitingIndicator {

    /** Caracteres ASCII: funcionam em qualquer terminal, inclusive no Windows. */
    static final String FRAMES = "|/-\\";
    static final Duration FRAME_INTERVAL = Duration.ofMillis(120);

    private final PrintStream out;
    private final boolean animate;

    public ConsoleSpinner(PrintStream out, boolean animate) {
        this.out = out;
        this.animate = animate;
    }

    @Override
    public <T> T during(String message, Supplier<T> task) {
        if (!animate) {
            out.println(message + "...");
            return task.get();
        }
        Thread animation = Thread.ofVirtual().start(() -> animate(message));
        try {
            return task.get();
        } finally {
            animation.interrupt();
            joinQuietly(animation);
            clearLine(message);
        }
    }

    private void animate(String message) {
        long start = System.nanoTime();
        int frame = 0;
        while (!Thread.currentThread().isInterrupted()) {
            long seconds = Duration.ofNanos(System.nanoTime() - start).toSeconds();
            out.print("\r" + FRAMES.charAt(frame % FRAMES.length()) + " " + message + "... "
                    + seconds + "s");
            out.flush();
            frame++;
            try {
                Thread.sleep(FRAME_INTERVAL);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /** Apaga a linha da animação para o feedback começar numa linha limpa. */
    private void clearLine(String message) {
        out.print("\r" + " ".repeat(message.length() + 16) + "\r");
        out.flush();
    }

    private static void joinQuietly(Thread thread) {
        try {
            thread.join(FRAME_INTERVAL.multipliedBy(5));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
