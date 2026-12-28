package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Dinheiro;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Pedido;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.infra.HistoricoSituacaoRepositorio;
import br.com.cafeaurora.infra.PedidoRepositorio;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import br.com.cafeaurora.dominio.HistoricoSituacao;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class ValidacaoItensPropertyTest {

    /** Entrada gerada: produto disponível ou não, e a quantidade como texto (pode ser nula). */
    record Entrada(boolean disponivel, String quantidade) {
    }

    private static final class ProdutosMemoria implements ProdutoRepositorio {
        final Map<String, Produto> dados = new LinkedHashMap<>();

        @Override
        public Produto save(Produto p) {
            dados.put(p.getCodigo(), p);
            return p;
        }

        @Override
        public Optional<Produto> findById(String codigo) {
            return Optional.ofNullable(dados.get(codigo));
        }

        @Override
        public List<Produto> findAll() {
            return new ArrayList<>(dados.values());
        }

        @Override
        public long count() {
            return dados.size();
        }
    }

    /** Guarda um único pedido; o número é irrelevante aqui. */
    private static final class PedidosMemoria implements PedidoRepositorio {
        Pedido unico;

        @Override
        public Pedido save(Pedido pedido) {
            unico = pedido;
            return pedido;
        }

        @Override
        public Optional<Pedido> findById(Long numero) {
            return Optional.ofNullable(unico);
        }

        @Override
        public List<Pedido> findAll() {
            return unico == null ? List.of() : List.of(unico);
        }

        @Override
        public long count() {
            return unico == null ? 0 : 1;
        }
    }

    private static final class HistoricoMemoria implements HistoricoSituacaoRepositorio {
        @Override
        public HistoricoSituacao save(HistoricoSituacao entrada) {
            return entrada;
        }

        @Override
        public List<HistoricoSituacao> findByPedidoNumeroOrderByIdAsc(Long pedidoNumero) {
            return List.of();
        }
    }

    @Provide
    Arbitrary<String> quantidades() {
        Arbitrary<String> validas = Arbitraries.integers().between(1, 5000).map(String::valueOf);
        Arbitrary<String> limites = Arbitraries.of("1", "2147483647", "2147483648", "99999999999", "0", "00", "-1",
                "1,5", "1.5", "abc", "1a", "", "+3", "--2", "1e2");
        Arbitrary<String> naoPositivas = Arbitraries.integers().between(-5000, 0).map(String::valueOf);
        Arbitrary<String> decimais = Arbitraries.integers().between(0, 999)
                .map(i -> i + (i % 2 == 0 ? "," : ".") + (i % 7 + 1));
        Arbitrary<String> lixo = Arbitraries.strings().alpha().numeric().ofMaxLength(6);
        Arbitrary<String> nulo = Arbitraries.just(null);
        return Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(5, validas), net.jqwik.api.Tuple.of(2, limites),
                net.jqwik.api.Tuple.of(2, naoPositivas), net.jqwik.api.Tuple.of(2, decimais),
                net.jqwik.api.Tuple.of(2, lixo), net.jqwik.api.Tuple.of(1, nulo));
    }

    @Provide
    Arbitrary<List<Entrada>> entradas() {
        Arbitrary<Entrada> entrada = Arbitraries.of(true, true, false)
                .flatMap(d -> quantidades().map(q -> new Entrada(d, q)));
        return entrada.list().ofMinSize(1).ofMaxSize(3);
    }

    /** Oráculo independente da implementação: inteiro decimal puro entre 1 e Integer.MAX_VALUE. */
    private static boolean quantidadeOk(String q) {
        if (q == null || !q.matches("[0-9]+")) {
            return false;
        }
        BigInteger v = new BigInteger(q);
        return v.signum() > 0 && v.compareTo(BigInteger.valueOf(Integer.MAX_VALUE)) <= 0;
    }

    private record Foto(Modalidade modalidade, String observacoes, String cliente, List<String> itens) {
    }

    private static Foto foto(Pedido p) {
        return new Foto(p.getModalidade(), p.getObservacoes(), p.getClienteNome(),
                p.getItens().stream().map(i -> i.getProduto().getCodigo() + "x" + i.getQuantidade()).toList());
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 5: Validação de itens
    // **Validates: Requirements 4.1, 4.2**
    @Property(tries = 200)
    void inclusaoAceitaSeESomenteSeProdutoDisponivelEQuantidadeInteiraPositiva(
            @ForAll("entradas") List<Entrada> entradas) {
        ProdutosMemoria produtos = new ProdutosMemoria();
        produtos.save(new Produto("BASE", "Base", "Cat", new Dinheiro(500), true));
        List<ItemEntrada> pedidoItens = new ArrayList<>();
        boolean todosValidos = true;
        for (int i = 0; i < entradas.size(); i++) {
            Entrada e = entradas.get(i);
            String codigo = "X" + i;
            produtos.save(new Produto(codigo, "Produto " + i, "Cat", new Dinheiro(100 + i), e.disponivel()));
            pedidoItens.add(new ItemEntrada(codigo, e.quantidade()));
            todosValidos &= e.disponivel() && quantidadeOk(e.quantidade());
        }

        PedidoServico servico = new PedidoServico(new PedidosMemoria(), produtos, new HistoricoMemoria(),
                Clock.fixed(Instant.parse("2024-05-01T15:00:00Z"), ZoneOffset.UTC));
        Pedido pedido = servico.criarRascunho(new DadosRascunho(Modalidade.RETIRADA, null, "Ana", "sem açúcar",
                List.of(new ItemEntrada("BASE", "1"))));
        Foto antes = foto(pedido);

        boolean aceito;
        try {
            servico.editarRascunho(1L, new DadosRascunho(Modalidade.ENTREGA, null, "Beto", "outra", pedidoItens));
            aceito = true;
        } catch (PedidoException e) {
            aceito = false;
        }

        assertThat(aceito).isEqualTo(todosValidos);
        Foto depois = foto(servico.obter(1L));
        if (aceito) {
            List<String> esperado = new ArrayList<>();
            for (int i = 0; i < entradas.size(); i++) {
                esperado.add("X" + i + "x" + Integer.parseInt(entradas.get(i).quantidade()));
            }
            assertThat(depois.itens()).isEqualTo(esperado);
        } else {
            assertThat(depois).isEqualTo(antes);
        }
    }
}
