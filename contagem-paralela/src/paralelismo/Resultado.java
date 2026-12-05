package paralelismo;

import java.util.Locale;

/** Saída de um método: contagem da palavra e tempo gasto para contar. */
public final class Resultado {
    public final String metodo;
    public final int ocorrencias;
    public final double tempoMs;

    public Resultado(String metodo, int ocorrencias, double tempoMs) {
        this.metodo = metodo;
        this.ocorrencias = ocorrencias;
        this.tempoMs = tempoMs;
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s: %d ocorrências em %.3f ms", metodo, ocorrencias, tempoMs);
    }
}
