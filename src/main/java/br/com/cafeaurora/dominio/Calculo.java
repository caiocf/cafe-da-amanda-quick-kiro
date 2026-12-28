package br.com.cafeaurora.dominio;

/** Cálculo de subtotal, taxa e total em centavos (8.1 a 8.6). */
public final class Calculo {

    /** Único ponto onde a taxa de entrega é definida (8.5). */
    public static final Dinheiro TAXA_ENTREGA = new Dinheiro(700);

    private Calculo() {
    }

    /** Entrega usa {@link #TAXA_ENTREGA}; retirada não tem taxa. */
    public static Dinheiro taxaPara(Modalidade modalidade) {
        return taxaPara(modalidade, TAXA_ENTREGA);
    }

    /** Variante em que o valor da taxa de entrega é informado (usada na confirmação e nos testes). */
    static Dinheiro taxaPara(Modalidade modalidade, Dinheiro taxaEntrega) {
        return modalidade == Modalidade.ENTREGA ? taxaEntrega : Dinheiro.ZERO;
    }

    /**
     * Rascunho: preços do catálogo vigente e taxa da modalidade.
     * Confirmado ou posterior: só os valores gravados no pedido (9.5).
     * Rascunho cancelado nunca teve valores gravados, então segue o cálculo do rascunho.
     */
    public static Totais calcular(Pedido p, Catalogo catalogoVigente) {
        if (p.getSituacao() != Situacao.RASCUNHO && p.temValoresGravados()) {
            return p.totaisGravados();
        }
        Dinheiro subtotal = Dinheiro.ZERO;
        for (ItemPedido item : p.getItens()) {
            Dinheiro preco = catalogoVigente.precoDe(item.getProduto().getCodigo())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Produto fora do catálogo: " + item.getProduto().getCodigo()));
            subtotal = subtotal.mais(preco.vezes(item.getQuantidade()));
        }
        Dinheiro taxa = taxaPara(p.getModalidade());
        return new Totais(subtotal, taxa, subtotal.mais(taxa));
    }
}
