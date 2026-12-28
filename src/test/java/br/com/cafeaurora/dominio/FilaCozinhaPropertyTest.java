package br.com.cafeaurora.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico;
import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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

/**
 * A Fila_da_Cozinha contém exatamente os pedidos (entrega e retirada) em CONFIRMADO ou EM_PREPARO.
 * Rascunho, pronto, cancelado e posteriores ficam fora; cancelar tira da fila (13.1, 13.2, 13.3, 15.5).
 *
 * <p>Domínio puro com {@code Filas.cozinha} e, em complemento, {@code PedidoServico.filaCozinha} em H2
 * em memória (nunca ./dados).
 */
class FilaCozinhaPropertyTest {

    private static final Set<Situacao> NA_COZINHA = Set.of(Situacao.CONFIRMADO, Situacao.EM_PREPARO);

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:fila-cozinha;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    record Gerado(Modalidade modalidade, Situacao situacao) {
    }

    @Provide
    Arbitrary<List<Gerado>> conjuntos() {
        return Combinators.combine(Arbitraries.of(Modalidade.class), Arbitraries.of(Situacao.class))
                .as(Gerado::new).list().ofMaxSize(30);
    }

    private static Pedido pedido(long numero, Gerado g) throws Exception {
        Pedido p = new Pedido(numero, Instant.EPOCH);
        p.definirModalidade(g.modalidade());
        Field f = Pedido.class.getDeclaredField("situacao");
        f.setAccessible(true);
        f.set(p, g.situacao());
        return p;
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 12: Fila da Cozinha
    /** **Validates: Requirements 13.1, 13.2, 13.3, 15.5** */
    @Property(tries = 100)
    void filaDaCozinhaNoDominio(@ForAll("conjuntos") List<Gerado> gerados) throws Exception {
        List<Pedido> todos = new ArrayList<>();
        for (int i = 0; i < gerados.size(); i++) {
            todos.add(pedido(i + 1L, gerados.get(i)));
        }
        List<Pedido> fila = Filas.cozinha(todos);
        List<Pedido> esperados = todos.stream().filter(p -> NA_COZINHA.contains(p.getSituacao())).toList();
        assertThat(fila).containsExactlyElementsOf(esperados);
        assertThat(fila).allSatisfy(p -> assertThat(p.getSituacao()).isIn(NA_COZINHA));
        // Cancelar tira da fila.
        for (Pedido p : fila) {
            Field f = Pedido.class.getDeclaredField("situacao");
            f.setAccessible(true);
            f.set(p, Situacao.CANCELADO);
        }
        assertThat(Filas.cozinha(todos)).isEmpty();
    }

    record Cenario(Modalidade modalidade, int avancos, boolean cancelar) {
    }

    @Provide
    Arbitrary<List<Cenario>> cenarios() {
        return Combinators.combine(Arbitraries.of(Modalidade.class), Arbitraries.integers().between(0, 4),
                Arbitraries.of(true, false)).as(Cenario::new).list().ofMinSize(1).ofMaxSize(4);
    }

    @Property(tries = 100)
    void filaDaCozinhaPeloServico(@ForAll("cenarios") List<Cenario> cenarios) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // mantém catálogo e numeração estáveis entre iterações
            Produto produto = contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                    .filter(Produto::isDisponivel).findFirst().orElseThrow();
            List<Long> naFila = new ArrayList<>();
            List<Long> fora = new ArrayList<>();
            for (Cenario c : cenarios) {
                Pedido criado = servico.criarRascunho(new DadosRascunho(c.modalidade(), null, "Ana", null,
                        List.of(new ItemEntrada(produto.getCodigo(), "1")), "11912345678",
                        new PedidoServico.EnderecoEntrada("01310100", "Avenida Paulista", "1000", null,
                                "Bela Vista", "São Paulo", "SP", null)));
                long numero = criado.getNumero();
                servico.confirmar(numero);
                for (int i = 0; i < c.avancos(); i++) {
                    Situacao atual = servico.obter(numero).getSituacao();
                    var proxima = FluxoSituacao.proxima(c.modalidade(), atual);
                    if (proxima.isEmpty()) {
                        break;
                    }
                    servico.avancar(numero, proxima.get());
                }
                if (c.cancelar() && FluxoSituacao.podeCancelar(c.modalidade(), servico.obter(numero).getSituacao())) {
                    servico.cancelar(numero, "teste");
                }
                Situacao fim = servico.obter(numero).getSituacao();
                (NA_COZINHA.contains(fim) ? naFila : fora).add(numero);
            }
            List<Pedido> fila = servico.filaCozinha();
            assertThat(fila).allSatisfy(p -> assertThat(p.getSituacao()).isIn(NA_COZINHA));
            List<Long> numeros = fila.stream().map(Pedido::getNumero).toList();
            assertThat(numeros).containsAll(naFila);
            if (!fora.isEmpty()) {
                assertThat(numeros).doesNotContainAnyElementsOf(fora);
            }
        });
    }
}
