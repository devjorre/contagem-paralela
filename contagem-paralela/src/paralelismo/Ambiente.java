package paralelismo;

/** Informações da máquina e dos parâmetros usados no teste. */
public final class Ambiente {
    final String sistema = System.getProperty("os.name") + " " + System.getProperty("os.arch");
    final String java = System.getProperty("java.version");
    final int nucleos = Runtime.getRuntime().availableProcessors();
    String dispositivo;
    String erroGpu;
    double inicializacaoGpuMs;
    String palavra;
    int amostras;
}
