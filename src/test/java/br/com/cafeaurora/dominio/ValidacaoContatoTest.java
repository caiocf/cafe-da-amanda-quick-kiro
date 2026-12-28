package br.com.cafeaurora.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidacaoContatoTest {
    @Test
    void telefone() {
        assertTrue(Validacao.telefoneValido("(11) 98888-7777"));
        assertTrue(Validacao.telefoneValido("1133334444"));
        assertFalse(Validacao.telefoneValido("123456789"));
        assertFalse(Validacao.telefoneValido("119888877778"));
        assertFalse(Validacao.telefoneValido("11a3334444"));
        assertFalse(Validacao.telefoneValido(null));
    }

    @Test
    void cep() {
        assertTrue(Validacao.cepValido("01310100"));
        assertFalse(Validacao.cepValido("01310-100"));
        assertFalse(Validacao.cepValido("0131010"));
        assertFalse(Validacao.cepValido(null));
    }

    @Test
    void pendenciasEmOrdemFixaEComplementoNaoConta() {
        Pedido p = new Pedido(1, Instant.EPOCH);
        assertEquals(List.of("telefone", "CEP", "rua", "número", "bairro", "cidade", "UF"),
                Validacao.pendenciasEntrega(p));
        p.definirCliente("Ana", "11988887777");
        p.definirEndereco("01310100", "Rua A", null, null, "Centro", "São Paulo", "SP", null);
        assertEquals(List.of("número"), Validacao.pendenciasEntrega(p));
        assertFalse(Validacao.entregaCompleta(p));
        p.definirEndereco("01310100", "Rua A", "10", null, "Centro", "São Paulo", "SP", null);
        assertTrue(Validacao.entregaCompleta(p));
    }
}
