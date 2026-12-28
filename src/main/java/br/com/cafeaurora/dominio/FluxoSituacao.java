package br.com.cafeaurora.dominio;

import java.util.Optional;

/**
 * Máquina de estados do pedido. A passagem de RASCUNHO para CONFIRMADO não é um avanço
 * comum: ela só acontece em {@code Pedido.confirmar}, que valida e grava os valores.
 */
public final class FluxoSituacao {

    private FluxoSituacao() {
    }

    /** Próxima etapa da sequência da modalidade, ou vazio se não houver avanço comum. */
    public static Optional<Situacao> proxima(Modalidade modalidade, Situacao atual) {
        return switch (atual) {
            case CONFIRMADO -> Optional.of(Situacao.EM_PREPARO);
            case EM_PREPARO -> Optional.of(Situacao.PRONTO);
            case PRONTO -> Optional.of(modalidade == Modalidade.ENTREGA
                    ? Situacao.SAIU_PARA_ENTREGA : Situacao.RETIRADO);
            case SAIU_PARA_ENTREGA -> modalidade == Modalidade.ENTREGA
                    ? Optional.of(Situacao.ENTREGUE) : Optional.empty();
            case RASCUNHO, ENTREGUE, RETIRADO, CANCELADO -> Optional.empty();
        };
    }

    /** Cancelamento vale antes da saída para entrega ou da retirada. */
    public static boolean podeCancelar(Modalidade modalidade, Situacao atual) {
        return switch (atual) {
            case RASCUNHO, CONFIRMADO, EM_PREPARO, PRONTO -> true;
            case SAIU_PARA_ENTREGA, ENTREGUE, RETIRADO, CANCELADO -> false;
        };
    }

    public static boolean transicaoValida(Modalidade modalidade, Situacao de, Situacao para) {
        if (para == Situacao.CANCELADO) {
            return podeCancelar(modalidade, de);
        }
        return proxima(modalidade, de).filter(para::equals).isPresent();
    }
}
