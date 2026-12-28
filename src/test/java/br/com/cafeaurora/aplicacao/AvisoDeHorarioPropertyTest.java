package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico.Confirmacao;
import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.infra.HistoricoSituacaoRepositorio;
import br.com.cafeaurora.infra.PedidoRepositorio;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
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
 * Para qualquer instante, a confirmação é aceita; o aviso de horário aparece se e somente se a hora em
 * São Paulo está fora de [8h, 18h) (11.1, 11.2). Usa H2 em memória e relógio fixo.
 */
class AvisoDeHorarioPropertyTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    private static final String AVISO = "Fora do horário de atendimento (8h às 18h).";

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:aviso-horario-pbt;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    /** Qualquer momento de 2024, com viés para as bordas de 8h e 18h (um nanossegundo antes, exato, depois). */
    @Provide
    Arbitrary<Instant> instantes() {
        Arbitrary<LocalDate> dia = Arbitraries.integers().between(0, 365)
                .map(d -> LocalDate.of(2024, 1, 1).plusDays(d));
        Arbitrary<LocalTime> qualquer = Arbitraries.longs().between(0, 24L * 3600 * 1_000_000_000L - 1)
                .map(LocalTime::ofNanoOfDay);
        Arbitrary<LocalTime> bordas = Arbitraries.of(LocalTime.of(8, 0), LocalTime.of(18, 0))
                .flatMap(b -> Arbitraries.of(-1_000_000_000L, -1L, 0L, 1L, 1_000_000_000L)
                        .map(delta -> b.plusNanos(delta)));
        Arbitrary<LocalTime> hora = Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(1, qualquer), net.jqwik.api.Tuple.of(1, bordas));
        return Combinators.combine(dia, hora)
                .as((d, h) -> ZonedDateTime.of(d, h, SAO_PAULO).toInstant());
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 20: Aviso de horário sem bloqueio
    /** **Validates: Requirements 11.1, 11.2** */
    @Property(tries = 200)
    void avisoDeHorarioNaoBloqueia(@ForAll("instantes") Instant instante) {
        PedidoServico servico = new PedidoServico(
                contexto.getBean(PedidoRepositorio.class), contexto.getBean(ProdutoRepositorio.class),
                contexto.getBean(HistoricoSituacaoRepositorio.class), Clock.fixed(instante, ZoneOffset.UTC));
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            Produto produto = contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                    .filter(Produto::isDisponivel).findFirst().orElseThrow();
            long numero = servico.criarRascunho(new DadosRascunho(Modalidade.RETIRADA, null, "Ana", null,
                    List.of(new ItemEntrada(produto.getCodigo(), "1")), "11912345678", null)).getNumero();

            Confirmacao c = servico.confirmarComAvisos(numero);

            LocalTime local = instante.atZone(SAO_PAULO).toLocalTime();
            boolean fora = local.isBefore(LocalTime.of(8, 0)) || !local.isBefore(LocalTime.of(18, 0));
            assertThat(c.pedido().getSituacao()).isEqualTo(Situacao.CONFIRMADO);
            if (fora) {
                assertThat(c.avisos()).containsExactly(AVISO);
            } else {
                assertThat(c.avisos()).isEmpty();
            }
        });
    }
}
