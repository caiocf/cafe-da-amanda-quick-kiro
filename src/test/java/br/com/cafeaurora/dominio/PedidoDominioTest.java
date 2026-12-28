package br.com.cafeaurora.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class PedidoDominioTest {

    private final Produto p02 = new Produto("P02", "Cappuccino", "Bebidas", new Dinheiro(1200), true);
    private final Produto p03 = new Produto("P03", "Pão de Queijo", "Salgados", new Dinheiro(600), true);

    private Pedido rascunho(Modalidade m) {
        Pedido p = new Pedido(1, Instant.EPOCH);
        p.definirModalidade(m);
        p.adicionarItem(p02, 2);
        p.adicionarItem(p03, 1);
        return p;
    }

    @Test
    void taxaConstanteEhSetecentosSoParaEntrega() {
        assertEquals(700, Calculo.TAXA_ENTREGA.centavos());
        assertEquals(Calculo.TAXA_ENTREGA, Calculo.taxaPara(Modalidade.ENTREGA));
        assertEquals(Dinheiro.ZERO, Calculo.taxaPara(Modalidade.RETIRADA));
    }

    @Test
    void rascunhoCalculaComCatalogoVigente() {
        Pedido p = rascunho(Modalidade.ENTREGA);
        Totais t = p.totais(Catalogo.de(List.of(p02, p03)));
        assertEquals(new Totais(new Dinheiro(3000), new Dinheiro(700), new Dinheiro(3700)), t);
        p02.editar("Cappuccino", "Bebidas", new Dinheiro(1300), true);
        assertEquals(3200, p.totais(Catalogo.de(List.of(p02, p03))).subtotal().centavos());
        p02.editar("Cappuccino", "Bebidas", new Dinheiro(1200), true);
    }

    @Test
    void confirmarGravaValoresEPedidoPassaALerSoOsGravados() {
        Pedido p = rascunho(Modalidade.ENTREGA);
        p.confirmar(Catalogo.de(List.of(p02, p03)), new Dinheiro(900));
        assertEquals(Situacao.CONFIRMADO, p.getSituacao());
        assertEquals(1200, p.getItens().get(0).getPrecoUnitarioCentavos());
        assertEquals(900, p.getTaxaEntrega().orElseThrow().centavos());
        Catalogo outro = codigo -> java.util.Optional.of(new Dinheiro(99999));
        assertEquals(new Totais(new Dinheiro(3000), new Dinheiro(900), new Dinheiro(3900)), p.totais(outro));
    }

    @Test
    void retiradaGravaTaxaZero() {
        Pedido p = rascunho(Modalidade.RETIRADA);
        p.confirmar(Catalogo.de(List.of(p02, p03)), Calculo.TAXA_ENTREGA);
        assertEquals(0, p.getTaxaEntrega().orElseThrow().centavos());
        assertEquals(3000, p.totais(codigo -> java.util.Optional.empty()).total().centavos());
    }

    @Test
    void depoisDeConfirmarItensModalidadeEPrecoNaoMudam() {
        Pedido p = rascunho(Modalidade.ENTREGA);
        p.confirmar(Catalogo.de(List.of(p02, p03)), Calculo.TAXA_ENTREGA);
        ItemPedido item = p.getItens().get(0);
        assertThrows(IllegalStateException.class, () -> p.adicionarItem(p03, 1));
        assertThrows(IllegalStateException.class, () -> p.removerItem(item));
        assertThrows(IllegalStateException.class, () -> p.alterarQuantidade(item, 5));
        assertThrows(IllegalStateException.class, () -> p.definirModalidade(Modalidade.RETIRADA));
        assertThrows(IllegalStateException.class, () -> item.fixarPreco(new Dinheiro(1)));
        assertThrows(IllegalStateException.class, () -> p.confirmar(Catalogo.de(List.of(p02, p03)), Dinheiro.ZERO));
    }

    @Test
    void confirmarSemItensEhRecusado() {
        Pedido p = new Pedido(2, Instant.EPOCH);
        assertThrows(IllegalStateException.class, () -> p.confirmar(Catalogo.de(List.of()), Calculo.TAXA_ENTREGA));
        assertTrue(p.getTaxaEntrega().isEmpty());
        assertEquals(Situacao.RASCUNHO, p.getSituacao());
    }
}
