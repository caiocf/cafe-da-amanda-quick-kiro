package br.com.cafeaurora.dominio;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class HorarioAtendimentoTest {

    @Test
    void abertura_8h_em_sao_paulo() {
        assertFalse(HorarioAtendimento.dentro(Instant.parse("2025-06-10T10:59:00Z"))); // 7:59
        assertTrue(HorarioAtendimento.dentro(Instant.parse("2025-06-10T11:00:00Z")));  // 8:00
    }

    @Test
    void fechamento_18h_em_sao_paulo() {
        assertTrue(HorarioAtendimento.dentro(Instant.parse("2025-06-10T20:59:00Z")));  // 17:59
        assertFalse(HorarioAtendimento.dentro(Instant.parse("2025-06-10T21:00:00Z"))); // 18:00
    }

    @Test
    void bordas_de_dia_e_instantes_distantes_do_horario() {
        assertFalse(HorarioAtendimento.dentro(Instant.parse("2025-06-10T00:00:00Z"))); // 21:00 do dia anterior
        assertFalse(HorarioAtendimento.dentro(Instant.parse("2025-06-10T02:59:59Z"))); // 23:59:59
        assertFalse(HorarioAtendimento.dentro(Instant.parse("2025-06-10T10:59:59Z"))); // 7:59:59
        assertTrue(HorarioAtendimento.dentro(Instant.parse("2025-06-10T20:59:59Z")));  // 17:59:59
        assertTrue(HorarioAtendimento.dentro(Instant.parse("2025-01-15T11:00:00Z")));  // 8:00 em janeiro
        assertFalse(HorarioAtendimento.dentro(Instant.parse("2025-01-15T21:00:00Z"))); // 18:00 em janeiro
    }
}
