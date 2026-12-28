package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.ItemPedido;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.lifecycle.AfterContainer;
import net.jqwik.api.lifecycle.BeforeContainer;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Depois da confirmação (qualquer situação diferente de rascunho), tentativas de adicionar, remover
 * ou alterar itens e quantidades são recusadas e o pedido continua idêntico (3.6).
 *
 * <p>Usa H2 em memória. A situação é forçada por SQL porque o fluxo de situações ainda não existe.
 */
class ItensImutaveisPosConfirmacaoPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:itens-imutaveis;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    enum Tentativa { ADICIONAR, REMOVER_TODOS, ALTERAR_QUANTIDADE, SUBSTITUIR }

    record ItemGerado(int indice, int quantidade) {
    }

    record Cenario(Situacao situacao, Modalidade modalidade, List<ItemGerado> itens, Tentativa tentativa,
            ItemGerado novo) {
    }

    @Provide
    Arbitrary<Cenario> cenarios() {
        Arbitrary<ItemGerado> item = Combinators.combine(
                Arbitraries.integers().between(0, 3), Arbitraries.integers().between(1, 50))
                .as(ItemGerado::new);
        Arbitrary<Situacao> situacoes = Arbitraries.of(Situacao.class)
                .filter(s -> s != Situacao.RASCUNHO);
        return Combinators.combine(situacoes, Arbitraries.of(Modalidade.class),
                item.list().ofMinSize(1).ofMaxSize(5), Arbitraries.of(Tentativa.class), item)
                .as(Cenario::new);
    }

    private static List<Produto> disponiveis() {
        return contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                .filter(Produto::isDisponivel).sorted((a, b) -> a.getCodigo().compareTo(b.getCodigo()))
                .toList();
    }

    private static ItemEntrada entrada(List<Produto> produtos, ItemGerado g) {
        return new ItemEntrada(produtos.get(g.indice() % produtos.size()).getCodigo(),
                String.valueOf(g.quantidade()));
    }

    /** Estado persistido do pedido (linha do pedido e linhas de item), lido direto do banco. */
    private static List<String> estadoNoBanco(JdbcTemplate jdbc, long numero) {
        List<String> estado = new ArrayList<>();
        estado.addAll(jdbc.query("select * from pedido where numero = ?", (rs, i) -> {
            StringBuilder sb = new StringBuilder();
            for (int c = 1; c <= rs.getMetaData().getColumnCount(); c++) {
                sb.append(rs.getMetaData().getColumnName(c)).append('=').append(rs.getObject(c)).append(';');
            }
            return sb.toString();
        }, numero));
        estado.addAll(jdbc.query(
                "select * from item_pedido where pedido_numero = ? order by id", (rs, i) -> {
                    StringBuilder sb = new StringBuilder();
                    for (int c = 1; c <= rs.getMetaData().getColumnCount(); c++) {
                        sb.append(rs.getMetaData().getColumnName(c)).append('=').append(rs.getObject(c))
                                .append(';');
                    }
                    return sb.toString();
                }, numero));
        return estado;
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 17: Itens imutáveis depois da confirmação
    /** **Validates: Requirements 3.6** */
    @Property(tries = 100)
    void itensImutaveisDepoisDaConfirmacao(@ForAll("cenarios") Cenario c) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        EntityManager em = contexto.getBean(EntityManager.class);
        JdbcTemplate jdbc = contexto.getBean(JdbcTemplate.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // mantém catálogo e numeração estáveis entre iterações
            List<Produto> produtos = disponiveis();
            List<ItemEntrada> itensIniciais = c.itens().stream().map(g -> entrada(produtos, g)).toList();

            Pedido criado = servico.criarRascunho(
                    new DadosRascunho(c.modalidade(), null, "Ana", null, itensIniciais, "11912345678",
                            new PedidoServico.EnderecoEntrada("01310100", "Avenida Paulista", "1000", null,
                                    "Bela Vista", "São Paulo", "SP", null)));
            long numero = criado.getNumero();
            servico.confirmar(numero);
            em.flush();
            jdbc.update("update pedido set situacao = ? where numero = ?", c.situacao().name(), numero);
            em.clear();

            List<String> antes = estadoNoBanco(jdbc, numero);
            assertThat(antes).isNotEmpty();

            // Tentativa pelo serviço.
            List<ItemEntrada> alvo = switch (c.tentativa()) {
                case ADICIONAR -> {
                    List<ItemEntrada> l = new ArrayList<>(itensIniciais);
                    l.add(entrada(produtos, c.novo()));
                    yield l;
                }
                case REMOVER_TODOS -> List.of();
                case ALTERAR_QUANTIDADE -> itensIniciais.stream()
                        .map(e -> new ItemEntrada(e.produtoCodigo(),
                                String.valueOf(Integer.parseInt(e.quantidade()) + 1)))
                        .toList();
                case SUBSTITUIR -> List.of(entrada(produtos, c.novo()));
            };
            assertThatThrownBy(() -> servico.editarRascunho(numero,
                    new DadosRascunho(null, null, null, null, alvo)))
                    .isInstanceOf(PedidoException.ForaDeRascunho.class);
            em.flush();
            em.clear();
            assertThat(estadoNoBanco(jdbc, numero)).isEqualTo(antes);

            // Tentativa direta no domínio.
            Pedido pedido = servico.obter(numero);
            assertThat(pedido.getSituacao()).isEqualTo(c.situacao());
            ItemPedido primeiro = pedido.getItens().get(0);
            Produto novoProduto = produtos.get(c.novo().indice() % produtos.size());
            switch (c.tentativa()) {
                case ADICIONAR -> assertThatThrownBy(
                        () -> pedido.adicionarItem(novoProduto, c.novo().quantidade()))
                        .isInstanceOf(IllegalStateException.class);
                case REMOVER_TODOS, SUBSTITUIR -> assertThatThrownBy(() -> pedido.removerItem(primeiro))
                        .isInstanceOf(IllegalStateException.class);
                case ALTERAR_QUANTIDADE -> assertThatThrownBy(
                        () -> pedido.alterarQuantidade(primeiro, primeiro.getQuantidade() + 1))
                        .isInstanceOf(IllegalStateException.class);
            }
            em.flush();
            em.clear();
            assertThat(estadoNoBanco(jdbc, numero)).isEqualTo(antes);
        });
    }
}
