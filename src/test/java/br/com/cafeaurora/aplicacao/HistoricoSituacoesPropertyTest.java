package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.FluxoSituacao;
import br.com.cafeaurora.dominio.HistoricoSituacao;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.infra.HistoricoSituacaoRepositorio;
import br.com.cafeaurora.infra.PedidoRepositorio;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Histórico de situações: uma entrada por mudança aceita, na mesma ordem e com instantes não
 * decrescentes; mudanças recusadas não geram entrada (12.7).
 *
 * <p>Usa H2 em memória e um relógio que avança entre as operações.
 */
class HistoricoSituacoesPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:historico-situacoes;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    /** Relógio mutável, avançado pelo teste. */
    static final class RelogioMutavel extends Clock {
        private Instant agora;

        RelogioMutavel(Instant inicio) {
            this.agora = inicio;
        }

        void avancar(long segundos) {
            agora = agora.plusSeconds(segundos);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    enum Tipo { AVANCAR_PROXIMA, AVANCAR_ALEATORIA, CANCELAR, CANCELAR_SEM_MOTIVO }

    record Passo(Tipo tipo, Situacao alvo, int segundos) {
    }

    record Cenario(Modalidade modalidade, List<Passo> passos) {
    }

    @Provide
    Arbitrary<Cenario> cenarios() {
        Arbitrary<Passo> passo = Combinators.combine(Arbitraries.of(Tipo.class),
                Arbitraries.of(Situacao.class), Arbitraries.integers().between(0, 3600))
                .as(Passo::new);
        return Combinators.combine(Arbitraries.of(Modalidade.class),
                passo.list().ofMinSize(0).ofMaxSize(12)).as(Cenario::new);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 10: Histórico de situações
    /** **Validates: Requirements 12.7** */
    @Property(tries = 100)
    void historicoTemUmaEntradaPorMudancaAceita(@ForAll("cenarios") Cenario c) {
        RelogioMutavel relogio = new RelogioMutavel(Instant.parse("2024-05-10T12:00:00Z"));
        PedidoServico servico = new PedidoServico(contexto.getBean(PedidoRepositorio.class),
                contexto.getBean(ProdutoRepositorio.class), contexto.getBean(HistoricoSituacaoRepositorio.class),
                relogio);
        EntityManager em = contexto.getBean(EntityManager.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // mantém catálogo e numeração estáveis entre iterações
            Produto produto = contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                    .filter(Produto::isDisponivel)
                    .min((a, b) -> a.getCodigo().compareTo(b.getCodigo())).orElseThrow();
            Pedido criado = servico.criarRascunho(new DadosRascunho(c.modalidade(), null, "Ana", null,
                    List.of(new ItemEntrada(produto.getCodigo(), "1")), "11912345678",
                    new PedidoServico.EnderecoEntrada("01310100", "Avenida Paulista", "1000", null,
                            "Bela Vista", "São Paulo", "SP", null)));
            long numero = criado.getNumero();

            relogio.avancar(5);
            servico.confirmar(numero);

            List<Situacao> esperadas = new ArrayList<>(List.of(Situacao.CONFIRMADO));
            List<Instant> instantes = new ArrayList<>(List.of(relogio.instant()));

            for (Passo p : c.passos()) {
                relogio.avancar(p.segundos());
                Situacao antes = servico.obter(numero).getSituacao();
                int tamanhoAntes = servico.historico(numero).size();
                Situacao alvo = switch (p.tipo()) {
                    case AVANCAR_PROXIMA -> FluxoSituacao.proxima(c.modalidade(), antes).orElse(p.alvo());
                    case AVANCAR_ALEATORIA -> p.alvo();
                    case CANCELAR, CANCELAR_SEM_MOTIVO -> Situacao.CANCELADO;
                };
                boolean aceita;
                try {
                    if (p.tipo() == Tipo.CANCELAR) {
                        servico.cancelar(numero, "motivo");
                    } else if (p.tipo() == Tipo.CANCELAR_SEM_MOTIVO) {
                        servico.cancelar(numero, " ");
                    } else {
                        servico.avancar(numero, alvo);
                    }
                    aceita = true;
                } catch (PedidoException e) {
                    aceita = false;
                }
                em.flush();
                em.clear();

                List<HistoricoSituacao> depois = servico.historico(numero);
                if (aceita) {
                    esperadas.add(alvo);
                    instantes.add(relogio.instant());
                    assertThat(depois).hasSize(tamanhoAntes + 1);
                    assertThat(servico.obter(numero).getSituacao()).isEqualTo(alvo);
                } else {
                    assertThat(depois).hasSize(tamanhoAntes);
                    assertThat(servico.obter(numero).getSituacao()).isEqualTo(antes);
                }
            }

            List<HistoricoSituacao> historico = servico.historico(numero);
            assertThat(historico).extracting(HistoricoSituacao::getSituacao).containsExactlyElementsOf(esperadas);
            assertThat(historico).extracting(HistoricoSituacao::getRegistradoEm)
                    .containsExactlyElementsOf(instantes);
            for (int i = 1; i < historico.size(); i++) {
                assertThat(historico.get(i).getRegistradoEm())
                        .isAfterOrEqualTo(historico.get(i - 1).getRegistradoEm());
            }
        });
    }
}
