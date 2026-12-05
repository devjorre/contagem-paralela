package paralelismo;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Métodos SerialCPU e ParallelCPU. */
public final class ContadorCPU {
    private ContadorCPU() {
    }

    /** SerialCPU a partir de um arquivo. A leitura do arquivo não entra no tempo. */
    public static Resultado serialCPU(Path arquivo, String palavra) throws IOException {
        return serialCPU(Texto.carregar(arquivo), Texto.prepararPalavra(palavra));
    }

    /** SerialCPU: um laço simples sobre todas as palavras. */
    public static Resultado serialCPU(Texto texto, byte[] alvo) {
        long t0 = System.nanoTime();
        int total = contarIntervalo(texto, alvo, 0, texto.totalPalavras());
        long t1 = System.nanoTime();
        return new Resultado("SerialCPU", total, (t1 - t0) / 1e6);
    }

    /** ParallelCPU a partir de um arquivo, criando um pool com o número de threads informado. */
    public static Resultado parallelCPU(Path arquivo, String palavra, int threads)
            throws IOException, InterruptedException, ExecutionException {
        Texto texto = Texto.carregar(arquivo);
        byte[] alvo = Texto.prepararPalavra(palavra);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            return parallelCPU(texto, alvo, pool, threads);
        } finally {
            pool.shutdown();
        }
    }

    /** ParallelCPU: divide as palavras em uma parte por thread e soma os totais parciais. */
    public static Resultado parallelCPU(Texto texto, byte[] alvo, ExecutorService pool, int threads)
            throws InterruptedException, ExecutionException {
        long t0 = System.nanoTime();
        int n = texto.totalPalavras();
        List<Callable<Integer>> tarefas = new ArrayList<>(threads);
        for (int t = 0; t < threads; t++) {
            int de = (int) ((long) n * t / threads);
            int ate = (int) ((long) n * (t + 1) / threads);
            tarefas.add(() -> contarIntervalo(texto, alvo, de, ate));
        }
        int total = 0;
        for (Future<Integer> parcial : pool.invokeAll(tarefas)) {
            total += parcial.get();
        }
        long t1 = System.nanoTime();
        return new Resultado("ParallelCPU", total, (t1 - t0) / 1e6);
    }

    /** Conta as ocorrências nas palavras de índice [de, ate). Usa só variáveis locais. */
    private static int contarIntervalo(Texto texto, byte[] alvo, int de, int ate) {
        byte[] dados = texto.dados;
        int[] inicio = texto.inicio;
        int total = 0;
        for (int i = de; i < ate; i++) {
            int base = inicio[i];
            if (inicio[i + 1] - base != alvo.length) {
                continue;
            }
            int j = 0;
            while (j < alvo.length && dados[base + j] == alvo[j]) {
                j++;
            }
            if (j == alvo.length) {
                total++;
            }
        }
        return total;
    }
}
