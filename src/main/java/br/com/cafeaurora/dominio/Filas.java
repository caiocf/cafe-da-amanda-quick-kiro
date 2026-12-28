package br.com.cafeaurora.dominio;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Filas derivadas do estado atual dos pedidos. Nada é guardado. */
public final class Filas {

    private static final Comparator<Pedido> POR_NUMERO =
            Comparator.comparing(Pedido::getNumero, Comparator.nullsLast(Comparator.naturalOrder()));

    private Filas() {
    }

    /** CONFIRMADO ou EM_PREPARO, entrega e retirada. */
    public static List<Pedido> cozinha(Collection<Pedido> todos) {
        return filtrar(todos, p -> p.getSituacao() == Situacao.CONFIRMADO
                || p.getSituacao() == Situacao.EM_PREPARO);
    }

    /** Entrega completa em PRONTO ou SAIU_PARA_ENTREGA. */
    public static List<Pedido> entregas(Collection<Pedido> todos) {
        return filtrar(todos, p -> p.getModalidade() == Modalidade.ENTREGA
                && Validacao.entregaCompleta(p)
                && (p.getSituacao() == Situacao.PRONTO
                        || p.getSituacao() == Situacao.SAIU_PARA_ENTREGA));
    }

    private static List<Pedido> filtrar(Collection<Pedido> todos, Predicate<Pedido> regra) {
        return todos.stream().filter(regra).sorted(POR_NUMERO).toList();
    }
}
