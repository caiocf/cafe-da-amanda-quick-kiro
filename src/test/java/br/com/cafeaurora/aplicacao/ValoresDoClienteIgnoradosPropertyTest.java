package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Calculo;
import br.com.cafeaurora.dominio.Catalogo;
import br.com.cafeaurora.dominio.ItemPedido;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Totais;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.List;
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
 * Valores de preço, subtotal, taxa e total enviados pelo cliente são descartados (4.4).
 *
 * <p>Ainda não há controller de pedidos. O teste cobre o serviço e o desserializador JSON (o
 * {@link ObjectMapper} do Spring, que ignora campos desconhecidos) aplicado aos DTOs de entrada
 * do serviço, que é o que o endpoint usará.
 */
class ValoresDoClienteIgnoradosPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:valores-cliente-ignorados;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    /** Item pedido: índice do produto entre os disponíveis, quantidade e valores forjados. */
    record ItemForjado(int indice, int quantidade, long precoForjado, long precoCentavosForjado) {
    }

    record Requisicao(Modalidade modalidade, List<ItemForjado> itens, long precoUnitario, long subtotal,
            long taxa, long total) {
    }

    @Provide
    Arbitrary<Requisicao> requisicoes() {
        Arbitrary<Long> valor = Arbitraries.longs();
        Arbitrary<ItemForjado> item = Combinators.combine(
                Arbitraries.integers().between(0, 3), Arbitraries.integers().between(1, 50), valor, valor)
                .as(ItemForjado::new);
        return Combinators.combine(
                Arbitraries.of(Modalidade.class), item.list().ofMinSize(1).ofMaxSize(6),
                valor, valor, valor, valor).as(Requisicao::new);
    }

    private static List<Produto> disponiveis() {
        List<Produto> lista = new ArrayList<>();
        contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                .filter(Produto::isDisponivel).sorted((a, b) -> a.getCodigo().compareTo(b.getCodigo()))
                .forEach(lista::add);
        return lista;
    }

    /** Monta o JSON como um cliente malicioso ou desatualizado enviaria, com campos extras de valor. */
    private static String json(Requisicao r, List<Produto> produtos) {
        ObjectMapper mapper = contexto.getBean(ObjectMapper.class);
        ObjectNode raiz = mapper.createObjectNode();
        raiz.put("modalidade", r.modalidade().name());
        raiz.put("clienteNome", "Ana");
        raiz.put("telefone", "(11) 91234-5678");
        ObjectNode endereco = raiz.putObject("endereco");
        endereco.put("cep", "01310100");
        endereco.put("rua", "Avenida Paulista");
        endereco.put("numero", "1000");
        endereco.put("bairro", "Bela Vista");
        endereco.put("cidade", "São Paulo");
        endereco.put("uf", "SP");
        raiz.put("precoUnitario", r.precoUnitario());
        raiz.put("subtotal", r.subtotal());
        raiz.put("taxa", r.taxa());
        raiz.put("total", r.total());
        raiz.put("precoUnitarioCentavos", r.precoUnitario());
        raiz.put("subtotalCentavos", r.subtotal());
        raiz.put("taxaEntregaCentavos", r.taxa());
        raiz.put("totalCentavos", r.total());
        ArrayNode itens = raiz.putArray("itens");
        for (ItemForjado i : r.itens()) {
            ObjectNode no = itens.addObject();
            no.put("produtoCodigo", produtos.get(i.indice() % produtos.size()).getCodigo());
            no.put("quantidade", String.valueOf(i.quantidade()));
            no.put("precoUnitario", i.precoForjado());
            no.put("precoUnitarioCentavos", i.precoCentavosForjado());
            no.put("subtotal", i.precoForjado());
        }
        return raiz.toString();
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 4: Valores enviados pelo cliente são ignorados
    /** **Validates: Requirements 4.4** */
    @Property(tries = 100)
    void valoresEnviadosPeloClienteSaoIgnorados(@ForAll("requisicoes") Requisicao r) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // mantém catálogo e numeração estáveis entre iterações
            List<Produto> produtos = disponiveis();
            String corpo = json(r, produtos);
            DadosRascunho dados;
            try {
                dados = contexto.getBean(ObjectMapper.class).readValue(corpo, DadosRascunho.class);
            } catch (Exception e) {
                throw new AssertionError("Campos extras devem ser descartados na desserialização: " + corpo, e);
            }

            // Valores esperados: catálogo vigente e constante da taxa.
            long subtotal = 0;
            for (ItemForjado i : r.itens()) {
                subtotal += produtos.get(i.indice() % produtos.size()).getPreco().centavos() * i.quantidade();
            }
            long taxa = r.modalidade() == Modalidade.ENTREGA ? Calculo.TAXA_ENTREGA.centavos() : 0;

            Pedido pedido = servico.criarRascunho(dados);
            Totais rascunho = servico.calcular(pedido.getNumero());
            assertThat(rascunho.subtotal().centavos()).isEqualTo(subtotal);
            assertThat(rascunho.taxa().centavos()).isEqualTo(taxa);
            assertThat(rascunho.total().centavos()).isEqualTo(subtotal + taxa);

            Pedido confirmado = servico.confirmar(pedido.getNumero());
            Totais gravados = confirmado.totais(Catalogo.de(contexto.getBean(ProdutoRepositorio.class).findAll()));
            assertThat(gravados.subtotal().centavos()).isEqualTo(subtotal);
            assertThat(gravados.taxa().centavos()).isEqualTo(taxa);
            assertThat(gravados.total().centavos()).isEqualTo(subtotal + taxa);
            assertThat(confirmado.getTaxaEntrega().orElseThrow().centavos()).isEqualTo(taxa);
            assertThat(confirmado.getItens()).hasSize(r.itens().size());
            for (int k = 0; k < r.itens().size(); k++) {
                ItemPedido item = confirmado.getItens().get(k);
                ItemForjado enviado = r.itens().get(k);
                Produto produto = produtos.get(enviado.indice() % produtos.size());
                assertThat(item.getPrecoUnitarioCentavos()).isEqualTo(produto.getPreco().centavos());
                assertThat(item.getQuantidade()).isEqualTo(enviado.quantidade());
            }
        });
    }
}
