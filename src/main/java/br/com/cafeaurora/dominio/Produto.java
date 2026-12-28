package br.com.cafeaurora.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Produto do catálogo. Nunca é excluído, só desativado (1.3, 1.4). */
@Entity
@Table(name = "produto")
public class Produto {

    @Id
    @Column(name = "codigo", nullable = false, updatable = false)
    private String codigo;

    @Column(name = "nome", nullable = false)
    private String nome;

    @Column(name = "categoria", nullable = false)
    private String categoria;

    @Column(name = "preco_centavos", nullable = false)
    private long precoCentavos;

    @Column(name = "disponivel", nullable = false)
    private boolean disponivel;

    protected Produto() {
        // exigido pelo JPA
    }

    public Produto(String codigo, String nome, String categoria, Dinheiro preco, boolean disponivel) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("Código obrigatório.");
        }
        this.codigo = codigo;
        editar(nome, categoria, preco, disponivel);
    }

    public void editar(String nome, String categoria, Dinheiro preco, boolean disponivel) {
        if (nome == null || nome.isBlank()) {
            throw new IllegalArgumentException("Informe o nome do produto.");
        }
        if (categoria == null || categoria.isBlank()) {
            throw new IllegalArgumentException("Informe a categoria do produto.");
        }
        if (preco == null || preco.centavos() <= 0) {
            throw new IllegalArgumentException("Informe um preço maior que zero, com até duas casas decimais.");
        }
        this.nome = nome.trim();
        this.categoria = categoria.trim();
        this.precoCentavos = preco.centavos();
        this.disponivel = disponivel;
    }

    public void desativar() {
        this.disponivel = false;
    }

    /** Verdadeiro se o nome contém o trecho, sem diferenciar caixa e acento. */
    public boolean nomeContem(String trecho) {
        return Texto.contem(nome, trecho);
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNome() {
        return nome;
    }

    public String getCategoria() {
        return categoria;
    }

    public Dinheiro getPreco() {
        return new Dinheiro(precoCentavos);
    }

    public boolean isDisponivel() {
        return disponivel;
    }
}
