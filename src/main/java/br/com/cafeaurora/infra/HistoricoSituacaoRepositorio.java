package br.com.cafeaurora.infra;
import br.com.cafeaurora.dominio.HistoricoSituacao;
import java.util.List;
import org.springframework.data.repository.Repository;
/** Repositório do histórico de situações. Sem operação de exclusão. */
public interface HistoricoSituacaoRepositorio extends Repository<HistoricoSituacao, Long> {
    HistoricoSituacao save(HistoricoSituacao entrada);
    List<HistoricoSituacao> findByPedidoNumeroOrderByIdAsc(Long pedidoNumero);
}
