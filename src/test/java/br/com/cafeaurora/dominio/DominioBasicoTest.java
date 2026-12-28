package br.com.cafeaurora.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DominioBasicoTest {

    @Test
    void dinheiroSomaEMultiplicaEmCentavos() {
        assertEquals(new Dinheiro(3700), new Dinheiro(3000).mais(new Dinheiro(700)));
        assertEquals(new Dinheiro(2400), new Dinheiro(1200).vezes(2));
        assertEquals(700, Dinheiro.deTexto("7,00").centavos());
        assertEquals(1250, Dinheiro.deTexto("12.5").centavos());
    }

    @Test
    void precoValidoAceitaAteDuasCasasEMaiorQueZero() {
        for (String ok : new String[] {"7", "7,00", "12.50", "0,01", " 9 "}) {
            assertTrue(Validacao.precoValido(ok), ok);
        }
        for (String ruim : new String[] {"0", "0,00", "-5", "1,234", "abc", "", "  ", "1e2", "1,", null}) {
            assertFalse(Validacao.precoValido(ruim), String.valueOf(ruim));
        }
    }

    @Test
    void normalizacaoIgnoraCaixaEAcento() {
        assertEquals("pao de queijo", Texto.normalizar("PÃO de Queijo"));
        assertTrue(Texto.contem("Cappuccino", "CAP"));
        assertTrue(Texto.contem("Pão de Queijo", "pao"));
    }

    @Test
    void produtoValidaDadosEBuscaPorNome() {
        Produto p = new Produto("P01", "Café Coado", "Bebidas", new Dinheiro(700), true);
        assertTrue(p.nomeContem("CAFE"));
        p.desativar();
        assertFalse(p.isDisponivel());
        assertThrows(IllegalArgumentException.class,
                () -> new Produto("P02", "X", "Y", new Dinheiro(0), true));
    }
}
