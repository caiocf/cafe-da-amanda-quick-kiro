package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.EnderecoEntrada;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import jakarta.persistence.EntityManager;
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
 * Regras de cancelamento (15.1 a 15.4): aceito se, e somente se, o pedido ainda não saiu para entrega
 * (entrega) ou não foi retirado (retirada) e o motivo tem ao menos um caractere não-espaço. Usa H2 em memória.
 */
class CancelamentoPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:cancelamento;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    /** Modalidade e situação alcançáveis: inclui rascunho e já cancelado. */
    @Provide
    Arbitrary<Object[]> estados() {
        List<Situacao> entrega = List.of(Situacao.RASCUNHO, Situacao.CONFIRMADO, Situacao.EM_PREPARO,
                Situacao.PRONTO, Situacao.SAIU_PARA_ENTREGA, Situacao.ENTREGUE, Situacao.CANCELADO);
        List<Situacao> retirada = List.of(Situacao.RASCUNHO, Situacao.CONFIRMADO, Situacao.EM_PREPARO,
                Situacao.PRONTO, Situacao.RETIRADO, Situacao.CANCELADO);
        return Arbitraries.oneOf(
                Arbitraries.of(entrega).map(s -> new Object[] {Modalidade.ENTREGA, s}),
                Arbitraries.of(retirada).map(s -> new Object[] {Modalidade.RETIRADA, s}));
    }

    /** Motivo: texto com letras e espaços/tabs/quebras, ou só espaços, ou vazio. */
    @Provide
    Arbitrary<String> motivos() {
        Arbitrary<String> branco = Arbitraries.of(' ', '\t', '\n').list().ofMaxSize(6)
                .map(l -> l.stream().map(String::valueOf).reduce("", String::concat));
        Arbitrary<String> comTexto = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(20)
                .flatMap(t -> Arbitraries.of(" ", "", "\t", "  ").map(p -> p + t + p));
        return Arbitraries.oneOf(branco, comTexto);
    }

    private static Pedido levarAte(PedidoServico servico, Modalidade modalidade, Situacao alvo) {
        Produto produto = contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                .filter(Produto::isDisponivel).findFirst().orElseThrow();
        boolean entrega = modalidade == Modalidade.ENTREGA;
        Pedido criado = servico.criarRascunho(new DadosRascunho(modalidade, null, "Ana", null,
                List.of(new ItemEntrada(produto.getCodigo(), "1")), "11912345678",
                entrega ? new EnderecoEntrada("01310100", "Avenida Paulista", "1000", null, "Bela Vista",
                        "São Paulo", "SP", null) : null));
        long n = criado.getNumero();
        if (alvo == Situacao.RASCUNHO) {
            return criado;
        }
        servico.confirmar(n);
        if (alvo == Situacao.CANCELADO) {
            servico.cancelar(n, "motivo inicial");
            return servico.obter(n);
        }
        List<Situacao> caminho = List.of(Situacao.EM_PREPARO, Situacao.PRONTO,
                entrega ? Situacao.SAIU_PARA_ENTREGA : Situacao.RETIRADO, Situacao.ENTREGUE);
        for (Situacao s : caminho) {
            if (servico.obter(n).getSituacao() == alvo) {
                break;
            }
            servico.avancar(n, s);
        }
        return servico.obter(n);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 14: Regras de cancelamento
    /** **Validates: Requirements 15.1, 15.2, 15.3, 15.4** */
    @Property(tries = 100)
    void regrasDeCancelamento(@ForAll("estados") Object[] estado, @ForAll("motivos") String motivo) {
        Modalidade modalidade = (Modalidade) estado[0];
        Situacao inicial = (Situacao) estado[1];
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        EntityManager em = contexto.getBean(EntityManager.class);
        JdbcTemplate jdbc = contexto.getBean(JdbcTemplate.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            Pedido pedido = levarAte(servico, modalidade, inicial);
            long n = pedido.getNumero();
            assertThat(pedido.getSituacao()).isEqualTo(inicial);
            String motivoAntes = pedido.getMotivoCancelamento();

            boolean situacaoPermite = inicial == Situacao.RASCUNHO || inicial == Situacao.CONFIRMADO
                    || inicial == Situacao.EM_PREPARO || inicial == Situacao.PRONTO;
            boolean motivoValido = motivo.chars().anyMatch(c -> !Character.isWhitespace(c));
            boolean aceito;
            try {
                servico.cancelar(n, motivo);
                aceito = true;
            } catch (PedidoException e) {
                aceito = false;
            }
            em.flush();
            em.clear();

            assertThat(aceito).isEqualTo(situacaoPermite && motivoValido);
            Pedido depois = servico.obter(n);
            String situacaoBanco = jdbc.queryForObject("select situacao from pedido where numero = ?",
                    String.class, n);
            if (aceito) {
                assertThat(depois.getSituacao()).isEqualTo(Situacao.CANCELADO);
                assertThat(situacaoBanco).isEqualTo(Situacao.CANCELADO.name());
                assertThat(depois.getMotivoCancelamento()).isEqualTo(motivo.trim());
            } else {
                assertThat(depois.getSituacao()).isEqualTo(inicial);
                assertThat(situacaoBanco).isEqualTo(inicial.name());
                assertThat(depois.getMotivoCancelamento()).isEqualTo(motivoAntes);
            }
        });
    }
}
