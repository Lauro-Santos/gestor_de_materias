package gestormaterias.interrupcao;

import gestormaterias.aplicacao.portas.UnidadeDeTrabalho;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Pontos em que o processo de teste pode ser derrubado (AC13): antes e depois de cada chamada às
 * portas que mexem em arquivos e PDFs, e em cada transação, logo antes e logo depois do commit.
 *
 * <p>Ao chegar ao ponto escolhido, o processo termina com {@link Runtime#halt(int)}: nenhum
 * {@code catch}, {@code finally} ou gancho de encerramento roda, como numa queda de energia ou
 * num encerramento forçado pelo sistema operacional. O que já foi gravado no disco fica; o resto
 * se perde.
 */
final class PontosDeInterrupcao {
    /** Código de saída do processo derrubado de propósito. */
    static final int SAIDA_INTERROMPIDA = 77;

    private final int alvo;
    private final String nomeDoAlvo;
    private final List<String> passados = new ArrayList<>();
    private boolean armado;
    private int transacoes;

    /** @param alvo número do ponto em que o processo cai (1 = o primeiro); 0 = nunca cai */
    PontosDeInterrupcao(int alvo) {
        this.alvo = alvo;
        this.nomeDoAlvo = null;
    }

    /** Cai na primeira vez que passar pelo ponto com este nome. */
    PontosDeInterrupcao(String nomeDoAlvo) {
        this.alvo = -1;
        this.nomeDoAlvo = nomeDoAlvo;
    }

    /** A contagem começa aqui: a preparação (entrar, ler o rascunho) não é interrompida. */
    void armar() {
        armado = true;
    }

    List<String> passados() {
        return List.copyOf(passados);
    }

    synchronized void ponto(String nome) {
        if (!armado) {
            return;
        }
        passados.add(nome);
        if (passados.size() == alvo || nome.equals(nomeDoAlvo)) {
            System.out.println("PARADA\t" + passados.size() + "\t" + nome);
            System.out.flush();
            Runtime.getRuntime().halt(SAIDA_INTERROMPIDA);
        }
    }

    /** Porta com um ponto antes e outro depois de cada chamada. */
    <T> T envolver(Class<T> porta, T alvoReal) {
        String nome = porta.getSimpleName();
        Object p = Proxy.newProxyInstance(porta.getClassLoader(), new Class<?>[] {porta}, (proxy, metodo, args) -> {
            if (metodo.getDeclaringClass() == Object.class) {
                return metodo.invoke(alvoReal, args);
            }
            ponto("antes de " + nome + "." + metodo.getName());
            Object r;
            try {
                r = metodo.invoke(alvoReal, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            ponto("depois de " + nome + "." + metodo.getName());
            return r;
        });
        return porta.cast(p);
    }

    /** Transações com um ponto antes e outro depois do commit; leituras não têm pontos. */
    UnidadeDeTrabalho envolver(UnidadeDeTrabalho real) {
        return new UnidadeDeTrabalho() {
            @Override
            public <T> T executar(Function<Repositorios, T> trabalho) {
                int n;
                synchronized (PontosDeInterrupcao.this) {
                    n = armado ? ++transacoes : 0;
                }
                T r = real.executar(repositorios -> {
                    T x = trabalho.apply(repositorios);
                    ponto("transação " + n + ", antes do commit");
                    return x;
                });
                ponto("transação " + n + ", depois do commit");
                return r;
            }

            @Override
            public <T> T ler(Function<Repositorios, T> consulta) {
                return real.ler(consulta);
            }
        };
    }
}
