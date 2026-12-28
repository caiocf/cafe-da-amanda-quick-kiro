package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:pedido-controller")
@AutoConfigureMockMvc
@Transactional
class PedidoControllerTest {

    // Cenário de atendimento às 10h em São Paulo, independente da hora da execução.
    @TestConfiguration
    static class HorarioDeAtendimento {
        @Bean
        @Primary
        Clock relogioDeTeste() {
            return Clock.fixed(Instant.parse("2026-12-15T13:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    MockMvc mvc;

    private static final String PROBLEM = "application/problem+json";

    private static final String CORPO = """
            {"modalidade":"ENTREGA","pagamento":"PIX","clienteNome":"Bia","observacoes":"sem açúcar",
             "telefone":"(11) 91234-5678",
             "endereco":{"cep":"01310100","rua":"Avenida Paulista","numeroEndereco":"1000",
                         "bairro":"Bela Vista","cidade":"São Paulo","uf":"SP"},
             "taxa":1,"total":1,"subtotal":1,"taxaEntregaCentavos":1,
             "itens":[{"produtoCodigo":"P01","quantidade":2,"preco":1,"precoUnitarioCentavos":1}]}""";

    @Test
    void criaEditaConfirmaEConsulta() throws Exception {
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("RASCUNHO"))
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(700))
                .andExpect(jsonPath("$.itens[0].quantidade").value(2))
                .andExpect(jsonPath("$.prazoEstimado").doesNotExist());
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andExpect(status().isCreated());

        var resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andReturn().getResponse().getContentAsString();
        long numero = com.jayway.jsonpath.JsonPath.<Number>read(resp, "$.numero").longValue();

        mvc.perform(put("/api/pedidos/" + numero).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modalidade\":\"RETIRADA\",\"pagamento\":\"DINHEIRO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(0))
                .andExpect(jsonPath("$.pagamento").value("DINHEIRO"));

        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CONFIRMADO"))
                .andExpect(jsonPath("$.itens[0].precoUnitarioCentavos").isNumber());

        mvc.perform(get("/api/pedidos/" + numero))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(numero))
                .andExpect(jsonPath("$.totalCentavos").isNumber());

        mvc.perform(put("/api/pedidos/" + numero).contentType(MediaType.APPLICATION_JSON).content(CORPO))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
    }

    @Test
    void entregaIncompletaRecusaConfirmacaoComPendenciasECompletaPorPatchDepoisDeConfirmar() throws Exception {
        var resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modalidade\":\"ENTREGA\",\"clienteNome\":\"Bia\","
                                + "\"endereco\":{\"cep\":\"01310100\",\"bairro\":\"Bela Vista\","
                                + "\"cidade\":\"São Paulo\",\"uf\":\"SP\"},"
                                + "\"itens\":[{\"produtoCodigo\":\"P01\",\"quantidade\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pendencias[0]").value("telefone"))
                .andReturn().getResponse().getContentAsString();
        long numero = com.jayway.jsonpath.JsonPath.<Number>read(resp, "$.numero").longValue();
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.detalhe").value("Faltam: telefone, rua, número."))
                .andExpect(jsonPath("$.pendencias.length()").value(3));
        mvc.perform(put("/api/pedidos/" + numero).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefone\":\"11912345678\",\"endereco\":{\"rua\":\"Rua A\","
                                + "\"numeroEndereco\":\"10\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendencias.length()").value(0));
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avisos.length()").value(0));
        mvc.perform(patch("/api/pedidos/" + numero + "/contato").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefone\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalhe").value("Informe o telefone com DDD."));
        mvc.perform(patch("/api/pedidos/" + numero + "/contato").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefone\":\"1132345678\",\"endereco\":{\"referencia\":\"portão azul\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefone").value("1132345678"))
                .andExpect(jsonPath("$.referencia").value("portão azul"))
                .andExpect(jsonPath("$.rua").value("Rua A"))
                .andExpect(jsonPath("$.situacao").value("CONFIRMADO"));
    }

    @Test
    void errosViramProblemJson() throws Exception {
        mvc.perform(get("/api/pedidos/999999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));

        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itens\":[{\"produtoCodigo\":\"P01\",\"quantidade\":\"1,5\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.campos[0].campo").value("quantidade"));

        var resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getContentAsString();
        long numero = com.jayway.jsonpath.JsonPath.<Number>read(resp, "$.numero").longValue();
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.detalhe").value("Inclua ao menos um item."));
    }
}
