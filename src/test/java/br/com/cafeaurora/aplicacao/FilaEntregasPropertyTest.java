package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosContato;
import br.com.cafeaurora.aplicacao.PedidoServico.EnderecoEntrada;
import br.com.cafeaurora.dominio.Filas;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.infra.PedidoRepositorio;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.lifecycle.AfterContainer;
import net.jqwik.api.lifecycle.BeforeContainer;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Fila de Entregas (14.1 a 14.4, 14.6, 14.7, 15.5). Domínio puro e, em H2 em memória, o serviço. */
class FilaEntregasPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:fila-entregas;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    enum Dados { COMPLETO, SEM_TELEFONE, SEM_ENDERECO, SEM_AMBOS }

    record Modelo(Modalidade modalidade, Situacao situacao, Dados dados) {
    }

    @Provide
    Arbitrary<Modelo> modelos() {
        return Combinators.combine(Arbitraries.of(Modalidade.class), Arbitraries.of(Situacao.class),
                Arbitraries.of(Dados.class)).as(Modelo::new);
    }

    @Provide
    Arbitrary<List<Modelo>> conjuntos() {
        return modelos().list().ofMaxSize(15);
    }

    private static final String TELEFONE = "(11) 98765-4321";

    private static Pedido montar(Modelo m) throws Exception {
        Pedido p = new Pedido(Instant.EPOCH);
        p.definirModalidade(m.modalidade());
        boolean telefone = m.dados() == Dados.COMPLETO || m.dados() == Dados.SEM_ENDERECO;
        boolean endereco = m.dados() == Dados.COMPLETO || m.dados() == Dados.SEM_TELEFONE;
        p.definirCliente("Ana", telefone ? TELEFONE : null);
        if (endereco) {
            p.definirEndereco("01001000", "Rua A", "10", null, "Centro", "São Paulo", "SP", null);
        }
        definirSituacao(p, m.situacao());
        return p;
    }

    private static void definirSituacao(Pedido p, Situacao s) throws Exception {
        Field f = Pedido.class.getDeclaredField("situacao");
        f.setAccessible(true);
        f.set(p, s);
    }

    private static boolean esperado(Modelo m) {
        return m.modalidade() == Modalidade.ENTREGA && m.dados() == Dados.COMPLETO
                && (m.situacao() == Situacao.PRONTO || m.situacao() == Situacao.SAIU_PARA_ENTREGA);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 13: Fila de Entregas
    /** **Validates: Requirements 14.1, 14.2, 14.3, 14.4, 14.6, 14.7, 15.5** */
    @Property(tries = 100)
    void filaDeEntregasContemExatamenteEntregasCompletasProntasOuSaidas(
            @ForAll("conjuntos") List<Modelo> modelos) throws Exception {
        List<Pedido> pedidos = new java.util.ArrayList<>();
        for (Modelo m : modelos) {
            pedidos.add(montar(m));
        }
        Set<Pedido> fila = Filas.entregas(pedidos).stream().collect(Collectors.toSet());
        assertThat(fila).hasSize((int) modelos.stream().filter(FilaEntregasPropertyTest::esperado).count());
        for (int i = 0; i < pedidos.size(); i++) {
            assertThat(fila.contains(pedidos.get(i))).as("pedido %s", modelos.get(i))
                    .isEqualTo(esperado(modelos.get(i)));
        }
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 13: Fila de Entregas
    /** **Validates: Requirements 14.6, 14.7** */
    @Property(tries = 100)
    void pedidoIncompletoPassaAConstarAoCompletarContato(@ForAll("modelos") Modelo m) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        PedidoRepositorio repositorio = contexto.getBean(PedidoRepositorio.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            Pedido salvo;
            try {
                salvo = repositorio.save(montar(m));
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            long numero = salvo.getNumero();
            boolean cancelado = m.situacao() == Situacao.CANCELADO;

            assertThat(numeros(servico.filaEntregas()).contains(numero)).isEqualTo(esperado(m));

            if (cancelado) {
                return; // pedido cancelado não aceita complemento de contato
            }
            servico.atualizarContato(numero, new DadosContato("Ana", TELEFONE,
                    new EnderecoEntrada("01001000", "Rua A", "10", null, "Centro", "São Paulo", "SP", null)));

            boolean elegivel = m.modalidade() == Modalidade.ENTREGA
                    && (m.situacao() == Situacao.PRONTO || m.situacao() == Situacao.SAIU_PARA_ENTREGA);
            assertThat(numeros(servico.filaEntregas()).contains(numero)).isEqualTo(elegivel);
        });
    }

    private static Set<Long> numeros(List<Pedido> fila) {
        return fila.stream().map(Pedido::getNumero).collect(Collectors.toSet());
    }
}
