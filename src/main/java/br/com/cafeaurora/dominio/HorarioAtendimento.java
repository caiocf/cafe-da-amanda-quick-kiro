package br.com.cafeaurora.dominio;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Horário de atendimento: 8h inclusive até 18h exclusive, em America/Sao_Paulo.
 * O instante vem de quem chama (relógio injetado); o fuso do computador não influencia.
 */
public final class HorarioAtendimento {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final LocalTime ABERTURA = LocalTime.of(8, 0);
    private static final LocalTime FECHAMENTO = LocalTime.of(18, 0);

    private HorarioAtendimento() {
    }

    public static boolean dentro(Instant instante) {
        LocalTime hora = instante.atZone(FUSO).toLocalTime();
        return !hora.isBefore(ABERTURA) && hora.isBefore(FECHAMENTO);
    }
}
