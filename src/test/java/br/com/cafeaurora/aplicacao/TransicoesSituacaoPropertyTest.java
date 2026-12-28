package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.FluxoSituacao;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import jakarta.persistence.EntityManager;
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
 * Para qualquer modalidade e par de situações, a transição é aceita se e somente se o destino é a
 * próxima etapa da sequência da modalidade ou o cancelamento permitido. Qualquer outra é recusada e a
 * situação não muda (12.1, 12.2, 12.3).
 *
 * <p>Usa H2 em memória. O pedido de entrega é completo, então a regra de entrega incompleta (12.8)
 * não interfere. A situação de origem é forçada por SQL.
 */
class TransicoesSituacaoPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:transicoes-situacao;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    record Par(Modalidade modalidade, Situacao de, Situacao para) {
    }

    @Provide
    Arbitrary<Par> pares() {
        return Combinators.combine(Arbitraries.of(Modalidade.class), Arbitraries.of(Situacao.class),
                Arbitraries.of(Situacao.class)).as(Par::new);
    }

    /** Oráculo independente: sequência de cada modalidade, e cancelamento só antes de sair/retirar. */
    private static boolean esperado(Par p) {
        List<Situacao> sequencia = p.modalidade() == Modalidade.ENTREGA
                ? List.of(Situacao.CONFIRMADO, Situacao.EM_PREPARO, Situacao.PRONTO,
                        Situacao.SAIU_PARA_ENTREGA, Situacao.ENTREGUE)
                : List.of(Situacao.CONFIRMADO, Situacao.EM_PREPARO, Situacao.PRONTO, Situacao.RETIRADO);
        if (p.para() == Situacao.CANCELADO) {
            return p.de() == Situacao.RASCUNHO || p.de() == Situacao.CONFIRMADO
                    || p.de() == Situacao.EM_PREPARO || p.de() == Situacao.PRONTO;
        }
        int i = sequencia.indexOf(p.de());
        return i >= 0 && i + 1 < sequencia.size() && sequencia.get(i + 1) == p.para();
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 9: Transições de situação
    /** **Validates: Requirements 12.1, 12.2, 12.3** */
    @Property(tries = 200)
    void fluxoSituacaoAceitaSomenteProximaEtapaOuCancelamento(@ForAll("pares") Par p) {
        assertThat(FluxoSituacao.transicaoValida(p.modalidade(), p.de(), p.para())).isEqualTo(esperado(p));
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 9: Transições de situação
    /** **Validates: Requirements 12.1, 12.2, 12.3** */
    @Property(tries = 200)
    void servicoAceitaSomenteTransicoesValidasEMantemSituacaoNasRecusas(@ForAll("pares") Par p) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        EntityManager em = contexto.getBean(EntityManager.class);
        JdbcTemplate jdbc = contexto.getBean(JdbcTemplate.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // mantém catálogo e numeração estáveis entre iterações
            Produto produto = contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                    .filter(Produto::isDisponivel).findFirst().orElseThrow();
            Pedido criado = servico.criarRascunho(new DadosRascunho(p.modalidade(), null, "Ana", null,
                    List.of(new ItemEntrada(produto.getCodigo(), "1")), "11912345678",
                    new PedidoServico.EnderecoEntrada("01310100", "Avenida Paulista", "1000", null,
                            "Bela Vista", "São Paulo", "SP", null)));
            long numero = criado.getNumero();
            servico.confirmar(numero);
            em.flush();
            jdbc.update("update pedido set situacao = ? where numero = ?", p.de().name(), numero);
            em.clear();
            int historicoAntes = servico.historico(numero).size();

            boolean aceita = esperado(p);
            if (aceita) {
                Pedido depois = p.para() == Situacao.CANCELADO
                        ? servico.cancelar(numero, "Cliente desistiu")
                        : servico.avancar(numero, p.para());
                assertThat(depois.getSituacao()).isEqualTo(p.para());
                assertThat(servico.obter(numero).getSituacao()).isEqualTo(p.para());
                assertThat(servico.historico(numero)).hasSize(historicoAntes + 1);
            } else {
                if (p.para() == Situacao.CANCELADO) {
                    assertThatThrownBy(() -> servico.cancelar(numero, "Cliente desistiu"))
                            .isInstanceOf(PedidoException.CancelamentoNaoPermitido.class);
                } else {
                    assertThatThrownBy(() -> servico.avancar(numero, p.para()))
                            .isInstanceOf(PedidoException.TransicaoInvalida.class);
                }
                em.flush();
                em.clear();
                assertThat(servico.obter(numero).getSituacao()).isEqualTo(p.de());
                assertThat(servico.historico(numero)).hasSize(historicoAntes);
            }
        });
    }
}
