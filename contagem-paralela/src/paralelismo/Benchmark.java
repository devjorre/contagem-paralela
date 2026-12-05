package paralelismo;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Framework de teste: executa todas as combinações, grava CSVs, gráficos e o relatório. */
public final class Benchmark {
    /** Execuções descartadas antes de medir, para o compilador JIT estabilizar. */
    static final int AQUECIMENTO = 15;

    private interface Execucao {
        Resultado executar() throws Exception;
    }

    private Benchmark() {
    }

    public static void rodar(Path pastaTextos, Path saida, String palavra, int amostras,
                             boolean aceitarCpu, Path readme) throws Exception {
        if (amostras < 3) {
            throw new IllegalArgumentException("O enunciado exige pelo menos 3 amostras.");
        }
        byte[] alvo = Texto.prepararPalavra(palavra);
        List<Texto> textos = carregarTextos(pastaTextos);
        Files.createDirectories(saida);

        Ambiente ambiente = new Ambiente();
        ambiente.palavra = palavra;
        ambiente.amostras = amostras;

        ContadorGPU gpu = null;
        try {
            long t0 = System.nanoTime();
            gpu = new ContadorGPU(aceitarCpu);
            ambiente.inicializacaoGpuMs = (System.nanoTime() - t0) / 1e6;
            ambiente.dispositivo = gpu.dispositivo();
        } catch (Throwable e) { // inclui UnsatisfiedLinkError quando não há driver OpenCL
            ambiente.erroGpu = String.valueOf(e.getMessage());
            System.out.println("AVISO: ParallelGPU não será medido: " + ambiente.erroGpu);
        }

        List<Medicao> medicoes = new ArrayList<>();
        try {
            for (Texto texto : textos) {
                System.out.printf("%n== %s (%d palavras) ==%n", texto.nome, texto.totalPalavras());
                Medicao serial = medir(texto, "SerialCPU", 1, amostras,
                        () -> ContadorCPU.serialCPU(texto, alvo));
                medicoes.add(serial);

                for (int threads : configuracoesDeThreads(ambiente.nucleos)) {
                    ExecutorService pool = Executors.newFixedThreadPool(threads);
                    try {
                        medicoes.add(conferir(serial, medir(texto, "ParallelCPU", threads, amostras,
                                () -> ContadorCPU.parallelCPU(texto, alvo, pool, threads))));
                    } finally {
                        pool.shutdown();
                    }
                }
                if (gpu != null) {
                    ContadorGPU g = gpu;
                    medicoes.add(conferir(serial, medir(texto, "ParallelGPU", 0, amostras,
                            () -> g.contar(texto, alvo))));
                }
            }
        } finally {
            if (gpu != null) gpu.close();
        }

        gravarCsv(saida, medicoes, ambiente);
        Graficos.gerar(saida, medicoes);
        System.out.println("\nCSVs e gráficos gravados em " + saida.toAbsolutePath());
        if (readme != null && Files.exists(readme)) {
            Relatorio.atualizar(readme, medicoes, ambiente);
            System.out.println("Relatório atualizado: " + readme.toAbsolutePath());
        }
    }

    /** Textos da pasta, uma carga ampliada em 4x e 16x e um texto sintético. */
    static List<Texto> carregarTextos(Path pasta) throws IOException {
        List<Path> arquivos;
        try (Stream<Path> s = Files.list(pasta)) {
            arquivos = s.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".txt"))
                    .sorted().collect(Collectors.toList());
        }
        if (arquivos.isEmpty()) {
            throw new IOException("Nenhum arquivo .txt em " + pasta.toAbsolutePath());
        }
        List<Texto> textos = new ArrayList<>();
        for (Path a : arquivos) textos.add(Texto.carregar(a));
        Texto maior = textos.stream().max((a, b) -> Long.compare(a.tamanhoBytes, b.tamanhoBytes)).get();
        textos.add(sintetico(200_000));
        textos.add(maior.repetir(4));
        textos.add(maior.repetir(16));
        textos.sort((a, b) -> Integer.compare(a.totalPalavras(), b.totalPalavras()));
        return textos;
    }

    /** Texto de natureza diferente: palavras aleatórias curtas, com semente fixa. */
    static Texto sintetico(int palavras) {
        Random r = new Random(42);
        String[] vocabulario = {"the", "and", "cpu", "gpu", "thread", "kernel", "java", "of"};
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < palavras; i++) {
            s.append(vocabulario[r.nextInt(vocabulario.length)]).append(' ');
        }
        return Texto.deString("Sintetico", s.toString(), s.length());
    }

    /** 1, 2, 4, 8... até o número de núcleos lógicos, o próprio número e o seu dobro. */
    static TreeSet<Integer> configuracoesDeThreads(int nucleos) {
        TreeSet<Integer> c = new TreeSet<>();
        for (int t = 1; t < nucleos; t *= 2) c.add(t);
        c.add(nucleos);
        c.add(nucleos * 2);
        return c;
    }

    private static Medicao medir(Texto texto, String metodo, int threads, int amostras,
                                 Execucao execucao) throws Exception {
        for (int i = 0; i < AQUECIMENTO; i++) execucao.executar();
        double[] tempos = new double[amostras];
        int ocorrencias = 0;
        for (int i = 0; i < amostras; i++) {
            Resultado r = execucao.executar();
            if (i > 0 && r.ocorrencias != ocorrencias) {
                throw new IllegalStateException(metodo + " devolveu contagens diferentes entre amostras");
            }
            ocorrencias = r.ocorrencias;
            tempos[i] = r.tempoMs;
        }
        Medicao m = new Medicao(texto.nome, texto.tamanhoBytes, texto.totalPalavras(),
                metodo, threads, ocorrencias, tempos);
        System.out.printf(Locale.ROOT, "%-12s %-11s %d ocorrências, média %.3f ms%n", metodo,
                threads > 0 ? "(" + threads + " thr)" : "", ocorrencias, m.media());
        return m;
    }

    private static Medicao conferir(Medicao serial, Medicao outra) {
        if (serial.ocorrencias != outra.ocorrencias) {
            throw new IllegalStateException("Contagem divergente em " + outra.texto + ": "
                    + outra.metodo + "=" + outra.ocorrencias + ", SerialCPU=" + serial.ocorrencias);
        }
        return outra;
    }

    private static void gravarCsv(Path saida, List<Medicao> medicoes, Ambiente amb) throws IOException {
        try (PrintWriter w = csv(saida.resolve("amostras.csv"))) {
            w.println("texto,bytes,palavras,palavra_buscada,metodo,threads,amostra,ocorrencias,tempo_ms");
            for (Medicao m : medicoes) {
                for (int i = 0; i < m.tempos.length; i++) {
                    w.printf(Locale.ROOT, "%s,%d,%d,%s,%s,%d,%d,%d,%.6f%n", campo(m.texto), m.tamanhoBytes,
                            m.palavras, campo(amb.palavra), m.metodo, m.threads, i + 1,
                            m.ocorrencias, m.tempos[i]);
                }
            }
        }
        try (PrintWriter w = csv(saida.resolve("resumo.csv"))) {
            w.println("texto,palavras,metodo,threads,ocorrencias,media_ms,mediana_ms,desvio_ms,"
                    + "min_ms,max_ms,speedup,eficiencia");
            for (Medicao m : medicoes) {
                double speedup = Relatorio.serialDe(medicoes, m.texto).mediana() / m.mediana();
                String eficiencia = m.metodo.equals("ParallelCPU")
                        ? String.format(Locale.ROOT, "%.4f", speedup / m.threads) : "";
                w.printf(Locale.ROOT, "%s,%d,%s,%d,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%.4f,%s%n",
                        campo(m.texto), m.palavras, m.metodo, m.threads, m.ocorrencias, m.media(),
                        m.mediana(), m.desvio(), m.minimo(), m.maximo(), speedup, eficiencia);
            }
        }
        try (PrintWriter w = csv(saida.resolve("ambiente.csv"))) {
            w.println("item,valor");
            w.println("sistema," + campo(amb.sistema));
            w.println("java," + campo(amb.java));
            w.println("nucleos_logicos," + amb.nucleos);
            w.println("dispositivo_opencl," + campo(amb.dispositivo == null ? "indisponivel" : amb.dispositivo));
            w.printf(Locale.ROOT, "inicializacao_gpu_ms,%.3f%n", amb.inicializacaoGpuMs);
        }
    }

    private static PrintWriter csv(Path p) throws IOException {
        return new PrintWriter(Files.newBufferedWriter(p, StandardCharsets.UTF_8));
    }

    private static String campo(String s) {
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }
}
