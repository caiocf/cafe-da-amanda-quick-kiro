package br.com.cafeaurora.infra;

import br.com.cafeaurora.dominio.Dinheiro;
import br.com.cafeaurora.dominio.Produto;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Carrega P01 a P05 só se a tabela produto estiver vazia. Não cria pedidos (2.1 a 2.3). */
@Component
@org.springframework.core.annotation.Order(1)
public class CargaInicial implements ApplicationRunner {

    private final ProdutoRepositorio produtos;

    public CargaInicial(ProdutoRepositorio produtos) {
        this.produtos = produtos;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        carregarSeVazio();
    }

    /** Retorna verdadeiro se carregou. */
    @Transactional
    public boolean carregarSeVazio() {
        if (produtos.count() > 0) {
            return false;
        }
        produtos.save(new Produto("P01", "Espresso", "Bebidas", new Dinheiro(700), true));
        produtos.save(new Produto("P02", "Cappuccino", "Bebidas", new Dinheiro(1200), true));
        produtos.save(new Produto("P03", "Pão de queijo", "Salgados", new Dinheiro(600), true));
        produtos.save(new Produto("P04", "Bolo de cenoura", "Doces", new Dinheiro(900), true));
        produtos.save(new Produto("P05", "Croissant", "Salgados", new Dinheiro(1100), false));
        return true;
    }
}
