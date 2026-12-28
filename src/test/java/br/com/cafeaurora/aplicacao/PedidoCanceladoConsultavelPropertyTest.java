package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Qualquer pedido salvo, em qualquer situação (inclusive cancelado), é encontrado pelo número com os
 * mesmos itens, valores e, se houver, o motivo do cancelamento (15.6, 16.1).
 *
 * <p>Usa H2 em memória.
 */
class PedidoCanceladoConsultavelPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:pedido-cancelado-consultavel;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    record ItemGerado(int indice, int quantidade) {
    }

    /** Quantos avanços comuns fazer depois de confirmar e se cancela ao final (quando o fluxo permite). */
    record Cenario(Modalidade modalidade, boolean confirmar, List<ItemGerado> itens, int avancos,
            boolean cancelar, String motivo) {
    }

    @Provide
    Arbitrary<Cenario> cenarios() {
        Arbitrary<ItemGerado> item = Combinators.combine(
                Arbitraries.integers().between(0, 3), Arbitraries.integers().between(1, 50))
                .as(ItemGerado::new);
        Arbitrary<String> motivo = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(40);
        return Combinators.combine(Arbitraries.of(Modalidade.class), Arbitraries.of(true, true, true, false),
                item.list().ofMinSize(1).ofMaxSize(5), Arbitraries.integers().between(0, 4),
                Arbitraries.of(true, false), motivo)
                .as(Cenario::new);
    }

    private static List<Produto> disponiveis() {
        return contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                .filter(Produto::isDisponivel).sorted((a, b) -> a.getCodigo().compareTo(b.getCodigo()))
                .toList();
    }

    private static List<String> itensDe(Pedido p) {
        return p.getItens().stream()
                .map(i -> i.getProduto().getCodigo() + "x" + i.getQuantidade() + "@" + i.getPrecoUnitarioCentavos())
                .toList();
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 15: Pedido cancelado continua consultável
    /** **Validates: Requirements 15.6, 16.1** */
    @Property(tries = 100)
    void pedidoEmQualquerSituacaoContinuaConsultavel(@ForAll("cenarios") Cenario c) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        EntityManager em = contexto.getBean(EntityManager.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // mantém numeração e catálogo estáveis entre iterações
            List<Produto> produtos = disponiveis();
            List<ItemEntrada> entradas = c.itens().stream()
                    .map(g -> new ItemEntrada(produtos.get(g.indice() % produtos.size()).getCodigo(),
                            String.valueOf(g.quantidade())))
                    .toList();
            Pedido criado = servico.criarRascunho(new DadosRascunho(c.modalidade(), null, "Ana", null,
                    entradas, "11912345678", new PedidoServico.EnderecoEntrada("01310100",
                            "Avenida Paulista", "1000", null, "Bela Vista", "São Paulo", "SP", null)));
            long numero = criado.getNumero();

            boolean cancelado = false;
            if (c.confirmar()) {
                servico.confirmar(numero);
                for (int i = 0; i < c.avancos(); i++) {
                    var proxima = FluxoSituacao.proxima(c.modalidade(), servico.obter(numero).getSituacao());
                    // Entrega incompleta não sai para entrega; o cenário tem dados completos.
                    if (proxima.isEmpty()) {
                        break;
                    }
                    servico.avancar(numero, proxima.get());
                }
                Pedido atual = servico.obter(numero);
                if (c.cancelar() && FluxoSituacao.podeCancelar(atual.getModalidade(), atual.getSituacao())) {
                    servico.cancelar(numero, c.motivo());
                    cancelado = true;
                }
            }

            // Foto do que foi salvo, depois recarrega do banco e consulta pelo número.
            Pedido salvo = servico.obter(numero);
            Situacao situacao = salvo.getSituacao();
            List<String> itens = itensDe(salvo);
            var totais = servico.calcular(numero);
            String motivo = salvo.getMotivoCancelamento();
            em.flush();
            em.clear();

            Pedido lido = servico.obter(numero);
            assertThat(lido.getNumero()).isEqualTo(numero);
            assertThat(lido.getSituacao()).isEqualTo(situacao);
            assertThat(lido.getModalidade()).isEqualTo(c.modalidade());
            assertThat(itensDe(lido)).isEqualTo(itens).hasSize(entradas.size());
            assertThat(servico.calcular(numero)).isEqualTo(totais);
            assertThat(lido.getMotivoCancelamento()).isEqualTo(motivo);

            PedidoServico.Detalhe detalhe = servico.detalhe(numero);
            assertThat(detalhe.pedido().getNumero()).isEqualTo(numero);
            assertThat(itensDe(detalhe.pedido())).isEqualTo(itens);
            assertThat(detalhe.motivoCancelamento()).isEqualTo(motivo);

            if (cancelado) {
                assertThat(lido.getSituacao()).isEqualTo(Situacao.CANCELADO);
                assertThat(lido.getMotivoCancelamento()).isEqualTo(c.motivo().trim());
                assertThat(servico.listar(Situacao.CANCELADO, null))
                        .extracting(Pedido::getNumero).contains(numero);
            } else {
                assertThat(lido.getMotivoCancelamento()).isNull();
            }
        });
    }
}
