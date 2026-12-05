package paralelismo;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

/** Interface gráfica (extra): escolhe arquivo e palavra, executa os três métodos e mostra o gráfico. */
public final class Interface {
    private Path arquivo;

    public static void abrir() {
        SwingUtilities.invokeLater(() -> new Interface().montar());
    }

    private void montar() {
        JFrame janela = new JFrame("Contagem de palavras: Serial x CPU paralela x GPU");
        JButton escolher = new JButton("Escolher arquivo...");
        JLabel nome = new JLabel("(nenhum arquivo)");
        JTextField palavra = new JTextField("the", 12);
        int nucleos = Runtime.getRuntime().availableProcessors();
        JSpinner threads = new JSpinner(new SpinnerNumberModel(nucleos, 1, 256, 1));
        JButton executar = new JButton("Contar");
        executar.setEnabled(false);

        JTextArea saida = new JTextArea();
        saida.setEditable(false);
        saida.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        JLabel grafico = new JLabel();
        JTabbedPane abas = new JTabbedPane();
        abas.addTab("Resultados", new JScrollPane(saida));
        abas.addTab("Gráfico", new JScrollPane(grafico));

        escolher.addActionListener(e -> {
            JFileChooser seletor = new JFileChooser(new File("amostras"));
            if (seletor.showOpenDialog(janela) == JFileChooser.APPROVE_OPTION) {
                arquivo = seletor.getSelectedFile().toPath();
                nome.setText(arquivo.getFileName().toString());
                executar.setEnabled(true);
            }
        });

        executar.addActionListener(e -> {
            executar.setEnabled(false);
            Path escolhido = arquivo;
            String procurada = palavra.getText();
            int n = (Integer) threads.getValue();
            new SwingWorker<List<Medicao>, String>() {
                @Override
                protected List<Medicao> doInBackground() throws Exception {
                    Texto texto = Texto.carregar(escolhido);
                    byte[] alvo = Texto.prepararPalavra(procurada);
                    publish("\n" + texto.nome + " - palavra \"" + procurada + "\"");
                    List<Medicao> ms = new ArrayList<>();
                    java.util.concurrent.ExecutorService pool =
                            java.util.concurrent.Executors.newFixedThreadPool(n);
                    try {
                        double[] serial = new double[3];
                        double[] paralelo = new double[3];
                        int a = 0, b = 0;
                        for (int i = 0; i < 3; i++) {
                            Resultado s = ContadorCPU.serialCPU(texto, alvo);
                            Resultado p = ContadorCPU.parallelCPU(texto, alvo, pool, n);
                            publish(s.toString(), p.toString());
                            serial[i] = s.tempoMs;
                            paralelo[i] = p.tempoMs;
                            a = s.ocorrencias;
                            b = p.ocorrencias;
                        }
                        ms.add(medicao(texto, "SerialCPU", 1, a, serial));
                        ms.add(medicao(texto, "ParallelCPU", n, b, paralelo));
                    } finally {
                        pool.shutdown();
                    }
                    try (ContadorGPU gpu = new ContadorGPU(false)) {
                        double[] tempos = new double[3];
                        int c = 0;
                        for (int i = 0; i < 3; i++) {
                            Resultado r = gpu.contar(texto, alvo);
                            publish(r.toString());
                            tempos[i] = r.tempoMs;
                            c = r.ocorrencias;
                        }
                        ms.add(medicao(texto, "ParallelGPU", 0, c, tempos));
                    } catch (Throwable erro) {
                        publish("ParallelGPU: indisponível (" + erro.getMessage() + ")");
                    }
                    return ms;
                }

                @Override
                protected void process(List<String> linhas) {
                    linhas.forEach(l -> saida.append(l + "\n"));
                }

                @Override
                protected void done() {
                    executar.setEnabled(true);
                    try {
                        grafico.setIcon(new ImageIcon(Graficos.comparacao(get())));
                    } catch (Exception erro) {
                        Throwable causa = erro.getCause() == null ? erro : erro.getCause();
                        saida.append("Erro: " + causa.getMessage() + "\n");
                    }
                }
            }.execute();
        });

        JPanel topo = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topo.add(escolher);
        topo.add(nome);
        topo.add(new JLabel("  Palavra:"));
        topo.add(palavra);
        topo.add(new JLabel("Threads:"));
        topo.add(threads);
        topo.add(executar);
        janela.add(topo, BorderLayout.NORTH);
        janela.add(abas, BorderLayout.CENTER);
        janela.setSize(1250, 750);
        janela.setLocationRelativeTo(null);
        janela.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        janela.setVisible(true);
    }

    private static Medicao medicao(Texto t, String metodo, int threads, int ocorrencias, double[] tempos) {
        return new Medicao(t.nome, t.tamanhoBytes, t.totalPalavras(), metodo, threads, ocorrencias, tempos);
    }
}
