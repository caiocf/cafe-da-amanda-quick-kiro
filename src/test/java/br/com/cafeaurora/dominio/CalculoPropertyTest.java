package br.com.cafeaurora.dominio;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import static org.assertj.core.api.Assertions.assertThat;

class CalculoPropertyTest {

    /** Linha de item: preço unitário em centavos e quantidade. */
    record Linha(long preco, int quantidade) {
    }

    @Provide
    Arbitrary<List<Linha>> linhas() {
        Arbitrary<Linha> linha = Combinators.combine(
                Arbitraries.longs().between(1, 100_000),
                Arbitraries.integers().between(1, 50)).as(Linha::new);
        return linha.list().ofMinSize(1).ofMaxSize(10);
    }

    private static List<Produto> produtos(List<Linha> linhas, String prefixo) {
        List<Produto> produtos = new ArrayList<>();
        for (int i = 0; i < linhas.size(); i++) {
            produtos.add(new Produto(prefixo + i, "Produto " + prefixo + i, "Bebidas",
                    new Dinheiro(linhas.get(i).preco()), true));
        }
        return produtos;
    }

    private static Pedido rascunho(List<Produto> produtos, List<Linha> linhas, Modalidade modalidade) {
        Pedido p = new Pedido(1, Instant.EPOCH);
        p.definirModalidade(modalidade);
        for (int i = 0; i < linhas.size(); i++) {
            p.adicionarItem(produtos.get(i), linhas.get(i).quantidade());
        }
        return p;
    }

    private static long subtotalEsperado(List<Linha> linhas) {
        long soma = 0;
        for (Linha l : linhas) {
            soma += l.preco() * l.quantidade();
        }
        return soma;
    }

    private static void verificar(Totais t, List<Linha> linhas, Modalidade modalidade) {
        long taxa = modalidade == Modalidade.ENTREGA ? Calculo.TAXA_ENTREGA.centavos() : 0;
        long subtotal = subtotalEsperado(linhas);
        assertThat(t.subtotal().centavos()).isEqualTo(subtotal);
        assertThat(t.taxa().centavos()).isEqualTo(taxa);
        assertThat(t.total().centavos()).isEqualTo(subtotal + taxa);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 1: Cálculo de valores
    // Validates: Requirements 3.4, 8.1, 8.2, 8.3, 8.4, 8.6
    @Property(tries = 200)
    void calculoDeValoresEmCentavos(@ForAll("linhas") List<Linha> linhas, @ForAll Modalidade modalidade) {
        List<Produto> produtos = produtos(linhas, "A");
        Pedido p = rascunho(produtos, linhas, modalidade);

        verificar(Calculo.calcular(p, Catalogo.de(produtos)), linhas, modalidade);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 1: Cálculo de valores
    // Validates: Requirements 3.4, 8.1, 8.2, 8.3, 8.4, 8.6
    @Property(tries = 200)
    void alterarItensDoRascunhoProduzNovoCalculo(@ForAll("linhas") List<Linha> inicial,
            @ForAll("linhas") List<Linha> novas, @ForAll Modalidade modalidade) {
        List<Produto> produtos = produtos(inicial, "A");
        Pedido p = rascunho(produtos, inicial, modalidade);
        verificar(Calculo.calcular(p, Catalogo.de(produtos)), inicial, modalidade);

        // substitui todos os itens pelos novos
        for (ItemPedido item : new ArrayList<>(p.getItens())) {
            p.removerItem(item);
        }
        List<Produto> novosProdutos = produtos(novas, "B");
        for (int i = 0; i < novas.size(); i++) {
            p.adicionarItem(novosProdutos.get(i), novas.get(i).quantidade());
        }

        verificar(Calculo.calcular(p, Catalogo.de(novosProdutos)), novas, modalidade);
    }
}
