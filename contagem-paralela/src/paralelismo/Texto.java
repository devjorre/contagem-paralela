package paralelismo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;

/**
 * Texto já separado em palavras, na mesma representação para os três métodos:
 * todas as palavras (minúsculas, UTF-8) concatenadas em {@code dados};
 * a palavra i ocupa o intervalo [inicio[i], inicio[i + 1]).
 *
 * Palavra = sequência contínua de letras ou dígitos. Pontuação, espaços,
 * hífens e apóstrofos separam palavras.
 */
public final class Texto {
    public final String nome;
    public final long tamanhoBytes;
    public final byte[] dados;
    public final int[] inicio;

    private Texto(String nome, long tamanhoBytes, byte[] dados, int[] inicio) {
        this.nome = nome;
        this.tamanhoBytes = tamanhoBytes;
        this.dados = dados;
        this.inicio = inicio;
    }

    public int totalPalavras() {
        return inicio.length - 1;
    }

    public static Texto carregar(Path arquivo) throws IOException {
        byte[] bruto = Files.readAllBytes(arquivo);
        // new String substitui bytes inválidos em vez de lançar exceção.
        String conteudo = new String(bruto, StandardCharsets.UTF_8);
        return deString(arquivo.getFileName().toString(), conteudo, bruto.length);
    }

    public static Texto deString(String nome, String conteudo, long tamanhoBytes) {
        String s = normalizar(conteudo);
        StringBuilder palavras = new StringBuilder(s.length());
        byte[] dados = new byte[Math.max(16, s.length())];
        int[] inicio = new int[1024];
        int usados = 0;
        int total = 0;

        int i = 0;
        while (i <= s.length()) {
            int c = i < s.length() ? s.codePointAt(i) : ' ';
            if (Character.isLetterOrDigit(c)) {
                palavras.appendCodePoint(c);
            } else if (palavras.length() > 0) {
                byte[] p = palavras.toString().getBytes(StandardCharsets.UTF_8);
                if (usados + p.length > dados.length) {
                    dados = Arrays.copyOf(dados, Math.max(dados.length * 2, usados + p.length));
                }
                if (total + 2 > inicio.length) {
                    inicio = Arrays.copyOf(inicio, inicio.length * 2);
                }
                System.arraycopy(p, 0, dados, usados, p.length);
                usados += p.length;
                inicio[++total] = usados;
                palavras.setLength(0);
            }
            i += Character.charCount(c);
        }
        return new Texto(nome, tamanhoBytes,
                Arrays.copyOf(dados, usados), Arrays.copyOf(inicio, total + 1));
    }

    /** Cria uma carga maior repetindo o mesmo texto. */
    public Texto repetir(int vezes) {
        int n = totalPalavras();
        byte[] d = new byte[Math.multiplyExact(dados.length, vezes)];
        int[] ini = new int[Math.multiplyExact(n, vezes) + 1];
        for (int r = 0; r < vezes; r++) {
            System.arraycopy(dados, 0, d, r * dados.length, dados.length);
            for (int i = 1; i <= n; i++) {
                ini[r * n + i] = r * dados.length + inicio[i];
            }
        }
        return new Texto(nome.replaceFirst("\\.txt$", "") + "_x" + vezes, tamanhoBytes * vezes, d, ini);
    }

    /** Converte a palavra procurada para o mesmo formato das palavras do texto. */
    public static byte[] prepararPalavra(String palavra) {
        String p = normalizar(palavra.trim());
        if (p.isEmpty() || !p.codePoints().allMatch(Character::isLetterOrDigit)) {
            throw new IllegalArgumentException(
                    "Informe uma única palavra, só com letras ou dígitos: \"" + palavra + "\"");
        }
        return p.getBytes(StandardCharsets.UTF_8);
    }

    private static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }
}
