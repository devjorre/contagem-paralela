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
