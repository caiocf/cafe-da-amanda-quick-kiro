package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.EnderecoEntrada;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Situacao;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;

/** Exemplos de PedidoServico (3.1 a 3.6, 4.1 a 4.5, 9.1, 9.4, 9.5). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:pedido-servico;DB_CLOSE_DELAY=-1")
@Import(PedidoServicoTest.RelogioFixo.class)
@Transactional
class PedidoServicoTest {

    static final Instant AGORA = Instant.parse("2024-05-01T15:00:00Z");

    @TestConfiguration
    static class RelogioFixo {
        @Bean
        @Primary
        Clock relogioDeTeste() {
            return Clock.fixed(AGORA, ZoneOffset.UTC);
        }
    }

    @Autowired PedidoServico servico;
    @Autowired CatalogoServico catalogo;

    private static DadosRascunho dados(Modalidade m, ItemEntrada... itens) {
        return new DadosRascunho(m, null, "Ana", null, List.of(itens), "(11) 91234-5678", ENDERECO);
    }
    private static final EnderecoEntrada ENDERECO = new EnderecoEntrada("01310100", "Avenida Paulista", "1000",
            null, "Bela Vista", "São Paulo", "SP", null);

    @Test
    void confirmacaoExigeNomeETelefoneValidoEmRetirada() {
        Pedido p = servico.criarRascunho(new DadosRascunho(Modalidade.RETIRADA, null, null, null,
                List.of(new ItemEntrada("P01", "1"))));
        assertThatThrownBy(() -> servico.confirmar(p.getNumero()))
                .isInstanceOf(PedidoException.DadosFaltando.class).hasMessage("Informe o nome do cliente.");
        servico.editarRascunho(p.getNumero(), new DadosRascunho(null, null, "Ana", null, null, "123", null));
        assertThatThrownBy(() -> servico.confirmar(p.getNumero()))
                .isInstanceOf(PedidoException.DadosFaltando.class).hasMessage("Informe o telefone com DDD.");
        servico.editarRascunho(p.getNumero(), new DadosRascunho(null, null, null, null, null, "11912345678", null));
        assertThat(servico.confirmar(p.getNumero()).getSituacao()).isEqualTo(Situacao.CONFIRMADO);
    }

    @Test
    void entregaIncompletaListaPendenciasEConfirmaDepoisDeCompletar() {
        Pedido p = servico.criarRascunho(new DadosRascunho(Modalidade.ENTREGA, null, "Ana", null,
                List.of(new ItemEntrada("P01", "1")), null,
                new EnderecoEntrada("01310100", null, null, null, "Bela Vista", "São Paulo", "SP", null)));
        assertThatThrownBy(() -> servico.confirmar(p.getNumero()))
                .isInstanceOfSatisfying(PedidoException.DadosFaltando.class, e -> {
                    assertThat(e.pendencias()).containsExactly("telefone", "rua", "número");
                    assertThat(e.getMessage()).isEqualTo("Faltam: telefone, rua, número.");
                });
        servico.editarRascunho(p.getNumero(), new DadosRascunho(null, null, null, null, null, "1132345678",
                new EnderecoEntrada(null, "Avenida Paulista", "1000", null, null, null, null, null)));
        assertThat(servico.confirmar(p.getNumero()).getSituacao()).isEqualTo(Situacao.CONFIRMADO);
    }

    @Test
    void trocarParaRetiradaLimpaEnderecoENaoExigeEndereco() {
        Pedido p = servico.criarRascunho(dados(Modalidade.ENTREGA, new ItemEntrada("P01", "1")));
        assertThat(servico.obter(p.getNumero()).getRua()).isEqualTo("Avenida Paulista");
        Pedido r = servico.editarRascunho(p.getNumero(),
                new DadosRascunho(Modalidade.RETIRADA, null, null, null, null));
        assertThat(r.getRua()).isNull();
        assertThat(r.getCep()).isNull();
        assertThat(servico.calcular(p.getNumero()).taxa().centavos()).isZero();
        assertThat(servico.confirmar(p.getNumero()).getSituacao()).isEqualTo(Situacao.CONFIRMADO);
    }

    @Test
    void dentroDoHorarioConfirmaSemAviso() {
        // AGORA = 15:00Z = 12h em São Paulo: dentro do horário, sem aviso.
        Pedido p = servico.criarRascunho(dados(Modalidade.RETIRADA, new ItemEntrada("P01", "1")));
        assertThat(servico.confirmarComAvisos(p.getNumero()).avisos()).isEmpty();
    }

    @Test
    void contatoPodeSerCompletadoDepoisDeConfirmarMasTelefoneInvalidoEhRecusado() {
        Pedido p = servico.criarRascunho(new DadosRascunho(Modalidade.ENTREGA, null, "Ana", null,
                List.of(new ItemEntrada("P01", "1")), "11912345678", ENDERECO));
        servico.confirmar(p.getNumero());
        assertThatThrownBy(() -> servico.atualizarContato(p.getNumero(),
                new PedidoServico.DadosContato(null, "12", null)))
                .isInstanceOf(PedidoException.TelefoneInvalido.class).hasMessage("Informe o telefone com DDD.");
        Pedido c = servico.atualizarContato(p.getNumero(), new PedidoServico.DadosContato(null, "1132345678",
                new EnderecoEntrada(null, null, null, "apto 2", null, null, null, "portão azul")));
        assertThat(c.getTelefone()).isEqualTo("1132345678");
        assertThat(c.getComplemento()).isEqualTo("apto 2");
        assertThat(c.getRua()).isEqualTo("Avenida Paulista");
        assertThat(c.getSituacao()).isEqualTo(Situacao.CONFIRMADO);
    }

    @Test
    void criaRascunhoComNumerosCrescentesECalculaComCatalogoVigente() {
        Pedido a = servico.criarRascunho(dados(Modalidade.ENTREGA,
                new ItemEntrada("P02", "2"), new ItemEntrada("P03", "1")));
        Pedido b = servico.criarRascunho(null);
        assertThat(b.getNumero()).isGreaterThan(a.getNumero());
        assertThat(a.getSituacao()).isEqualTo(Situacao.RASCUNHO);
        assertThat(servico.calcular(a.getNumero()).total().centavos()).isEqualTo(3700);
        catalogo.editar("P02", "Cappuccino", "Bebidas", "13,00", true);
        assertThat(servico.calcular(a.getNumero()).total().centavos()).isEqualTo(3900);
    }

    @Test
    void recusaItemIndisponivelEQuantidadeInvalidaSemAlterarPedido() {
        Pedido p = servico.criarRascunho(dados(Modalidade.RETIRADA, new ItemEntrada("P01", "1")));
        long n = p.getNumero();
        assertThatThrownBy(() -> servico.editarRascunho(n, dados(Modalidade.RETIRADA, new ItemEntrada("P05", "1"))))
                .isInstanceOf(PedidoException.ItemIndisponivel.class)
                .hasMessage("Croissant está indisponível.");
        for (String q : new String[] {"0", "-1", "1,5", "abc", "", null}) {
            assertThatThrownBy(() -> servico.editarRascunho(n, dados(Modalidade.ENTREGA, new ItemEntrada("P02", q))))
                    .isInstanceOf(PedidoException.QuantidadeInvalida.class);
        }
        Pedido depois = servico.obter(n);
        assertThat(depois.getModalidade()).isEqualTo(Modalidade.RETIRADA);
        assertThat(depois.getItens()).hasSize(1);
        assertThat(depois.getItens().get(0).getProduto().getCodigo()).isEqualTo("P01");
    }

    @Test
    void confirmarSemItensERecusado() {
        Pedido p = servico.criarRascunho(null);
        assertThatThrownBy(() -> servico.confirmar(p.getNumero()))
                .isInstanceOf(PedidoException.SemItens.class)
                .hasMessage("Inclua ao menos um item.");
    }

    @Test
    void produtoQueFicouIndisponivelIndicaOItemAfetado() {
        Pedido p = servico.criarRascunho(dados(Modalidade.ENTREGA, new ItemEntrada("P02", "1")));
        catalogo.desativar("P02");
        assertThatThrownBy(() -> servico.confirmar(p.getNumero()))
                .isInstanceOfSatisfying(PedidoException.ProdutoFicouIndisponivel.class,
                        e -> assertThat(e.produtoCodigo()).isEqualTo("P02"))
                .hasMessage("Cappuccino ficou indisponível. Remova o item.");
        assertThat(servico.obter(p.getNumero()).getSituacao()).isEqualTo(Situacao.RASCUNHO);
    }

    @Test
    void confirmaGravandoValoresEHistoricoEDepoisNaoAceitaAlterarItens() {
        Pedido p = servico.criarRascunho(dados(Modalidade.ENTREGA,
                new ItemEntrada("P02", "2"), new ItemEntrada("P03", "1")));
        Pedido c = servico.confirmar(p.getNumero());
        assertThat(c.getSituacao()).isEqualTo(Situacao.CONFIRMADO);
        assertThat(c.getTaxaEntrega().orElseThrow().centavos()).isEqualTo(700);
        assertThat(c.getItens()).extracting(i -> i.getPrecoUnitarioCentavos()).containsExactly(1200L, 600L);
        assertThat(servico.calcular(c.getNumero()).total().centavos()).isEqualTo(3700);
        var h = servico.historico(c.getNumero());
        assertThat(h).hasSize(1);
        assertThat(h.get(0).getSituacao()).isEqualTo(Situacao.CONFIRMADO);
        assertThat(h.get(0).getRegistradoEm()).isEqualTo(AGORA);

        catalogo.editar("P02", "Cappuccino", "Bebidas", "13,00", true);
        assertThat(servico.calcular(c.getNumero()).total().centavos()).isEqualTo(3700);

        assertThatThrownBy(() -> servico.editarRascunho(c.getNumero(),
                dados(Modalidade.ENTREGA, new ItemEntrada("P01", "1"))))
                .isInstanceOf(PedidoException.ForaDeRascunho.class)
                .hasMessage("Itens só podem ser alterados antes da confirmação.");
        assertThat(servico.obter(c.getNumero()).getItens()).hasSize(2);
    }

    @Test
    void retiradaGravaTaxaZeroEPedidoInexistenteGeraErro() {
        Pedido p = servico.criarRascunho(dados(Modalidade.RETIRADA, new ItemEntrada("P02", "2"),
                new ItemEntrada("P03", "1")));
        assertThat(servico.confirmar(p.getNumero()).getTaxaEntrega().orElseThrow().centavos()).isZero();
        assertThat(servico.calcular(p.getNumero()).total().centavos()).isEqualTo(3000);
        assertThatThrownBy(() -> servico.obter(999999L)).isInstanceOf(PedidoException.NaoEncontrado.class);
    }

    private Pedido confirmado(Modalidade m, boolean completo) {
        Pedido p = servico.criarRascunho(new DadosRascunho(m, null, "Ana", null,
                List.of(new ItemEntrada("P01", "1")), "(11) 91234-5678", completo ? ENDERECO : null));
        if (m == Modalidade.ENTREGA && !completo) {
            servico.editarRascunho(p.getNumero(), new DadosRascunho(null, null, null, null, null, null, ENDERECO));
        }
        return servico.confirmar(p.getNumero());
    }

    @Test
    void avancaPelaSequenciaERegistraHistoricoRecusandoPularERepetir() {
        Pedido p = confirmado(Modalidade.RETIRADA, true);
        long n = p.getNumero();
        assertThatThrownBy(() -> servico.avancar(n, Situacao.PRONTO))
                .isInstanceOf(PedidoException.TransicaoInvalida.class)
                .hasMessage("Não é possível ir de Confirmado para Pronto.");
        servico.avancar(n, Situacao.EM_PREPARO);
        servico.avancar(n, Situacao.PRONTO);
        assertThatThrownBy(() -> servico.avancar(n, Situacao.EM_PREPARO))
                .isInstanceOf(PedidoException.TransicaoInvalida.class);
        assertThatThrownBy(() -> servico.avancar(n, Situacao.PRONTO))
                .isInstanceOf(PedidoException.TransicaoInvalida.class);
        servico.avancar(n, Situacao.RETIRADO);
        assertThat(servico.historico(n)).extracting(h -> h.getSituacao()).containsExactly(Situacao.CONFIRMADO,
                Situacao.EM_PREPARO, Situacao.PRONTO, Situacao.RETIRADO);
        assertThat(servico.historico(n)).allMatch(h -> h.getRegistradoEm() != null);
    }

    @Test
    void mensagemDeTransicaoInvalidaUsaRotulosEmPortugues() {
        Pedido p = confirmado(Modalidade.ENTREGA, true);
        long n = p.getNumero();
        servico.avancar(n, Situacao.EM_PREPARO);
        servico.avancar(n, Situacao.PRONTO);
        assertThatThrownBy(() -> servico.avancar(n, Situacao.ENTREGUE))
                .hasMessage("Não é possível ir de Pronto para Entregue.");
        assertThatThrownBy(() -> servico.avancar(servico.criarRascunho(null).getNumero(), Situacao.CONFIRMADO))
                .isInstanceOf(PedidoException.TransicaoInvalida.class);
    }

    @Test
    void entregaIncompletaNaoSaiParaEntregaESemHistorico() {
        Pedido p = confirmado(Modalidade.ENTREGA, true);
        long n = p.getNumero();
        servico.avancar(n, Situacao.EM_PREPARO);
        servico.avancar(n, Situacao.PRONTO);
        servico.atualizarContato(n, new PedidoServico.DadosContato(null, null,
                new EnderecoEntrada(null, "", null, null, null, null, null, null)));
        assertThatThrownBy(() -> servico.avancar(n, Situacao.SAIU_PARA_ENTREGA))
                .isInstanceOfSatisfying(PedidoException.DadosFaltando.class,
                        e -> assertThat(e.pendencias()).contains("rua"));
        assertThat(servico.obter(n).getSituacao()).isEqualTo(Situacao.PRONTO);
        assertThat(servico.historico(n)).hasSize(3);
        servico.atualizarContato(n, new PedidoServico.DadosContato(null, null,
                new EnderecoEntrada(null, "Avenida Paulista", null, null, null, null, null, null)));
        assertThat(servico.avancar(n, Situacao.SAIU_PARA_ENTREGA).getSituacao())
                .isEqualTo(Situacao.SAIU_PARA_ENTREGA);
    }

    @Test
    void cancelarExigeMotivoGravaHistoricoEMantemConsultavel() {
        Pedido p = confirmado(Modalidade.RETIRADA, true);
        long n = p.getNumero();
        assertThatThrownBy(() -> servico.cancelar(n, "   "))
                .isInstanceOf(PedidoException.MotivoObrigatorio.class)
                .hasMessage("Informe o motivo do cancelamento.");
        assertThat(servico.obter(n).getSituacao()).isEqualTo(Situacao.CONFIRMADO);
        servico.cancelar(n, "  Cliente desistiu ");
        var d = servico.detalhe(n);
        assertThat(d.motivoCancelamento()).isEqualTo("Cliente desistiu");
        assertThat(d.historico()).extracting(h -> h.getSituacao()).containsExactly(Situacao.CONFIRMADO,
                Situacao.CANCELADO);
        assertThatThrownBy(() -> servico.cancelar(n, "outra vez"))
                .isInstanceOf(PedidoException.CancelamentoNaoPermitido.class)
                .hasMessage("Este pedido não pode mais ser cancelado.");
        assertThat(servico.listar(Situacao.CANCELADO, null)).extracting(Pedido::getNumero).contains(n);
    }

    @Test
    void naoCancelaDepoisDeSairParaEntrega() {
        Pedido p = confirmado(Modalidade.ENTREGA, true);
        long n = p.getNumero();
        servico.avancar(n, Situacao.EM_PREPARO);
        servico.avancar(n, Situacao.PRONTO);
        servico.avancar(n, Situacao.SAIU_PARA_ENTREGA);
        assertThatThrownBy(() -> servico.cancelar(n, "x"))
                .isInstanceOf(PedidoException.CancelamentoNaoPermitido.class);
    }

    @Test
    void listaComFiltrosCombinadosEMontaAsFilas() {
        Pedido ret = confirmado(Modalidade.RETIRADA, true);
        Pedido ent = confirmado(Modalidade.ENTREGA, true);
        assertThat(servico.listar(Situacao.CONFIRMADO, Modalidade.ENTREGA)).extracting(Pedido::getNumero)
                .contains(ent.getNumero()).doesNotContain(ret.getNumero());
        assertThat(servico.listar(null, null)).extracting(Pedido::getNumero)
                .contains(ret.getNumero(), ent.getNumero());
        assertThat(servico.filaCozinha()).extracting(Pedido::getNumero).contains(ret.getNumero(), ent.getNumero());
        assertThat(servico.filaEntregas()).extracting(Pedido::getNumero).doesNotContain(ent.getNumero());
        servico.avancar(ent.getNumero(), Situacao.EM_PREPARO);
        servico.avancar(ent.getNumero(), Situacao.PRONTO);
        assertThat(servico.filaEntregas()).extracting(Pedido::getNumero).contains(ent.getNumero());
        assertThat(servico.filaCozinha()).extracting(Pedido::getNumero).doesNotContain(ent.getNumero());
    }
}
