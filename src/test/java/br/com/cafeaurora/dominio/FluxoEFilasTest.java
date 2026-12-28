package br.com.cafeaurora.dominio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FluxoEFilasTest {

    private static Pedido pedido(long numero, Modalidade m, Situacao s, boolean completo) throws Exception {
        Pedido p = new Pedido(numero, Instant.EPOCH);
        p.definirModalidade(m);
        if (completo) {
            p.definirCliente("Ana", "(11) 98765-4321");
            p.definirEndereco("01001000", "Rua A", "10", null, "Centro", "São Paulo", "SP", null);
        }
        Field f = Pedido.class.getDeclaredField("situacao");
        f.setAccessible(true);
        f.set(p, s);
        return p;
    }

    @Test
    void sequenciaDeEntrega() {
        Modalidade m = Modalidade.ENTREGA;
        assertEquals(Optional.of(Situacao.EM_PREPARO), FluxoSituacao.proxima(m, Situacao.CONFIRMADO));
        assertEquals(Optional.of(Situacao.PRONTO), FluxoSituacao.proxima(m, Situacao.EM_PREPARO));
        assertEquals(Optional.of(Situacao.SAIU_PARA_ENTREGA), FluxoSituacao.proxima(m, Situacao.PRONTO));
        assertEquals(Optional.of(Situacao.ENTREGUE), FluxoSituacao.proxima(m, Situacao.SAIU_PARA_ENTREGA));
        assertEquals(Optional.empty(), FluxoSituacao.proxima(m, Situacao.ENTREGUE));
    }

    @Test
    void sequenciaDeRetirada() {
        Modalidade m = Modalidade.RETIRADA;
        assertEquals(Optional.of(Situacao.RETIRADO), FluxoSituacao.proxima(m, Situacao.PRONTO));
        assertEquals(Optional.empty(), FluxoSituacao.proxima(m, Situacao.RETIRADO));
        assertFalse(FluxoSituacao.transicaoValida(m, Situacao.PRONTO, Situacao.SAIU_PARA_ENTREGA));
        assertFalse(FluxoSituacao.transicaoValida(Modalidade.ENTREGA, Situacao.PRONTO, Situacao.ENTREGUE));
        assertFalse(FluxoSituacao.transicaoValida(m, Situacao.CONFIRMADO, Situacao.PRONTO));
    }

    @Test
    void cancelamentoSoAntesDaSaida() {
        for (Modalidade m : Modalidade.values()) {
            for (Situacao s : List.of(Situacao.RASCUNHO, Situacao.CONFIRMADO, Situacao.EM_PREPARO, Situacao.PRONTO)) {
                assertTrue(FluxoSituacao.podeCancelar(m, s));
                assertTrue(FluxoSituacao.transicaoValida(m, s, Situacao.CANCELADO));
            }
            for (Situacao s : List.of(Situacao.SAIU_PARA_ENTREGA, Situacao.ENTREGUE, Situacao.RETIRADO,
                    Situacao.CANCELADO)) {
                assertFalse(FluxoSituacao.podeCancelar(m, s));
            }
        }
    }

    @Test
    void filaDaCozinhaTemConfirmadoEEmPreparoDeAmbasModalidades() throws Exception {
        Pedido a = pedido(1, Modalidade.ENTREGA, Situacao.CONFIRMADO, false);
        Pedido b = pedido(2, Modalidade.RETIRADA, Situacao.EM_PREPARO, false);
        List<Pedido> todos = List.of(b, a,
                pedido(3, Modalidade.ENTREGA, Situacao.PRONTO, true),
                pedido(4, Modalidade.RETIRADA, Situacao.RASCUNHO, false),
                pedido(5, Modalidade.RETIRADA, Situacao.CANCELADO, false));
        assertEquals(List.of(a, b), Filas.cozinha(todos));
    }

    @Test
    void filaDeEntregasExigeEntregaCompletaEmProntoOuSaiu() throws Exception {
        Pedido pronto = pedido(1, Modalidade.ENTREGA, Situacao.PRONTO, true);
        Pedido saiu = pedido(2, Modalidade.ENTREGA, Situacao.SAIU_PARA_ENTREGA, true);
        List<Pedido> todos = List.of(saiu, pronto,
                pedido(103, Modalidade.ENTREGA, Situacao.PRONTO, false),
                pedido(4, Modalidade.RETIRADA, Situacao.PRONTO, true),
                pedido(5, Modalidade.ENTREGA, Situacao.EM_PREPARO, true),
                pedido(6, Modalidade.ENTREGA, Situacao.ENTREGUE, true));
        assertEquals(List.of(pronto, saiu), Filas.entregas(todos));
    }
}
