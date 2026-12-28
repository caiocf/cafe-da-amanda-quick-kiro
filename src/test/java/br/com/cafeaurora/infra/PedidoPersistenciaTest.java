package br.com.cafeaurora.infra;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import br.com.cafeaurora.dominio.HistoricoSituacao;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
/** Persistência de pedido, item e histórico, sequência de números e FK RESTRICT (3.1, 3.2, 9.1). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:pedido-persist;DB_CLOSE_DELAY=-1")
class PedidoPersistenciaTest {
    @Autowired PedidoRepositorio pedidos;
    @Autowired HistoricoSituacaoRepositorio historico;
    @Autowired ProdutoRepositorio produtos;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Test
    void numerosSaoCrescentesENaoSaoReutilizados() {
        Pedido a = pedidos.save(new Pedido(Instant.now()));
        Pedido b = pedidos.save(new Pedido(Instant.now()));
        assertThat(b.getNumero()).isGreaterThan(a.getNumero());
        jdbc.update("delete from pedido where numero = ?", b.getNumero());
        Pedido c = pedidos.save(new Pedido(Instant.now()));
        assertThat(c.getNumero()).isGreaterThan(b.getNumero());
    }
    @Test
    void gravaItemHistoricoEInstanteEmUtc() {
        Produto p = produtos.findById("P01").orElseThrow();
        Instant t = Instant.parse("2024-05-01T15:30:00Z");
        Long numero = tx.execute(s -> {
            Pedido ped = new Pedido(t);
            ped.adicionarItem(p, 2);
            pedidos.save(ped);
            historico.save(new HistoricoSituacao(ped, Situacao.RASCUNHO, t));
            return ped.getNumero();
        });
        assertThat(jdbc.queryForObject("select count(*) from item_pedido where pedido_numero = ?",
                Integer.class, numero)).isEqualTo(1);
        var h = historico.findByPedidoNumeroOrderByIdAsc(numero);
        assertThat(h).hasSize(1);
        assertThat(h.get(0).getRegistradoEm()).isEqualTo(t);
        assertThat(jdbc.queryForObject("select formatdatetime(registrado_em, 'yyyy-MM-dd HH:mm:ss', 'en', 'UTC') "
                + "from historico_situacao where pedido_numero = ?", String.class, numero))
                .isEqualTo("2024-05-01 15:30:00");
    }
    @Test
    void chavesEstrangeirasImpedemApagarPedidoComItemOuHistorico() {
        Pedido ped = tx.execute(s -> {
            Pedido x = new Pedido(Instant.now());
            x.adicionarItem(produtos.findById("P01").orElseThrow(), 1);
            pedidos.save(x);
            historico.save(new HistoricoSituacao(x, Situacao.RASCUNHO, Instant.now()));
            return x;
        });
        assertThatThrownBy(() -> jdbc.update("delete from pedido where numero = ?", ped.getNumero()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
    @Test
    void repositoriosNaoExpoemExclusao() {
        for (Class<?> r : new Class<?>[] {PedidoRepositorio.class, HistoricoSituacaoRepositorio.class}) {
            assertThat(Arrays.stream(r.getMethods()).map(Method::getName))
                    .noneMatch(n -> n.startsWith("delete") || n.startsWith("remove"));
        }
    }
}
