package br.com.cafeaurora.infra;
import br.com.cafeaurora.dominio.Pedido;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;
/** Repositório de pedidos. Estende só {@link Repository}, sem operação de exclusão (3.2). */
public interface PedidoRepositorio extends Repository<Pedido, Long> {
    Pedido save(Pedido pedido);
    Optional<Pedido> findById(Long numero);
    List<Pedido> findAll();
    long count();
}
