package paralelismo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import javax.imageio.ImageIO;

/** Gráficos desenhados com Java2D, sem bibliotecas externas. */
public final class Graficos {
    private static final Color[] CORES = {
            new Color(0x2a78d6), new Color(0xeb6834), new Color(0x1baf7a), new Color(0xeda100),
            new Color(0x4a3aa7), new Color(0xe34948), new Color(0x008300), new Color(0xe87ba4)};
    private static final int L = 1200, A = 640, ESQ = 90, DIR = 30, TOPO = 90, BASE = 110;

    private Graficos() {
    }

    public static void gerar(Path pasta, List<Medicao> medicoes) throws IOException {
        salvar(comparacao(medicoes), pasta.resolve("grafico_metodos.png"));
        salvar(porThreads(medicoes), pasta.resolve("grafico_threads.png"));
        salvar(amostrasMaiorTexto(medicoes), pasta.resolve("grafico_amostras.png"));
    }

    private static void salvar(BufferedImage img, Path p) throws IOException {
        ImageIO.write(img, "png", p.toFile());
    }

    /** Melhor ParallelCPU (menor mediana) de um texto. */
    static Medicao melhorCpu(List<Medicao> ms, String texto) {
        return ms.stream().filter(m -> m.texto.equals(texto) && m.metodo.equals("ParallelCPU"))
                .min((a, b) -> Double.compare(a.mediana(), b.mediana())).orElse(null);
    }

    static Medicao buscar(List<Medicao> ms, String texto, String metodo) {
        return ms.stream().filter(m -> m.texto.equals(texto) && m.metodo.equals(metodo))
                .findFirst().orElse(null);
    }

    static List<String> textos(List<Medicao> ms) {
        List<String> r = new ArrayList<>();
        for (Medicao m : ms) if (!r.contains(m.texto)) r.add(m.texto);
        return r;
    }

    /** Barras agrupadas: mediana de cada método em cada texto, em escala logarítmica. */
    static BufferedImage comparacao(List<Medicao> ms) {
        List<String> textos = textos(ms);
        String[] nomes = {"SerialCPU", "ParallelCPU (melhor)", "ParallelGPU"};
        double[][] v = new double[textos.size()][3];
        double min = Double.MAX_VALUE, max = 0;
        for (int i = 0; i < textos.size(); i++) {
            Medicao[] m = {buscar(ms, textos.get(i), "SerialCPU"), melhorCpu(ms, textos.get(i)),
                    buscar(ms, textos.get(i), "ParallelGPU")};
            for (int s = 0; s < 3; s++) {
                v[i][s] = m[s] == null ? Double.NaN : Math.max(m[s].mediana(), 1e-4);
                if (m[s] != null) {
                    min = Math.min(min, v[i][s]);
                    max = Math.max(max, v[i][s]);
                }
            }
        }
        double baixo = Math.floor(Math.log10(min));
        double alto = Math.ceil(Math.log10(max) + 0.05);
        if (alto <= baixo) alto = baixo + 1;

        BufferedImage img = new BufferedImage(L, A, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = preparar(img, "Tempo de contagem por método (mediana, ms, escala logarítmica)");
        for (double e = baixo; e <= alto; e++) {
            int y = (int) (A - BASE - (e - baixo) / (alto - baixo) * (A - BASE - TOPO));
            grade(g, y, numero(Math.pow(10, e)));
        }
        double grupo = (double) (L - ESQ - DIR) / textos.size();
        int barra = (int) Math.min(40, grupo / 4);
        for (int i = 0; i < textos.size(); i++) {
            int x0 = (int) (ESQ + i * grupo + (grupo - 3 * barra) / 2);
            for (int s = 0; s < 3; s++) {
                if (Double.isNaN(v[i][s])) continue;
                int h = (int) ((Math.log10(v[i][s]) - baixo) / (alto - baixo) * (A - BASE - TOPO));
                g.setColor(CORES[s]);
                g.fillRect(x0 + s * barra, A - BASE - h, barra - 2, h);
                g.setColor(Color.DARK_GRAY);
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
                centro(g, numero(v[i][s]), x0 + s * barra + barra / 2, A - BASE - h - 4 - (s % 2) * 11);
            }
            rotuloTexto(g, textos.get(i), (int) (ESQ + (i + 0.5) * grupo), i);
        }
        boolean temGpu = ms.stream().anyMatch(m -> m.metodo.equals("ParallelGPU"));
        legenda(g, temGpu ? nomes : new String[]{nomes[0], nomes[1]});
        g.dispose();
        return img;
    }

    /** Linhas: ganho (speedup) do ParallelCPU conforme o número de threads. */
    static BufferedImage porThreads(List<Medicao> ms) {
        List<String> textos = textos(ms);
        TreeSet<Integer> threads = new TreeSet<>();
        Map<String, double[]> series = new LinkedHashMap<>();
        for (Medicao m : ms) if (m.metodo.equals("ParallelCPU")) threads.add(m.threads);
        List<Integer> eixo = new ArrayList<>(threads);
        // No máximo 8 linhas (uma cor para cada): mantém os maiores textos.
        for (String t : textos.subList(Math.max(0, textos.size() - CORES.length), textos.size())) {
            double serial = buscar(ms, t, "SerialCPU").mediana();
            double[] s = new double[eixo.size()];
            for (Medicao m : ms) {
                if (m.texto.equals(t) && m.metodo.equals("ParallelCPU")) {
                    s[eixo.indexOf(m.threads)] = serial / m.mediana();
                }
            }
            series.put(t, s);
        }
        String[] rotulos = eixo.stream().map(i -> i + (i == 1 ? " thread" : " threads")).toArray(String[]::new);
        return linhas("Speedup do ParallelCPU em relação ao SerialCPU (1,0 = mesmo tempo)",
                rotulos, series, 1.0);
    }

    /** Cada amostra individual no maior texto. */
    static BufferedImage amostrasMaiorTexto(List<Medicao> ms) {
        List<String> textos = textos(ms);
        String maior = textos.get(textos.size() - 1);
        Map<String, double[]> series = new LinkedHashMap<>();
        Medicao[] escolhidas = {buscar(ms, maior, "SerialCPU"), melhorCpu(ms, maior),
                buscar(ms, maior, "ParallelGPU")};
        for (Medicao m : escolhidas) {
            if (m != null) series.put(m.metodo, m.tempos);
        }
        String[] rotulos = new String[escolhidas[0].tempos.length];
        for (int i = 0; i < rotulos.length; i++) rotulos[i] = "amostra " + (i + 1);
        return linhas("Tempo de cada amostra em " + maior + " (ms)", rotulos, series, Double.NaN);
    }

    private static BufferedImage linhas(String titulo, String[] rotulos,
                                        Map<String, double[]> series, double referencia) {
        double max = Double.isNaN(referencia) ? 0 : referencia;
        for (double[] s : series.values()) for (double v : s) max = Math.max(max, v);
        max = max <= 0 ? 1 : max * 1.15;

        BufferedImage img = new BufferedImage(L, A, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = preparar(img, titulo);
        for (int i = 0; i <= 5; i++) {
            grade(g, A - BASE - i * (A - BASE - TOPO) / 5, numero(max * i / 5));
        }
        double passo = (double) (L - ESQ - DIR) / rotulos.length;
        if (!Double.isNaN(referencia)) {
            int y = (int) (A - BASE - referencia / max * (A - BASE - TOPO));
            g.setColor(Color.GRAY);
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10,
                    new float[]{6, 6}, 0));
            g.drawLine(ESQ, y, L - DIR, y);
        }
        int s = 0;
        for (double[] valores : series.values()) {
            g.setColor(CORES[s++]);
            g.setStroke(new BasicStroke(2.5f));
            int xa = 0, ya = 0;
            for (int i = 0; i < valores.length; i++) {
                int x = (int) (ESQ + (i + 0.5) * passo);
                int y = (int) (A - BASE - valores[i] / max * (A - BASE - TOPO));
                if (i > 0) g.drawLine(xa, ya, x, y);
                g.fillOval(x - 5, y - 5, 10, 10);
                xa = x;
                ya = y;
            }
        }
        for (int i = 0; i < rotulos.length; i++) {
            g.setColor(Color.DARK_GRAY);
            g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, rotulos.length > 12 ? 9 : 13));
            centro(g, rotulos[i], (int) (ESQ + (i + 0.5) * passo), A - BASE + 22);
        }
        legenda(g, series.keySet().toArray(new String[0]));
        g.dispose();
        return img;
    }

    private static Graphics2D preparar(BufferedImage img, String titulo) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, L, A);
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        g.drawString(titulo, ESQ, 36);
        return g;
    }

    private static void grade(Graphics2D g, int y, String rotulo) {
        g.setStroke(new BasicStroke(1));
        g.setColor(new Color(0xdddddd));
        g.drawLine(ESQ, y, L - DIR, y);
        g.setColor(Color.DARK_GRAY);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        g.drawString(rotulo, ESQ - 8 - g.getFontMetrics().stringWidth(rotulo), y + 4);
    }

    private static void rotuloTexto(Graphics2D g, String nome, int x, int indice) {
        g.setColor(Color.DARK_GRAY);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        centro(g, nome.replace(".txt", ""), x, A - BASE + 18 + (indice % 2) * 18);
    }

    private static void legenda(Graphics2D g, String[] nomes) {
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        int x = ESQ, y = A - 40;
        for (int i = 0; i < nomes.length; i++) {
            String nome = nomes[i].replace(".txt", "");
            int largura = 24 + g.getFontMetrics().stringWidth(nome) + 20;
            if (x + largura > L - DIR) {
                x = ESQ;
                y += 20;
            }
            g.setColor(CORES[i]);
            g.fillRect(x, y - 11, 14, 14);
            g.setColor(Color.DARK_GRAY);
            g.drawString(nome, x + 20, y + 1);
            x += largura;
        }
    }

    private static void centro(Graphics2D g, String s, int x, int y) {
        g.drawString(s, x - g.getFontMetrics().stringWidth(s) / 2, y);
    }

    private static String numero(double v) {
        String f = v >= 100 ? "%.0f" : v >= 10 ? "%.1f" : v >= 0.1 || v == 0 ? "%.2f" : "%.3f";
        return String.format(Locale.forLanguageTag("pt-BR"), f, v);
    }
}
