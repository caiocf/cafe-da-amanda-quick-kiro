package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Fora do horário a confirmação é aceita e traz o aviso (11.1, 11.2). 23h UTC são 20h em São Paulo. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:aviso-horario")
@AutoConfigureMockMvc
@Import(AvisoForaDoHorarioApiTest.RelogioNoite.class)
@Transactional
class AvisoForaDoHorarioApiTest {

    @TestConfiguration
    static class RelogioNoite {
        @Bean
        @Primary
        Clock relogioDeTeste() {
            return Clock.fixed(Instant.parse("2024-05-01T23:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    MockMvc mvc;

    @Test
    void confirmaForaDoHorarioComAviso() throws Exception {
        String resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modalidade\":\"RETIRADA\",\"clienteNome\":\"Bia\",\"telefone\":\"11912345678\","
                                + "\"itens\":[{\"produtoCodigo\":\"P01\",\"quantidade\":1}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long numero = com.jayway.jsonpath.JsonPath.<Number>read(resp, "$.numero").longValue();
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CONFIRMADO"))
                .andExpect(jsonPath("$.avisos[0]").value("Fora do horário de atendimento (8h às 18h)."));
    }
}
