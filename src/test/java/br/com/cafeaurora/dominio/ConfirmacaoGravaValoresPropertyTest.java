package br.com.cafeaurora.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class ConfirmacaoGravaValoresPropertyTest {

    /** Linha de item: preço do catálogo no instante da confirmação, preço antigo do produto e quantidade. */
    record Linha(long precoCatalogo, long precoAntigo, int quantidade) {
    }

    @Provide
    Arbitrary<List<Linha>> linhas() {
        Arbitrary<Linha> linha = Combinators.combine(
                Arbitraries.longs().between(1, 100_000),
                Arbitraries.longs().between(1, 100_000),
                Arbitraries.integers().between(1, 50)).as(Linha::new);
        return linha.list().ofMinSize(1).ofMaxSize(10);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 3: A confirmação grava os valores em vigor
    // Validates: Requirements 9.1
    @Property(tries = 200)
    void confirmacaoGravaValoresEmVigor(@ForAll("linhas") List<Linha> linhas, @ForAll Modalidade modalidade) {
        Pedido pedido = new Pedido(1, Instant.EPOCH);
        pedido.definirModalidade(modalidade);
        Map<String, Dinheiro> precosVigentes = new HashMap<>();
        for (int i = 0; i < linhas.size(); i++) {
            Linha l = linhas.get(i);
            String codigo = "P" + i;
            // o produto guarda um preço antigo; o catálogo vigente na confirmação tem outro
            Produto produto = new Produto(codigo, "Produto " + i, "Bebidas", new Dinheiro(l.precoAntigo()), true);
            pedido.adicionarItem(produto, l.quantidade());
            precosVigentes.put(codigo, new Dinheiro(l.precoCatalogo()));
        }
        Catalogo catalogo = codigo -> Optional.ofNullable(precosVigentes.get(codigo));

        pedido.confirmar(catalogo, Calculo.TAXA_ENTREGA);

        long subtotal = 0;
        List<ItemPedido> itens = pedido.getItens();
        for (int i = 0; i < linhas.size(); i++) {
            assertThat(itens.get(i).getPrecoUnitarioCentavos()).isEqualTo(linhas.get(i).precoCatalogo());
            subtotal += linhas.get(i).precoCatalogo() * linhas.get(i).quantidade();
        }
        long taxa = modalidade == Modalidade.ENTREGA ? 700 : 0;
        assertThat(pedido.getSituacao()).isEqualTo(Situacao.CONFIRMADO);
        assertThat(pedido.getTaxaEntrega().orElseThrow().centavos()).isEqualTo(taxa);

        // depois de confirmado, o pedido só lê os valores gravados (catálogo vazio não influencia)
        Totais gravados = pedido.totais(codigo -> Optional.empty());
        assertThat(gravados.subtotal().centavos()).isEqualTo(subtotal);
        assertThat(gravados.taxa().centavos()).isEqualTo(taxa);
        assertThat(gravados.total().centavos()).isEqualTo(subtotal + taxa);
    }
}
