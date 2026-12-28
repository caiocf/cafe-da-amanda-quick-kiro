package br.com.cafeaurora.dominio;

import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

import static org.assertj.core.api.Assertions.assertThat;

class ValidacaoPrecoPropertyTest {

    /** Preço bem formado: parte inteira, separador (. ou ,) e 0 a 2 casas. Zero é gerado com frequência. */
    @Provide
    Arbitrary<String> precosBemFormados() {
        Arbitrary<String> inteiro = Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(1, Arbitraries.just("0")),
                net.jqwik.api.Tuple.of(4, Arbitraries.integers().between(1, 99999).map(String::valueOf)));
        Arbitrary<String> decimais = Arbitraries.frequencyOf(
                net.jqwik.api.Tuple.of(1, Arbitraries.just("")),
                net.jqwik.api.Tuple.of(2, Arbitraries.strings().numeric().ofLength(1)),
                net.jqwik.api.Tuple.of(3, Arbitraries.strings().numeric().ofLength(2)));
        Arbitrary<String> separador = Arbitraries.of(".", ",");
        return Combinators.combine(inteiro, separador, decimais)
                .as((i, s, d) -> d.isEmpty() ? i : i + s + d);
    }

    /** Textos que violam o formato: 3+ casas, sinal, letras, vazio, notação científica, separadores soltos. */
    @Provide
    Arbitrary<String> precosMalFormados() {
        Arbitrary<String> tresCasas = Combinators.combine(
                        Arbitraries.integers().between(0, 9999),
                        Arbitraries.of(".", ","),
                        Arbitraries.strings().numeric().ofMinLength(3).ofMaxLength(6))
                .as((i, s, d) -> i + s + d);
        Arbitrary<String> negativo = Arbitraries.integers().between(1, 9999).map(i -> "-" + i + ".50");
        Arbitrary<String> letras = Arbitraries.strings().alpha().ofMinLength(1).ofMaxLength(8);
        Arbitrary<String> fixos = Arbitraries.of("", "   ", "1e2", "1.", ".5", "1.2.3", "1,2,3", "R$ 10", "abc", "+5");
        return Arbitraries.oneOf(tresCasas, negativo, letras, fixos);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 6: Validação de preço
    // **Validates: Requirements 1.6**
    @Property(tries = 200)
    void precoBemFormadoEhAceitoSomenteSeMaiorQueZero(@ForAll("precosBemFormados") String texto) {
        boolean maiorQueZero = new java.math.BigDecimal(texto.replace(',', '.'))
                .compareTo(java.math.BigDecimal.ZERO) > 0;
        assertThat(Validacao.precoValido(texto)).isEqualTo(maiorQueZero);
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 6: Validação de preço
    // **Validates: Requirements 1.6**
    @Property(tries = 200)
    void precoMalFormadoEhRejeitado(@ForAll("precosMalFormados") String texto) {
        assertThat(Validacao.precoValido(texto)).isFalse();
    }

    // Feature: sistema-pedidos-cafe-aurora, Property 6: Validação de preço
    // **Validates: Requirements 1.6**
    @Property(tries = 100)
    void precoNuloEhRejeitado(@ForAll("precosBemFormados") String ignorado) {
        assertThat(Validacao.precoValido(null)).isFalse();
    }
}
