package br.com.cafeaurora.aplicacao;
import static org.assertj.core.api.Assertions.assertThat;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.infra.PedidoRepositorio;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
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
/** Filtros do Acompanhamento (16.3, 16.4, 16.5), em H2 em memória. */
class FiltrosAcompanhamentoPropertyTest {
    private static ConfigurableApplicationContext contexto;
    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:filtros-acompanhamento;DB_CLOSE_DELAY=-1");
    }
    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }
    record Modelo(Modalidade modalidade, Situacao situacao) {
    }
    @Provide
    Arbitrary<List<Modelo>> conjuntos() {
        return Combinators.combine(Arbitraries.of(Modalidade.class), Arbitraries.of(Situacao.class))
                .as(Modelo::new).list().ofMaxSize(15);
    }
    @Provide
    Arbitrary<Situacao> situacoes() {
        return Arbitraries.of(Situacao.class).injectNull(0.3);
    }
    @Provide
    Arbitrary<Modalidade> modalidades() {
        return Arbitraries.of(Modalidade.class).injectNull(0.3);
    }
    private static Pedido montar(Modelo m) throws Exception {
        Pedido p = new Pedido(Instant.EPOCH);
        p.definirModalidade(m.modalidade());
        Field f = Pedido.class.getDeclaredField("situacao");
        f.setAccessible(true);
        f.set(p, m.situacao());
        return p;
    }
    // Feature: sistema-pedidos-cafe-aurora, Property 18: Filtros do Acompanhamento
    /** **Validates: Requirements 16.3, 16.4, 16.5** */
    @Property(tries = 100)
    void listarDevolveExatamenteOsPedidosQueSatisfazemTodosOsFiltros(
            @ForAll("conjuntos") List<Modelo> modelos,
            @ForAll("situacoes") Situacao situacao,
            @ForAll("modalidades") Modalidade modalidade) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        PedidoRepositorio repositorio = contexto.getBean(PedidoRepositorio.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            List<Pedido> criados = new ArrayList<>();
            try {
                for (Modelo m : modelos) {
                    criados.add(repositorio.save(montar(m)));
                }
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            Set<Long> esperados = criados.stream()
                    .filter(p -> situacao == null || p.getSituacao() == situacao)
                    .filter(p -> modalidade == null || p.getModalidade() == modalidade)
                    .map(Pedido::getNumero).collect(Collectors.toSet());
            Set<Long> proprios = criados.stream().map(Pedido::getNumero).collect(Collectors.toSet());
            List<Pedido> resultado = servico.listar(situacao, modalidade);
            // Compara só os pedidos criados no teste; o banco pode conter outros.
            Set<Long> obtidos = resultado.stream().map(Pedido::getNumero)
                    .filter(proprios::contains).collect(Collectors.toSet());
            assertThat(obtidos).isEqualTo(esperados);
            assertThat(resultado).allSatisfy(p -> {
                assertThat(situacao == null || p.getSituacao() == situacao).isTrue();
                assertThat(modalidade == null || p.getModalidade() == modalidade).isTrue();
            });
        });
    }
}
