package br.com.athena.revisor;

import java.io.PrintStream;

/**
 * Ponto de entrada do Athena Revisor. Só interpreta os argumentos e delega.
 */
public class Main {

    static final String USAGE = """
            Uso: java -jar athena-revisor.jar <comando>

            Comandos:
              install   instala o git hook post-commit no repositório atual
              review    revisa o último commit
            """;

    public static void main(String[] args) {
        run(args, System.out);
    }

    static void run(String[] args, PrintStream out) {
        out.print(USAGE);
    }
}
