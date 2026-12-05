package paralelismo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Preenche as partes do README que dependem das medições. Todas as frases de
 * análise são derivadas dos números medidos na execução.
 */
public final class Relatorio {
    private static final Locale BR = Locale.forLanguageTag("pt-BR");

    private Relatorio() {
    }

    static Medicao serialDe(List<Medicao> ms, String texto) {
        return Graficos.buscar(ms, texto, "SerialCPU");
    }

    static void atualizar(Path readme, List<Medicao> ms, Ambiente amb) throws IOException {
        String s = new String(Files.readAllBytes(readme), StandardCharsets.UTF_8);
        s = substituir(s, "RESULTADOS", resultados(ms, amb));
        s = substituir(s, "CONCLUSAO", conclusao(ms, amb));
        Files.write(readme, s.getBytes(StandardCharsets.UTF_8));
    }

    private static String substituir(String s, String nome, String conteudo) {
        String abre = "<!-- " + nome + ":INICIO -->";
        String fecha = "<!-- " + nome + ":FIM -->";
        int i = s.indexOf(abre);
        int f = s.indexOf(fecha);
        if (i < 0 || f < i) return s;
        return s.substring(0, i + abre.length()) + "\n\n" + conteudo + "\n" + s.substring(f);
    }

    private static String resultados(List<Medicao> ms, Ambiente amb) {
        StringBuilder r = new StringBuilder();
        r.append("### Ambiente de teste\n\n");
        r.append("| Item | Valor |\n|---|---|\n");
        r.append("| Data da execução | ").append(LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))).append(" |\n");
        r.append("| Sistema | ").append(amb.sistema).append(" |\n");
        r.append("| Java | ").append(amb.java).append(" |\n");
        r.append("| Núcleos lógicos | ").append(amb.nucleos).append(" |\n");
        r.append("| Dispositivo OpenCL | ").append(amb.dispositivo == null ? "não disponível" : amb.dispositivo).append(" |\n");
        if (amb.dispositivo != null) {
            r.append(f("| Inicialização da GPU (uma vez) | %.1f ms |\n", amb.inicializacaoGpuMs));
        }
        r.append("| Palavra buscada | `").append(amb.palavra).append("` |\n");
        r.append("| Amostras por configuração | ").append(amb.amostras).append(" |\n\n");
        if (amb.dispositivo == null) {
            r.append("> **Atenção:** a versão GPU não foi medida nesta execução (")
                    .append(amb.erroGpu).append(").\n\n");
        }

        r.append("### Medidas por texto\n\nTempos em milissegundos. ParallelCPU mostra a melhor "
                + "configuração de threads. Speedup = mediana do SerialCPU / mediana do método.\n\n");
        r.append("| Texto | Palavras | Ocorrências | Método | Média | Mediana | Desvio padrão | Mín. | Máx. | Speedup |\n");
        r.append("|---|--:|--:|---|--:|--:|--:|--:|--:|--:|\n");
        for (String t : Graficos.textos(ms)) {
            Medicao serial = serialDe(ms, t);
            for (Medicao m : new Medicao[]{serial, Graficos.melhorCpu(ms, t), Graficos.buscar(ms, t, "ParallelGPU")}) {
                if (m == null) continue;
                String nome = m.metodo.equals("ParallelCPU") ? "ParallelCPU (" + m.threads + " thr)" : m.metodo;
                r.append(f("| %s | %,d | %,d | %s | %.3f | %.3f | %.3f | %.3f | %.3f | %.2f |\n",
                        t, m.palavras, m.ocorrencias, nome, m.media(), m.mediana(), m.desvio(),
                        m.minimo(), m.maximo(), serial.mediana() / m.mediana()));
            }
        }

        r.append("\n### Gráficos\n\n");
        r.append("![Tempo por método](resultados/grafico_metodos.png)\n\n");
        r.append("![Speedup por número de threads](resultados/grafico_threads.png)\n\n");
        r.append("![Amostras no maior texto](resultados/grafico_amostras.png)\n\n");

        r.append("### Efeito do número de threads\n\nMediana do tempo em ms do ParallelCPU.\n\n| Texto |");
        List<Medicao> primeiro = ms.stream().filter(m -> m.metodo.equals("ParallelCPU")
                && m.texto.equals(ms.get(0).texto)).collect(java.util.stream.Collectors.toList());
        for (Medicao m : primeiro) r.append(" ").append(m.threads).append(" thr |");
        r.append("\n|---|").append("--:|".repeat(primeiro.size())).append("\n");
        for (String t : Graficos.textos(ms)) {
            r.append("| ").append(t).append(" |");
            for (Medicao m : ms) {
                if (m.texto.equals(t) && m.metodo.equals("ParallelCPU")) r.append(f(" %.3f |", m.mediana()));
            }
            r.append("\n");
        }

        r.append("\n### Discussão\n\n");
        for (String t : Graficos.textos(ms)) {
            Medicao serial = serialDe(ms, t);
            Medicao cpu = Graficos.melhorCpu(ms, t);
            Medicao gpu = Graficos.buscar(ms, t, "ParallelGPU");
            Medicao vencedor = vencedor(serial, cpu, gpu);
            r.append("- **").append(t).append("**: menor mediana com ").append(vencedor.metodo);
            r.append(f(". ParallelCPU (%d threads) teve speedup de %.2f", cpu.threads,
                    serial.mediana() / cpu.mediana()));
            if (gpu != null) r.append(f("; ParallelGPU, de %.2f", serial.mediana() / gpu.mediana()));
            r.append(".\n");
        }
        r.append("\nSpeedup abaixo de 1 indica que o método foi mais lento que o serial. Nesse caso, a "
                + "explicação provável é o custo fixo de coordenação (criar tarefas e sincronizar threads "
                + "ou transferir dados para a GPU), que não é compensado quando há pouco trabalho. "
                + "Diferenças menores que o desvio padrão não devem ser tratadas como significativas.\n");
        return r.toString();
    }

    private static Medicao vencedor(Medicao... ms) {
        Medicao v = ms[0];
        for (Medicao m : ms) if (m != null && m.mediana() < v.mediana()) v = m;
        return v;
    }

    private static String conclusao(List<Medicao> ms, Ambiente amb) {
        List<String> textos = Graficos.textos(ms);
        int serial = 0, cpu = 0, gpu = 0;
        for (String t : textos) {
            String v = vencedor(serialDe(ms, t), Graficos.melhorCpu(ms, t),
                    Graficos.buscar(ms, t, "ParallelGPU")).metodo;
            if (v.equals("SerialCPU")) serial++;
            else if (v.equals("ParallelCPU")) cpu++;
            else gpu++;
        }
        String maior = textos.get(textos.size() - 1);
        Medicao s = serialDe(ms, maior);
        Medicao c = Graficos.melhorCpu(ms, maior);
        Medicao g = Graficos.buscar(ms, maior, "ParallelGPU");

        StringBuilder r = new StringBuilder();
        r.append(f("Nas %d cargas testadas, a menor mediana foi do SerialCPU em %d, do ParallelCPU em %d "
                + "e do ParallelGPU em %d. ", textos.size(), serial, cpu, gpu));
        r.append(f("Na maior carga (%s, %,d palavras), as medianas foram %.3f ms no SerialCPU e %.3f ms no "
                + "ParallelCPU com %d threads", maior, s.palavras, s.mediana(), c.mediana(), c.threads));
        if (g != null) r.append(f(", contra %.3f ms no ParallelGPU", g.mediana()));
        r.append(".\n\n");
        r.append((g == null ? "Os métodos de CPU" : "Os três métodos") + " devolveram a mesma contagem em todas as cargas, "
                + "condição verificada automaticamente pelo programa. A melhor escolha depende do volume de dados: paralelizar "
                + "só vale a pena quando o ganho na contagem supera o custo de coordenação ou de transferência. ");
        if (g == null) {
            r.append("A GPU não foi medida nesta execução; portanto, nada se conclui sobre ela.\n");
        } else {
            r.append("Esses resultados valem para o hardware e a palavra testados.\n");
        }
        return r.toString();
    }

    private static String f(String formato, Object... args) {
        return String.format(BR, formato, args);
    }
}
