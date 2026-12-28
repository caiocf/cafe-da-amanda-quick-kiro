package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.EnderecoEntrada;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.dominio.Situacao;
import br.com.cafeaurora.dominio.Validacao;
import br.com.cafeaurora.infra.ProdutoRepositorio;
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
 * Completude da entrega e regras de confirmação (5.1, 6.2, 6.3, 10.1). Usa H2 em memória.
 */
class CompletudeEntregaConfirmacaoPropertyTest {

    private static ConfigurableApplicationContext contexto;

    @BeforeContainer
    static void iniciar() {
        contexto = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:mem:completude-entrega;DB_CLOSE_DELAY=-1");
    }

    @AfterContainer
    static void encerrar() {
        if (contexto != null) {
            contexto.close();
        }
    }

    /** Estado de um texto: ausente (nulo), em branco ou preenchido. */
    enum Texto { AUSENTE, BRANCO, PREENCHIDO }

    /** Estado do telefone ou CEP: ausente, presente mas inválido, ou válido. */
    enum Formato { AUSENTE, INVALIDO, VALIDO }

    record Cenario(Modalidade modalidade, boolean comItens, Texto nome, Formato telefone, Formato cep,
            Texto rua, Texto numero, Texto bairro, Texto cidade, Texto uf, Texto complemento, Texto referencia) {
    }

    @Provide
    Arbitrary<Cenario> cenarios() {
        Arbitrary<Texto> texto = Arbitraries.of(Texto.class);
        Arbitrary<Formato> formato = Arbitraries.of(Formato.class);
        // Valores válidos têm peso alto para que pedidos aceitos apareçam com frequência.
        Arbitrary<Texto> textoMaisCheio = Arbitraries.of(Texto.AUSENTE, Texto.BRANCO,
                Texto.PREENCHIDO, Texto.PREENCHIDO, Texto.PREENCHIDO, Texto.PREENCHIDO);
        Arbitrary<Formato> formatoMaisCheio = Arbitraries.of(Formato.AUSENTE, Formato.INVALIDO,
                Formato.VALIDO, Formato.VALIDO, Formato.VALIDO, Formato.VALIDO);
        Arbitrary<Cenario> parte1 = Combinators.combine(Arbitraries.of(Modalidade.class),
                Arbitraries.of(false, true, true, true, true, true),
                textoMaisCheio, formatoMaisCheio, formatoMaisCheio)
                .as((m, i, n, t, c) -> new Cenario(m, i, n, t, c, null, null, null, null, null, null, null));
        Arbitrary<List<Texto>> parte2 = Combinators.combine(textoMaisCheio, textoMaisCheio, textoMaisCheio,
                textoMaisCheio, textoMaisCheio, texto, texto).as(List::of);
        return Combinators.combine(parte1, parte2).as((a, b) -> new Cenario(a.modalidade(), a.comItens(),
                a.nome(), a.telefone(), a.cep(), b.get(0), b.get(1), b.get(2), b.get(3), b.get(4), b.get(5),
                b.get(6)));
    }

    private static String texto(Texto t, String valor) {
        return switch (t) {
            case AUSENTE -> null;
            case BRANCO -> "   ";
            case PREENCHIDO -> valor;
        };
    }

    private static String telefone(Formato f) {
        return switch (f) {
            case AUSENTE -> null;
            case INVALIDO -> "12345";
            case VALIDO -> "(11) 91234-5678";
        };
    }

    private static String cep(Formato f) {
        return switch (f) {
            case AUSENTE -> null;
            case INVALIDO -> "0131010";
            case VALIDO -> "01310100";
        };
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 8: Completude da entrega e confirmação
    /** **Validates: Requirements 5.1, 6.2, 6.3, 10.1** */
    @Property(tries = 100)
    void completudeDaEntregaEConfirmacao(@ForAll("cenarios") Cenario c) {
        PedidoServico servico = contexto.getBean(PedidoServico.class);
        TransactionTemplate tx = new TransactionTemplate(contexto.getBean(PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly(); // mantém catálogo e numeração estáveis entre iterações
            Produto produto = contexto.getBean(ProdutoRepositorio.class).findAll().stream()
                    .filter(Produto::isDisponivel).findFirst().orElseThrow();
            List<ItemEntrada> itens = c.comItens() ? List.of(new ItemEntrada(produto.getCodigo(), "2")) : List.of();
            EnderecoEntrada endereco = new EnderecoEntrada(cep(c.cep()), texto(c.rua(), "Avenida Paulista"),
                    texto(c.numero(), "1000"), texto(c.complemento(), "Apto 12"),
                    texto(c.bairro(), "Bela Vista"), texto(c.cidade(), "São Paulo"), texto(c.uf(), "SP"),
                    texto(c.referencia(), "Perto do metrô"));
            Pedido pedido = servico.criarRascunho(new DadosRascunho(c.modalidade(), null,
                    texto(c.nome(), "Ana"), null, itens, telefone(c.telefone()), endereco));
            long numero = pedido.getNumero();

            boolean nomeOk = c.nome() == Texto.PREENCHIDO;
            boolean telefoneOk = c.telefone() == Formato.VALIDO;
            List<String> faltasEndereco = new ArrayList<>();
            if (!telefoneOk) {
                faltasEndereco.add("telefone");
            }
            if (c.cep() != Formato.VALIDO) {
                faltasEndereco.add("CEP");
            }
            if (c.rua() != Texto.PREENCHIDO) {
                faltasEndereco.add("rua");
            }
            if (c.numero() != Texto.PREENCHIDO) {
                faltasEndereco.add("número");
            }
            if (c.bairro() != Texto.PREENCHIDO) {
                faltasEndereco.add("bairro");
            }
            if (c.cidade() != Texto.PREENCHIDO) {
                faltasEndereco.add("cidade");
            }
            if (c.uf() != Texto.PREENCHIDO) {
                faltasEndereco.add("UF");
            }

            List<String> faltas = new ArrayList<>();
            if (!nomeOk) {
                faltas.add("nome");
            }
            if (c.modalidade() == Modalidade.ENTREGA) {
                // entregaCompleta só depende de telefone e endereço; complemento e referência não contam.
                assertThat(Validacao.entregaCompleta(pedido)).isEqualTo(faltasEndereco.isEmpty());
                assertThat(Validacao.pendenciasEntrega(pedido)).containsExactlyElementsOf(faltasEndereco);
                faltas.addAll(faltasEndereco);
            } else {
                // Retirada: o endereço nunca é exigido, só nome e telefone.
                if (!telefoneOk) {
                    faltas.add("telefone");
                }
            }

            if (!c.comItens()) {
                assertThatThrownBy(() -> servico.confirmar(numero)).isInstanceOf(PedidoException.SemItens.class);
                assertThat(servico.obter(numero).getSituacao()).isEqualTo(Situacao.RASCUNHO);
            } else if (faltas.isEmpty()) {
                Pedido confirmado = servico.confirmar(numero);
                assertThat(confirmado.getSituacao()).isEqualTo(Situacao.CONFIRMADO);
            } else {
                assertThatThrownBy(() -> servico.confirmar(numero))
                        .isInstanceOfSatisfying(PedidoException.DadosFaltando.class, e -> {
                            if (c.modalidade() == Modalidade.ENTREGA) {
                                assertThat(e.pendencias()).containsExactlyElementsOf(faltas);
                            } else {
                                // Retirada recusa pelo primeiro dado ausente (nome, depois telefone).
                                assertThat(e.pendencias()).containsExactly(faltas.get(0));
                            }
                        });
                assertThat(servico.obter(numero).getSituacao()).isEqualTo(Situacao.RASCUNHO);
            }
        });
    }
}
