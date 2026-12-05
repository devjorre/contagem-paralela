package paralelismo;

import java.nio.file.Path;
import java.nio.file.Paths;

/** Ponto de entrada. Veja o README para os comandos. */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        try {
            String comando = args.length > 0 ? args[0] : "benchmark";
            switch (comando) {
                case "benchmark": {
                    boolean aceitarCpu = false;
                    String palavra = "the";
                    int amostras = 10;
                    for (int i = 1; i < args.length; i++) {
                        if (args[i].equals("--palavra") && i + 1 < args.length) palavra = args[++i];
                        else if (args[i].equals("--amostras") && i + 1 < args.length) amostras = Integer.parseInt(args[++i]);
                        else if (args[i].equals("--opencl-cpu")) aceitarCpu = true;
                        else throw new IllegalArgumentException("Opção desconhecida: " + args[i]);
                    }
                    Benchmark.rodar(Paths.get("amostras"), Paths.get("resultados"), palavra, amostras,
                            aceitarCpu, Paths.get("README.md"));
                    break;
                }
                case "contar":
                    if (args.length != 3) {
                        throw new IllegalArgumentException("Uso: contar <arquivo.txt> <palavra>");
                    }
                    contar(Paths.get(args[1]), args[2]);
                    break;
                case "gui":
                    Interface.abrir();
                    break;
                default:
                    throw new IllegalArgumentException("Comandos: benchmark | contar <arquivo> <palavra> | gui");
            }
        } catch (java.nio.file.NoSuchFileException e) {
            System.err.println("Erro: arquivo ou pasta não encontrado: " + e.getFile());
            System.exit(1);
        } catch (Exception e) {
            System.err.println("Erro: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void contar(Path arquivo, String palavra) throws Exception {
        System.out.println(ContadorCPU.serialCPU(arquivo, palavra));
        System.out.println(ContadorCPU.parallelCPU(arquivo, palavra,
                Runtime.getRuntime().availableProcessors()));
        try {
            System.out.println(ContadorGPU.parallelGPU(arquivo, palavra));
        } catch (Throwable e) {
            System.out.println("ParallelGPU: indisponível (" + e.getMessage() + ")");
        }
    }
}
