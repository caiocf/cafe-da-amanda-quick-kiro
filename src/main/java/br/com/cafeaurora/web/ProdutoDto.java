package br.com.cafeaurora.web;

import br.com.cafeaurora.dominio.Produto;

/** Representação de produto na API. O preço sai em centavos. */
public record ProdutoDto(String codigo, String nome, String categoria, long precoCentavos, boolean disponivel) {

    static ProdutoDto de(Produto p) {
        return new ProdutoDto(p.getCodigo(), p.getNome(), p.getCategoria(), p.getPreco().centavos(),
                p.isDisponivel());
    }
}
