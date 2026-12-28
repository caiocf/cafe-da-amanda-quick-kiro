package br.com.cafeaurora.dominio;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Visão dos preços vigentes do catálogo. Só é consultada para pedidos em rascunho e na confirmação (9.5). */
@FunctionalInterface
public interface Catalogo {

    Optional<Dinheiro> precoDe(String codigoProduto);

    static Catalogo de(Collection<Produto> produtos) {
        Map<String, Dinheiro> precos = new HashMap<>();
        for (Produto p : produtos) {
            precos.put(p.getCodigo(), p.getPreco());
        }
        return codigo -> Optional.ofNullable(precos.get(codigo));
    }
}
