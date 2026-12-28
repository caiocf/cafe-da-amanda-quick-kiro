package br.com.cafeaurora.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.dominio.Dinheiro;
import br.com.cafeaurora.dominio.Produto;
import br.com.cafeaurora.infra.ProdutoRepositorio;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

class BuscaProdutosPropertyTest {

    private static final String ALFABETO = "abcdeiouçãõáéíóúâêôàABCDEIOUÇÃÕÁÉÍÓÚÂÊÔÀ ";

    /** Repositório em memória: implementação real da interface, sem Spring nem banco. */
    private static final class RepoMemoria implements ProdutoRepositorio {
        private final Map<String, Produto> dados = new LinkedHashMap<>();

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

    @Provide
    Arbitrary<String> nomes() {
        return Arbitraries.strings().withChars(ALFABETO.toCharArray()).ofMinLength(1).ofMaxLength(15)
                .filter(s -> !s.isBlank());
    }

    @Provide
    Arbitrary<List<String>> catalogos() {
        return nomes().list().ofMaxSize(8);
    }

    @Provide
    Arbitrary<String> trechos() {
        return Arbitraries.strings().withChars(ALFABETO.toCharArray()).ofMaxLength(4);
    }

    private static CatalogoServico servicoCom(List<String> nomes) {
        CatalogoServico servico = new CatalogoServico(new RepoMemoria());
        for (String nome : nomes) {
            servico.cadastrar(nome, "Categoria", "5,00");
        }
        return servico;
    }

    private static String norm(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }

    private static String trocarCaixa(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            sb.append(Character.isUpperCase(c) ? Character.toLowerCase(c) : Character.toUpperCase(c));
        }
        return sb.toString();
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 19: Busca de produtos por trecho do nome
    // **Validates: Requirements 1.5**
    @Property(tries = 200)
    void buscaDevolveExatamenteOsProdutosCujoNomeContemOTrecho(
            @ForAll("catalogos") List<String> nomes, @ForAll("trechos") String trecho) {
        CatalogoServico servico = servicoCom(nomes);
        String t = norm(trecho.trim());

        List<String> esperado = servico.buscar("").stream()
                .filter(p -> norm(p.getNome()).contains(t))
                .map(Produto::getCodigo)
                .toList();

        assertThat(servico.buscar(trecho)).extracting(Produto::getCodigo).containsExactlyElementsOf(esperado);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 19: Busca de produtos por trecho do nome
    // **Validates: Requirements 1.5**
    @Property(tries = 200)
    void trechoDoNomeComCaixaTrocadaSempreEncontraOProduto(
            @ForAll("catalogos") List<String> nomes,
            @ForAll("nomes") String nomeAlvo,
            @ForAll @net.jqwik.api.constraints.IntRange(min = 0, max = 14) int a,
            @ForAll @net.jqwik.api.constraints.IntRange(min = 0, max = 14) int b) {
        List<String> todos = new ArrayList<>(nomes);
        todos.add(nomeAlvo);
        CatalogoServico servico = servicoCom(todos);
        String alvo = nomeAlvo.trim();
        int ini = Math.min(a, b) % alvo.length();
        int fim = Math.min(alvo.length(), Math.max(ini + 1, Math.max(a, b)));
        String trecho = trocarCaixa(alvo.substring(ini, fim));
        org.junit.jupiter.api.Assumptions.assumeTrue(!trecho.isBlank());

        String codigoAlvo = String.format("P%02d", todos.size());
        assertThat(servico.buscar(trecho)).extracting(Produto::getCodigo).contains(codigoAlvo);
    }
}
