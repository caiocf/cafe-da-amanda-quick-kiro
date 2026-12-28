package br.com.cafeaurora.infra;

import br.com.cafeaurora.dominio.Produto;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Repositório de produtos. Estende só {@link Repository}, então não expõe nenhuma operação de exclusão (1.4). */
public interface ProdutoRepositorio extends Repository<Produto, String> {

    Produto save(Produto produto);

    Optional<Produto> findById(String codigo);

    List<Produto> findAll();

    long count();
}
