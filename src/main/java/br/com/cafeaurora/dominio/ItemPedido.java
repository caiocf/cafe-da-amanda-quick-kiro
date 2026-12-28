package br.com.cafeaurora.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Optional;

/**
 * Item de pedido. O preço unitário é nulo em rascunho e gravado uma única vez na confirmação (9.1).
 * A referência ao produto não tem cascade nem remoção em cascata: a chave estrangeira é RESTRICT (1.4).
 */
@Entity
@Table(name = "item_pedido")
public class ItemPedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_numero", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_item_pedido_pedido"))
    private Pedido pedido;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "produto_codigo", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_item_pedido_produto"))
    private Produto produto;

    @Column(name = "quantidade", nullable = false)
    private int quantidade;

    @Column(name = "preco_unitario_centavos")
    private Long precoUnitarioCentavos;

    protected ItemPedido() {
        // exigido pelo JPA
    }

    ItemPedido(Pedido pedido, Produto produto, int quantidade) {
        this.pedido = pedido;
        this.produto = produto;
        definirQuantidade(quantidade);
    }

    void definirQuantidade(int quantidade) {
        if (quantidade <= 0) {
            throw new IllegalArgumentException("A quantidade deve ser um número inteiro maior que zero.");
        }
        this.quantidade = quantidade;
    }

    /** Grava o preço da época. Só pode ocorrer uma vez, na confirmação. */
    void fixarPreco(Dinheiro preco) {
        if (precoUnitarioCentavos != null) {
            throw new IllegalStateException("Preço do item já foi gravado.");
        }
        this.precoUnitarioCentavos = preco.centavos();
    }

    public Long getId() {
        return id;
    }

    public Produto getProduto() {
        return produto;
    }

    public int getQuantidade() {
        return quantidade;
    }

    /** Vazio enquanto o pedido é rascunho. */
    public Optional<Dinheiro> getPrecoUnitario() {
        return Optional.ofNullable(precoUnitarioCentavos).map(Dinheiro::new);
    }

    public Long getPrecoUnitarioCentavos() {
        return precoUnitarioCentavos;
    }
}
