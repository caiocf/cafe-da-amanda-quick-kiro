package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosContato;
import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.EnderecoEntrada;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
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
 * Pedido de entrega incompleto não pode sair para entrega: a mudança é recusada com a lista de
 * pendências e a situação não muda (12.8). Usa H2 em memória.
 */
class EntregaIncompletaNaoSaiPropertyTest {

    private static final List<String> CAMPOS =
            List.of("telefone", "CEP", "rua", "número", "bairro", "cidade", "UF");

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:entrega-incompleta;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    /** Índices (em {@link #CAMPOS}) dos campos removidos; nunca vazio. */
    @Provide
    Arbitrary<List<Integer>> camposRemovidos() {
        return Arbitraries.integers().between(0, CAMPOS.size() - 1).set().ofMinSize(1)
                .map(s -> s.stream().sorted().toList());
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 11: Entrega incompleta não sai
    /** **Validates: Requirements 12.8** */
    @Property(tries = 100)
    void entregaIncompletaNaoSai(@ForAll("camposRemovidos") List<Integer> removidos) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        EntityManager em = contexto.getBean(EntityManager.class);
        JdbcTemplate jdbc = contexto.getBean(JdbcTemplate.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            Produto produto = contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                    .filter(Produto::isDisponivel).findFirst().orElseThrow();

            Pedido criado = servico.criarRascunho(new DadosRascunho(Modalidade.ENTREGA, null, "Ana", null,
                    List.of(new ItemEntrada(produto.getCodigo(), "1")), "11912345678",
                    new EnderecoEntrada("01310100", "Avenida Paulista", "1000", null, "Bela Vista",
                            "São Paulo", "SP", null)));
            long numero = criado.getNumero();
            servico.confirmar(numero);
            servico.avancar(numero, Situacao.EM_PREPARO);
            servico.avancar(numero, Situacao.PRONTO);

            // Remove os campos escolhidos (texto em branco limpa o campo).
            String telefone = removidos.contains(0) ? "" : null;
            EnderecoEntrada endereco = new EnderecoEntrada(
                    removidos.contains(1) ? "" : null, removidos.contains(2) ? "" : null,
                    removidos.contains(3) ? "" : null, null, removidos.contains(4) ? "" : null,
                    removidos.contains(5) ? "" : null, removidos.contains(6) ? "" : null, null);
            servico.atualizarContato(numero, new DadosContato(null, telefone, endereco));
            em.flush();
            em.clear();

            List<String> esperadas = new ArrayList<>();
            removidos.forEach(i -> esperadas.add(CAMPOS.get(i)));

            int historicoAntes = servico.historico(numero).size();

            assertThatThrownBy(() -> servico.avancar(numero, Situacao.SAIU_PARA_ENTREGA))
                    .isInstanceOfSatisfying(PedidoException.DadosFaltando.class,
                            e -> assertThat(e.pendencias()).containsExactlyElementsOf(esperadas));

            em.flush();
            em.clear();
            assertThat(jdbc.queryForObject("select situacao from pedido where numero = ?", String.class, numero))
                    .isEqualTo(Situacao.PRONTO.name());
            assertThat(servico.obter(numero).getSituacao()).isEqualTo(Situacao.PRONTO);
            assertThat(servico.historico(numero)).hasSize(historicoAntes);
        });
    }
}
