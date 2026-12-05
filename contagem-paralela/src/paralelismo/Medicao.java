package paralelismo;

import java.util.Arrays;

/** Todas as amostras de uma configuração (texto, método, threads) e suas estatísticas. */
public final class Medicao {
    public final String texto;
    public final long tamanhoBytes;
    public final int palavras;
    public final String metodo;
    public final int threads; // 0 quando não se aplica (GPU)
    public final int ocorrencias;
    public final double[] tempos;

    public Medicao(String texto, long tamanhoBytes, int palavras, String metodo,
                   int threads, int ocorrencias, double[] tempos) {
        this.texto = texto;
        this.tamanhoBytes = tamanhoBytes;
        this.palavras = palavras;
        this.metodo = metodo;
        this.threads = threads;
        this.ocorrencias = ocorrencias;
        this.tempos = tempos;
    }

    public double media() {
        return Arrays.stream(tempos).average().orElse(0);
    }

    public double mediana() {
        double[] v = tempos.clone();
        Arrays.sort(v);
        int m = v.length / 2;
        return v.length % 2 == 1 ? v[m] : (v[m - 1] + v[m]) / 2;
    }

    /** Desvio padrão amostral (divisor n - 1). */
    public double desvio() {
        if (tempos.length < 2) return 0;
        double media = media();
        double soma = 0;
        for (double t : tempos) soma += (t - media) * (t - media);
        return Math.sqrt(soma / (tempos.length - 1));
    }

    public double minimo() {
        return Arrays.stream(tempos).min().orElse(0);
    }

    public double maximo() {
        return Arrays.stream(tempos).max().orElse(0);
    }
}
