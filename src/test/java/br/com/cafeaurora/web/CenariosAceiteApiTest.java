package br.com.cafeaurora.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Cenários de aceite pela API, com H2 em memória: 1 (entrega, R$ 37,00), 2 em valores (retirada, R$ 30,00),
 * 4 (Croissant), 7 (trocar item), 11 (mudar preço) e a ausência de endpoint para a taxa.
 * Requisitos 3.3, 4.1, 8.5, 9.2, 9.4, 16.1, 16.2.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:cenarios-aceite-api")
@AutoConfigureMockMvc
@Transactional
class CenariosAceiteApiTest {

    @Autowired MockMvc mvc;
    @Autowired RequestMappingHandlerMapping mapeamentos;

    private static final String PROBLEM = "application/problem+json";

    private static String corpo(String modalidade, String itens) {
        return "{\"modalidade\":\"" + modalidade + "\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"telefone\":\"11912345678\",\"endereco\":{\"cep\":\"01310100\",\"rua\":\"Avenida Paulista\","
                + "\"numeroEndereco\":\"1000\",\"bairro\":\"Bela Vista\",\"cidade\":\"São Paulo\",\"uf\":\"SP\"},"
                + "\"itens\":[" + itens + "]}";
    }

    private static final String CAPPUCCINO_E_PAO = "{\"produtoCodigo\":\"P02\",\"quantidade\":2},"
            + "{\"produtoCodigo\":\"P03\",\"quantidade\":1}";

    private long criar(String json) throws Exception {
        String resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(resp, "$.numero").longValue();
    }

    @Test
    void cenario1EntregaTotal37Reais() throws Exception {
        long numero = criar(corpo("ENTREGA", CAPPUCCINO_E_PAO));
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotalCentavos").value(3000))
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(700))
                .andExpect(jsonPath("$.totalCentavos").value(3700));
        mvc.perform(get("/api/pedidos/" + numero))
                .andExpect(jsonPath("$.totalCentavos").value(3700));
    }

    @Test
    void cenario2RetiradaTotal30ReaisSemTaxa() throws Exception {
        long numero = criar(corpo("RETIRADA", CAPPUCCINO_E_PAO));
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotalCentavos").value(3000))
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(0))
                .andExpect(jsonPath("$.totalCentavos").value(3000));
    }

    @Test
    void cenario4CroissantIndisponivelERecusado() throws Exception {
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("RETIRADA", "{\"produtoCodigo\":\"P05\",\"quantidade\":1}")))
                .andExpect(status().is4xxClientError())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.detalhe").isNotEmpty());
    }

    @Test
    void cenario7BuscarETrocarItemNoRascunho() throws Exception {
        mvc.perform(get("/api/produtos").param("busca", "pão"))
                .andExpect(jsonPath("$[0].codigo").value("P03"));
        long numero = criar(corpo("RETIRADA", "{\"produtoCodigo\":\"P02\",\"quantidade\":1}"));
        mvc.perform(put("/api/pedidos/" + numero).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo("RETIRADA", "{\"produtoCodigo\":\"P03\",\"quantidade\":2}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].produtoCodigo").value("P03"))
                .andExpect(jsonPath("$.totalCentavos").value(1200));
    }

    @Test
    void cenario11MudarPrecoNaoAlteraPedidoConfirmado() throws Exception {
        long numero = criar(corpo("ENTREGA", CAPPUCCINO_E_PAO));
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar")).andExpect(status().isOk());

        mvc.perform(put("/api/produtos/P02").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Cappuccino\",\"categoria\":\"Bebidas\",\"preco\":\"15,00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.precoCentavos").value(1500));

        mvc.perform(get("/api/pedidos/" + numero))
                .andExpect(jsonPath("$.itens[0].precoUnitarioCentavos").value(1200))
                .andExpect(jsonPath("$.subtotalCentavos").value(3000))
                .andExpect(jsonPath("$.totalCentavos").value(3700));

        long novo = criar(corpo("ENTREGA", CAPPUCCINO_E_PAO));
        mvc.perform(post("/api/pedidos/" + novo + "/confirmar"))
                .andExpect(jsonPath("$.totalCentavos").value(4300));
    }

    @Test
    void naoHaEndpointParaAlterarATaxa() throws Exception {
        long numero = criar(corpo("ENTREGA", CAPPUCCINO_E_PAO));
        String taxa = "{\"taxaEntregaCentavos\":100,\"taxa\":1}";
        for (String url : new String[] {"/api/taxa", "/api/taxas", "/api/configuracao",
                "/api/pedidos/" + numero + "/taxa"}) {
            for (var req : new org.springframework.test.web.servlet.RequestBuilder[] {
                    put(url).contentType(MediaType.APPLICATION_JSON).content(taxa),
                    post(url).contentType(MediaType.APPLICATION_JSON).content(taxa),
                    patch(url).contentType(MediaType.APPLICATION_JSON).content(taxa)}) {
                int s = mvc.perform(req).andReturn().getResponse().getStatus();
                assertThat(s).as(url).isIn(404, 405);
            }
        }
        // Enviar a taxa no corpo do rascunho não muda o valor calculado pelo servidor.
        mvc.perform(put("/api/pedidos/" + numero).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modalidade\":\"ENTREGA\",\"taxaEntregaCentavos\":1}"))
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(700));
        assertThat(mapeamentos.getHandlerMethods().keySet())
                .noneMatch(i -> i.toString().toLowerCase().contains("taxa"));
    }
}
