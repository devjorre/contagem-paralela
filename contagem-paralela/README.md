# Análise comparativa de algoritmos com uso de paralelismo

**Dupla:** _[Nome 1]_ e _[Nome 2]_

**Repositório:** _[colar aqui o link do GitHub]_

## Resumo

Este trabalho compara três formas de contar as ocorrências de uma palavra em um texto, em Java: serial na CPU (`SerialCPU`), paralela na CPU com um pool de threads (`ParallelCPU`) e paralela na GPU com OpenCL (`ParallelGPU`). Um framework de teste executa os métodos sobre textos de tamanhos e naturezas diferentes, varia o número de threads, coleta várias amostras de cada configuração, grava os dados em CSV e gera os gráficos e as tabelas deste relatório.

## Como executar

### Requisitos

1. **JDK 11 ou superior**, com `java` e `javac` no PATH.
2. **JOCL 2.0.4**: o arquivo `jocl-2.0.4.jar` **já está em `lib/`**. Não é preciso instalar nada. Ele traz as bibliotecas nativas para Windows x86_64, Linux x86_64 e macOS (x86_64 e arm64). Se for substituído, coloque o novo `.jar` em `lib/` com o mesmo nome.
3. **Driver OpenCL** (somente para a versão GPU):
   - Windows: vem com o driver de vídeo da NVIDIA, AMD ou Intel.
   - Linux: pacote do fabricante, por exemplo `nvidia-opencl-icd`, `intel-opencl-icd` ou `mesa-opencl-icd`.
   - macOS: o OpenCL vem com o sistema (marcado pela Apple como obsoleto).

Sem driver OpenCL, o programa continua funcionando: mede as versões de CPU e informa que a GPU está indisponível.

### Comandos

Execute na pasta do projeto. No Windows use `executar.bat`; no Linux ou macOS, `./executar.sh`. O script compila e executa.

| Objetivo | Comando (Windows) |
|---|---|
| Todos os testes, CSVs, gráficos e atualização deste README | `executar.bat` |
| Outra palavra e mais amostras | `executar.bat benchmark --palavra whale --amostras 20` |
| Contar em um arquivo | `executar.bat contar amostras\Dracula-165307.txt the` |
| Interface gráfica Swing (extra) | `executar.bat gui` |

O comando `contar` faz uma única execução, sem aquecimento da JVM, então seus tempos são maiores e mais instáveis que os do `benchmark`. Use o `benchmark` para comparar desempenho.

Exemplo do formato de saída:

```
SerialCPU: <n> ocorrências em <t> ms
ParallelCPU: <n> ocorrências em <t> ms
ParallelGPU: <n> ocorrências em <t> ms
```

Se o computador não tiver GPU com OpenCL mas tiver um driver OpenCL de CPU, a opção `benchmark --opencl-cpu` permite testar o kernel. Nesse caso o dispositivo real aparece na tabela de ambiente, e o resultado **não** representa desempenho de GPU.

### Estrutura

```
amostras/    textos de entrada (.txt); outros arquivos podem ser adicionados
lib/         jocl-2.0.4.jar
src/         código-fonte
resultados/  CSVs e gráficos (criada ao executar)
```

## Introdução

A contagem de uma palavra é um problema em que cada palavra pode ser comparada independentemente das outras. Isso a torna fácil de paralelizar, e adequada para estudar quando o paralelismo realmente compensa, já que o trabalho por elemento é muito pequeno.

### Métodos escolhidos

- **SerialCPU:** um único laço percorre todas as palavras e compara cada uma com a palavra buscada.
- **ParallelCPU:** as palavras são divididas em uma faixa contínua por thread. Um pool fixo (`ExecutorService`) executa as tarefas; cada uma conta em variável local, e os totais parciais são somados no final. Não há estado compartilhado durante a contagem.
- **ParallelGPU:** um kernel OpenCL é executado com um *work-item* por palavra. Quando há correspondência, o work-item incrementa um contador global com `atomic_inc`.

### Abordagem

Para a comparação ser justa, os três métodos recebem exatamente os mesmos dados e fazem a mesma comparação:

- **Palavra** é uma sequência contínua de letras ou dígitos. Pontuação, espaços, hífens e apóstrofos separam palavras (`don't` vira `don` e `t`).
- A busca **ignora maiúsculas e minúsculas** e conta **palavras inteiras** (`the` não é contado dentro de `there`). Acentos são considerados.
- O texto é convertido em um vetor de bytes (UTF-8) com todas as palavras e um vetor com a posição inicial de cada uma. Esse formato pode ser enviado diretamente à GPU.

O programa interrompe o teste se algum método devolver contagem diferente da versão serial. A contagem inclui todo o conteúdo do arquivo, inclusive o cabeçalho e a licença do Project Gutenberg.

## Metodologia

### O que é medido

O tempo é obtido com `System.nanoTime()`.

| Método | Incluído no tempo | Fora do tempo |
|---|---|---|
| SerialCPU | laço de contagem | leitura e preparação do texto |
| ParallelCPU | divisão em tarefas, execução no pool, soma | leitura, preparação, criação do pool |
| ParallelGPU | criação dos buffers, envio dos dados, execução do kernel, leitura do resultado | leitura, preparação, criação do contexto e compilação do kernel |

A inicialização da GPU acontece uma vez e é informada separadamente na tabela de ambiente. Para uma única busca isolada, ela deve ser somada ao tempo do `ParallelGPU`.

### Cargas de teste

- Os textos de `amostras/`: *Dracula* e *Moby Dick* (em inglês) e *Don Quijote* (em espanhol). Com a palavra padrão `the`, o texto em espanhol tem poucas correspondências, o que também varia a natureza da entrada.
- O maior texto repetido 4 e 16 vezes, para observar o efeito do volume.
- Um texto sintético de 200 mil palavras curtas, sorteadas de um vocabulário de 8 palavras com semente fixa, de natureza diferente da prosa (muitas correspondências).

### Configurações e amostras

- Threads do `ParallelCPU`: 1, 2, 4, 8... até o número de núcleos lógicos, o próprio número e o dobro dele. O ajuste do paralelismo é feito pelo tamanho do pool; o programa não fixa threads em núcleos específicos.
- Na GPU, a distribuição dos work-items entre as unidades de computação é decidida pelo driver.
- Cada configuração tem 15 execuções de aquecimento, descartadas (compilação JIT), e depois 10 amostras (mínimo permitido: 3).

### Análise estatística

Para cada configuração são calculados média, mediana, desvio padrão amostral, mínimo e máximo. As comparações usam a **mediana**, menos sensível a interferências do sistema operacional.

- `speedup = mediana do SerialCPU / mediana do método`
- `eficiência = speedup / número de threads` (somente ParallelCPU)

Arquivos gerados em `resultados/`:

| Arquivo | Conteúdo |
|---|---|
| `amostras.csv` | uma linha por amostra |
| `resumo.csv` | estatísticas, speedup e eficiência por configuração |
| `ambiente.csv` | máquina e dispositivo usados |

Os CSVs usam vírgula como separador e ponto como separador decimal.

## Resultados e Discussão

<!-- RESULTADOS:INICIO -->

### Ambiente de teste

| Item | Valor |
|---|---|
| Data da execução | 04/12/2026 |
| Sistema | Windows 10 amd64 |
| Java | 21.0.13 |
| Núcleos lógicos | 12 |
| Dispositivo OpenCL | NVIDIA GeForce GTX 1660 SUPER |
| Inicialização da GPU (uma vez) | 815,0 ms |
| Palavra buscada | `the` |
| Amostras por configuração | 10 |

### Medidas por texto

Tempos em milissegundos. ParallelCPU mostra a melhor configuração de threads. Speedup = mediana do SerialCPU / mediana do método.

| Texto | Palavras | Ocorrências | Método | Média | Mediana | Desvio padrão | Mín. | Máx. | Speedup |
|---|--:|--:|---|--:|--:|--:|--:|--:|--:|
| Dracula-165307.txt | 166.773 | 8.104 | SerialCPU | 0,443 | 0,440 | 0,010 | 0,434 | 0,461 | 1,00 |
| Dracula-165307.txt | 166.773 | 8.104 | ParallelCPU (24 thr) | 0,175 | 0,165 | 0,021 | 0,153 | 0,220 | 2,67 |
| Dracula-165307.txt | 166.773 | 8.104 | ParallelGPU | 0,797 | 0,800 | 0,036 | 0,740 | 0,863 | 0,55 |
| Sintetico | 200.000 | 24.941 | SerialCPU | 1,096 | 1,074 | 0,087 | 1,025 | 1,301 | 1,00 |
| Sintetico | 200.000 | 24.941 | ParallelCPU (24 thr) | 0,178 | 0,175 | 0,012 | 0,164 | 0,199 | 6,15 |
| Sintetico | 200.000 | 24.941 | ParallelGPU | 0,791 | 0,765 | 0,108 | 0,688 | 1,046 | 1,40 |
| MobyDick-217452.txt | 222.559 | 14.727 | SerialCPU | 0,606 | 0,603 | 0,007 | 0,599 | 0,620 | 1,00 |
| MobyDick-217452.txt | 222.559 | 14.727 | ParallelCPU (24 thr) | 0,142 | 0,138 | 0,015 | 0,125 | 0,168 | 4,39 |
| MobyDick-217452.txt | 222.559 | 14.727 | ParallelGPU | 0,782 | 0,759 | 0,056 | 0,729 | 0,887 | 0,79 |
| DonQuixote-388208.txt | 386.784 | 188 | SerialCPU | 0,665 | 0,662 | 0,010 | 0,660 | 0,692 | 1,00 |
| DonQuixote-388208.txt | 386.784 | 188 | ParallelCPU (12 thr) | 0,172 | 0,170 | 0,008 | 0,162 | 0,187 | 3,89 |
| DonQuixote-388208.txt | 386.784 | 188 | ParallelGPU | 1,811 | 1,780 | 0,092 | 1,678 | 1,960 | 0,37 |
| DonQuixote-388208_x4 | 1.547.136 | 752 | SerialCPU | 2,683 | 2,652 | 0,084 | 2,643 | 2,917 | 1,00 |
| DonQuixote-388208_x4 | 1.547.136 | 752 | ParallelCPU (24 thr) | 0,499 | 0,496 | 0,009 | 0,487 | 0,516 | 5,34 |
| DonQuixote-388208_x4 | 1.547.136 | 752 | ParallelGPU | 5,806 | 5,783 | 0,212 | 5,511 | 6,179 | 0,46 |
| DonQuixote-388208_x16 | 6.188.544 | 3.008 | SerialCPU | 10,666 | 10,612 | 0,097 | 10,595 | 10,848 | 1,00 |
| DonQuixote-388208_x16 | 6.188.544 | 3.008 | ParallelCPU (24 thr) | 1,788 | 1,812 | 0,206 | 1,399 | 2,013 | 5,86 |
| DonQuixote-388208_x16 | 6.188.544 | 3.008 | ParallelGPU | 23,252 | 23,341 | 0,705 | 22,173 | 24,272 | 0,45 |

### Gráficos

![Tempo por método](resultados/grafico_metodos.png)

![Speedup por número de threads](resultados/grafico_threads.png)

![Amostras no maior texto](resultados/grafico_amostras.png)

### Efeito do número de threads

Mediana do tempo em ms do ParallelCPU.

| Texto | 1 thr | 2 thr | 4 thr | 8 thr | 12 thr | 24 thr |
|---|--:|--:|--:|--:|--:|--:|
| Dracula-165307.txt | 0,503 | 0,283 | 0,199 | 0,189 | 0,170 | 0,165 |
| Sintetico | 1,033 | 0,539 | 0,288 | 0,212 | 0,219 | 0,175 |
| MobyDick-217452.txt | 0,619 | 0,335 | 0,198 | 0,156 | 0,141 | 0,138 |
| DonQuixote-388208.txt | 0,698 | 0,358 | 0,203 | 0,171 | 0,170 | 0,170 |
| DonQuixote-388208_x4 | 2,715 | 1,361 | 0,773 | 0,530 | 0,584 | 0,496 |
| DonQuixote-388208_x16 | 10,723 | 5,409 | 2,981 | 2,061 | 2,402 | 1,812 |

### Discussão

- **Dracula-165307.txt**: menor mediana com ParallelCPU. ParallelCPU (24 threads) teve speedup de 2,67; ParallelGPU, de 0,55.
- **Sintetico**: menor mediana com ParallelCPU. ParallelCPU (24 threads) teve speedup de 6,15; ParallelGPU, de 1,40.
- **MobyDick-217452.txt**: menor mediana com ParallelCPU. ParallelCPU (24 threads) teve speedup de 4,39; ParallelGPU, de 0,79.
- **DonQuixote-388208.txt**: menor mediana com ParallelCPU. ParallelCPU (12 threads) teve speedup de 3,89; ParallelGPU, de 0,37.
- **DonQuixote-388208_x4**: menor mediana com ParallelCPU. ParallelCPU (24 threads) teve speedup de 5,34; ParallelGPU, de 0,46.
- **DonQuixote-388208_x16**: menor mediana com ParallelCPU. ParallelCPU (24 threads) teve speedup de 5,86; ParallelGPU, de 0,45.

Speedup abaixo de 1 indica que o método foi mais lento que o serial. Nesse caso, a explicação provável é o custo fixo de coordenação (criar tarefas e sincronizar threads ou transferir dados para a GPU), que não é compensado quando há pouco trabalho. Diferenças menores que o desvio padrão não devem ser tratadas como significativas.

<!-- RESULTADOS:FIM -->

## Conclusão

<!-- CONCLUSAO:INICIO -->

Nas 6 cargas testadas, a menor mediana foi do SerialCPU em 0, do ParallelCPU em 6 e do ParallelGPU em 0. Na maior carga (DonQuixote-388208_x16, 6.188.544 palavras), as medianas foram 10,612 ms no SerialCPU e 1,812 ms no ParallelCPU com 24 threads, contra 23,341 ms no ParallelGPU.

Os três métodos devolveram a mesma contagem em todas as cargas, condição verificada automaticamente pelo programa. A melhor escolha depende do volume de dados: paralelizar só vale a pena quando o ganho na contagem supera o custo de coordenação ou de transferência. Esses resultados valem para o hardware e a palavra testados.

<!-- CONCLUSAO:FIM -->

## Referências

- ORACLE. *Java SE API: ExecutorService*. https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html
- KHRONOS GROUP. *OpenCL Registry (especificações)*. https://registry.khronos.org/OpenCL/
- JOCL. *Java bindings for OpenCL*. https://github.com/gpu/JOCL
- AMDAHL, G. M. Validity of the single processor approach to achieving large scale computing capabilities. *AFIPS Spring Joint Computer Conference*, 1967.
- PROJECT GUTENBERG. https://www.gutenberg.org/

## Anexos: códigos das implementações

### Texto.java

```java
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
```

### ContadorCPU.java

```java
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
```

### ContadorGPU.java

```java
package paralelismo;

import static org.jocl.CL.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jocl.CL;
import org.jocl.Pointer;
import org.jocl.Sizeof;
import org.jocl.cl_command_queue;
import org.jocl.cl_context;
import org.jocl.cl_context_properties;
import org.jocl.cl_device_id;
import org.jocl.cl_kernel;
import org.jocl.cl_mem;
import org.jocl.cl_platform_id;
import org.jocl.cl_program;

/** Método ParallelGPU, usando OpenCL por meio da biblioteca JOCL. */
public final class ContadorGPU implements AutoCloseable {

    /** Um work-item por palavra. Quem encontra a palavra incrementa o contador atômico. */
    static final String KERNEL = String.join("\n",
            "__kernel void contar(__global const uchar *dados,",
            "                     __global const int *inicio,",
            "                     __global const uchar *alvo,",
            "                     const int tamanhoAlvo,",
            "                     __global volatile int *total) {",
            "    size_t i = get_global_id(0);",
            "    int base = inicio[i];",
            "    if (inicio[i + 1] - base != tamanhoAlvo) return;",
            "    for (int j = 0; j < tamanhoAlvo; j++) {",
            "        if (dados[base + j] != alvo[j]) return;",
            "    }",
            "    atomic_inc(total);",
            "}");

    private cl_context contexto;
    private cl_command_queue fila;
    private cl_program programa;
    private cl_kernel kernel;
    private String dispositivo;

    /**
     * Prepara o dispositivo e compila o kernel (custo único, fora do tempo de contagem).
     *
     * @param aceitarCpu se verdadeiro e não houver GPU, usa qualquer dispositivo OpenCL.
     */
    public ContadorGPU(boolean aceitarCpu) {
        CL.setExceptionsEnabled(true);
        cl_device_id escolhido = escolher(CL_DEVICE_TYPE_GPU);
        if (escolhido == null && aceitarCpu) {
            escolhido = escolher(CL_DEVICE_TYPE_ALL);
        }
        if (escolhido == null) {
            throw new IllegalStateException("nenhum dispositivo OpenCL do tipo GPU foi encontrado");
        }
        dispositivo = texto(escolhido, CL_DEVICE_NAME);

        cl_platform_id[] plataforma = new cl_platform_id[1];
        clGetDeviceInfo(escolhido, CL_DEVICE_PLATFORM, Sizeof.cl_platform_id, Pointer.to(plataforma), null);
        cl_context_properties propriedades = new cl_context_properties();
        propriedades.addProperty(CL_CONTEXT_PLATFORM, plataforma[0]);

        try {
            contexto = clCreateContext(propriedades, 1, new cl_device_id[]{escolhido}, null, null, null);
            // clCreateCommandQueue é compatível também com dispositivos OpenCL 1.2.
            fila = clCreateCommandQueue(contexto, escolhido, 0, null);
            programa = clCreateProgramWithSource(contexto, 1, new String[]{KERNEL}, null, null);
            clBuildProgram(programa, 0, null, null, null, null);
            kernel = clCreateKernel(programa, "contar", null);
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    public String dispositivo() {
        return dispositivo;
    }

    /** ParallelGPU a partir de um arquivo. */
    public static Resultado parallelGPU(Path arquivo, String palavra) throws IOException {
        try (ContadorGPU gpu = new ContadorGPU(false)) {
            return gpu.contar(Texto.carregar(arquivo), Texto.prepararPalavra(palavra));
        }
    }

    /** O tempo inclui enviar os dados à GPU, executar o kernel e ler o resultado. */
    public Resultado contar(Texto texto, byte[] alvo) {
        long t0 = System.nanoTime();
        int[] total = {0};
        if (texto.totalPalavras() > 0) {
            List<cl_mem> buffers = new ArrayList<>();
            try {
                cl_mem dados = entrada(buffers, Pointer.to(texto.dados), texto.dados.length);
                cl_mem inicio = entrada(buffers, Pointer.to(texto.inicio),
                        (long) Sizeof.cl_int * texto.inicio.length);
                cl_mem palavra = entrada(buffers, Pointer.to(alvo), alvo.length);
                cl_mem saida = clCreateBuffer(contexto, CL_MEM_READ_WRITE | CL_MEM_COPY_HOST_PTR,
                        Sizeof.cl_int, Pointer.to(total), null);
                buffers.add(saida);

                clSetKernelArg(kernel, 0, Sizeof.cl_mem, Pointer.to(dados));
                clSetKernelArg(kernel, 1, Sizeof.cl_mem, Pointer.to(inicio));
                clSetKernelArg(kernel, 2, Sizeof.cl_mem, Pointer.to(palavra));
                clSetKernelArg(kernel, 3, Sizeof.cl_int, Pointer.to(new int[]{alvo.length}));
                clSetKernelArg(kernel, 4, Sizeof.cl_mem, Pointer.to(saida));

                clEnqueueNDRangeKernel(fila, kernel, 1, null,
                        new long[]{texto.totalPalavras()}, null, 0, null, null);
                clEnqueueReadBuffer(fila, saida, CL_TRUE, 0, Sizeof.cl_int,
                        Pointer.to(total), 0, null, null);
            } finally {
                buffers.forEach(CL::clReleaseMemObject);
            }
        }
        long t1 = System.nanoTime();
        return new Resultado("ParallelGPU", total[0], (t1 - t0) / 1e6);
    }

    private cl_mem entrada(List<cl_mem> buffers, Pointer origem, long bytes) {
        cl_mem m = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR, bytes, origem, null);
        buffers.add(m);
        return m;
    }

    private static cl_device_id escolher(long tipo) {
        int[] n = new int[1];
        clGetPlatformIDs(0, null, n);
        cl_platform_id[] plataformas = new cl_platform_id[n[0]];
        if (n[0] == 0) {
            return null;
        }
        clGetPlatformIDs(plataformas.length, plataformas, null);

        cl_device_id melhor = null;
        long melhorPontos = -1;
        for (cl_platform_id plataforma : plataformas) {
            cl_device_id[] lista;
            try {
                int[] q = new int[1];
                clGetDeviceIDs(plataforma, tipo, 0, null, q);
                if (q[0] == 0) {
                    continue;
                }
                lista = new cl_device_id[q[0]];
                clGetDeviceIDs(plataforma, tipo, lista.length, lista, null);
            } catch (org.jocl.CLException e) {
                continue; // plataforma sem dispositivo deste tipo
            }
            for (cl_device_id d : lista) {
                // Prefere a GPU com mais unidades de computação (em geral, a dedicada).
                int[] unidades = new int[1];
                clGetDeviceInfo(d, CL_DEVICE_MAX_COMPUTE_UNITS, Sizeof.cl_uint, Pointer.to(unidades), null);
                if (unidades[0] > melhorPontos) {
                    melhorPontos = unidades[0];
                    melhor = d;
                }
            }
        }
        return melhor;
    }

    private static String texto(cl_device_id d, int parametro) {
        long[] tamanho = new long[1];
        clGetDeviceInfo(d, parametro, 0, null, tamanho);
        byte[] b = new byte[(int) tamanho[0]];
        clGetDeviceInfo(d, parametro, b.length, Pointer.to(b), null);
        return new String(b, StandardCharsets.UTF_8).replace("\0", "").trim();
    }

    @Override
    public void close() {
        if (kernel != null) clReleaseKernel(kernel);
        if (programa != null) clReleaseProgram(programa);
        if (fila != null) clReleaseCommandQueue(fila);
        if (contexto != null) clReleaseContext(contexto);
        kernel = null;
        programa = null;
        fila = null;
        contexto = null;
    }
}
```

### Resultado.java

```java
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
```

### Benchmark.java

```java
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
```

### Medicao.java

```java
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
```

### Ambiente.java

```java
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
```

### Relatorio.java

```java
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
```

### Graficos.java

```java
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
```

### Interface.java

```java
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
```

### Main.java

```java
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
```

## Link do projeto no GitHub

_[colar aqui o link do repositório]_
