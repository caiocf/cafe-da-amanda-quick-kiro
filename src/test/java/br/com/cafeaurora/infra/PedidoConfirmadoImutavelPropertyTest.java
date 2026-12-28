package br.com.cafeaurora.infra;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.AuroraApplication;
import br.com.cafeaurora.dominio.Catalogo;
import br.com.cafeaurora.dominio.Dinheiro;
import br.com.cafeaurora.dominio.ItemPedido;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Feature: sistema-pedidos-cafe-aurora, Property 2: Pedido confirmado não muda com o catálogo nem com o valor da taxa
 *
 * <p>Usa o H2 real (em memória) e relê o pedido em outra transação.
 */
class PedidoConfirmadoImutavelPropertyTest {

    private static final AtomicLong SEQ = new AtomicLong();
    private static ConfigurableApplicationContext ctx;

    private static synchronized ConfigurableApplicationContext contexto() {
        if (ctx == null) {
            ctx = new SpringApplicationBuilder(AuroraApplication.class)
                    .web(WebApplicationType.NONE)
                    .run("--spring.datasource.url=jdbc:h2:mem:pbt-imutavel;DB_CLOSE_DELAY=-1");
            Runtime.getRuntime().addShutdownHook(new Thread(() -> ctx.close()));
        }
        return ctx;
    }

    /** Mudança de catálogo: índice do produto, novo preço em centavos e se o produto é desativado. */
    record Alteracao(int produto, long novoPreco, boolean desativar) {}

    /** Cenário: preços iniciais, quantidades, modalidade, taxa na confirmação e taxa de pedidos novos. */
    record Cenario(List<Long> precos, List<Integer> quantidades, Modalidade modalidade,
            long taxa, long outraTaxa, List<Alteracao> alteracoes) {}

    @Provide
    Arbitrary<Cenario> cenarios() {
        return Arbitraries.integers().between(1, 4).flatMap(n -> {
            Arbitrary<List<Long>> precos = Arbitraries.longs().between(1, 100_000).list().ofSize(n);
            Arbitrary<List<Integer>> qtds = Arbitraries.integers().between(1, 20).list().ofSize(n);
            Arbitrary<Alteracao> alt = Arbitraries.integers().between(0, n - 1).flatMap(i ->
                    Arbitraries.longs().between(1, 100_000).flatMap(p ->
                            Arbitraries.of(true, false).map(d -> new Alteracao(i, p, d))));
            return Arbitraries.longs().between(0, 5_000).flatMap(taxa ->
                    Arbitraries.longs().between(0, 5_000).filter(t -> t != taxa).flatMap(outra ->
                            net.jqwik.api.Combinators.combine(precos, qtds,
                                    Arbitraries.of(Modalidade.values()), alt.list().ofMaxSize(8))
                                    .as((p, q, m, a) -> new Cenario(p, q, m, taxa, outra, a))));
        });
    }

    /** Valores observáveis de um pedido relido do banco. */
    record Leitura(List<String> itens, Long taxa, Long subtotal, Long total, String situacao) {}

    private Leitura ler(PedidoRepositorio pedidos, TransactionTemplate tx, Long numero) {
        return tx.execute(s -> {
            Pedido p = pedidos.findById(numero).orElseThrow();
            List<String> itens = new ArrayList<>();
            for (ItemPedido i : p.getItens()) {
                itens.add(i.getProduto().getCodigo() + "x" + i.getQuantidade() + "@" + i.getPrecoUnitarioCentavos());
            }
            // taxa, subtotal e total gravados, lidos direto da coluna via totais sem catálogo vigente
            var t = p.totais(codigo -> java.util.Optional.empty());
            return new Leitura(itens, p.getTaxaEntrega().orElseThrow().centavos(),
                    t.subtotal().centavos(), t.total().centavos(), p.getSituacao().name());
        });
    }

    /**
     * **Validates: Requirements 1.3, 9.2, 9.3**
     */
    @Property(tries = 100)
    void pedidoConfirmadoNaoMudaComCatalogoNemComTaxa(@ForAll("cenarios") Cenario c) {
        var contexto = contexto();
        ProdutoRepositorio produtos = contexto.getBean(ProdutoRepositorio.class);
        PedidoRepositorio pedidos = contexto.getBean(PedidoRepositorio.class);
        TransactionTemplate tx = contexto.getBean(TransactionTemplate.class);

        long id = SEQ.incrementAndGet();
        List<String> codigos = new ArrayList<>();
        for (int i = 0; i < c.precos().size(); i++) {
            String codigo = "PBT" + id + "-" + i;
            codigos.add(codigo);
            produtos.save(new Produto(codigo, "Produto " + codigo, "Teste", new Dinheiro(c.precos().get(i)), true));
        }

        Long numero = tx.execute(s -> {
            Pedido p = new Pedido(Instant.now());
            p.definirModalidade(c.modalidade());
            List<Produto> usados = new ArrayList<>();
            for (int i = 0; i < codigos.size(); i++) {
                Produto prod = produtos.findById(codigos.get(i)).orElseThrow();
                usados.add(prod);
                p.adicionarItem(prod, c.quantidades().get(i));
            }
            p.confirmar(Catalogo.de(usados), new Dinheiro(c.taxa()));
            return pedidos.save(p).getNumero();
        });

        Leitura antes = ler(pedidos, tx, numero);
        long esperadoSubtotal = 0;
        for (int i = 0; i < c.precos().size(); i++) {
            esperadoSubtotal += c.precos().get(i) * c.quantidades().get(i);
        }
        long taxaEsperada = c.modalidade() == Modalidade.ENTREGA ? c.taxa() : 0;
        assertThat(antes.subtotal()).isEqualTo(esperadoSubtotal);
        assertThat(antes.taxa()).isEqualTo(taxaEsperada);
        assertThat(antes.total()).isEqualTo(esperadoSubtotal + taxaEsperada);

        // sequência de alterações de preço e desativação
        for (Alteracao a : c.alteracoes()) {
            tx.executeWithoutResult(s -> {
                Produto prod = produtos.findById(codigos.get(a.produto())).orElseThrow();
                prod.editar(prod.getNome(), prod.getCategoria(), new Dinheiro(a.novoPreco()), prod.isDisponivel());
                if (a.desativar()) {
                    prod.desativar();
                }
                produtos.save(prod);
            });
        }

        // novos pedidos confirmados com outra taxa
        tx.executeWithoutResult(s -> {
            Pedido novo = new Pedido(Instant.now());
            novo.definirModalidade(Modalidade.ENTREGA);
            List<Produto> usados = new ArrayList<>();
            Produto prod = produtos.findById(codigos.get(0)).orElseThrow();
            usados.add(prod);
            novo.adicionarItem(prod, 1);
            novo.confirmar(Catalogo.de(usados), new Dinheiro(c.outraTaxa()));
            pedidos.save(novo);
        });

        Leitura depois = ler(pedidos, tx, numero);
        assertThat(depois).isEqualTo(antes);
    }
}
