package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Roteiro de aceite 1 a 11 ponta a ponta, no perfil {@code teste} com H2 em memória (nunca ./dados) e
 * ViaCEP simulado por servidor local. Valida: Requisitos 4.1, 6.3, 7.4, 8.2, 8.3, 9.2, 10.1, 12.3, 13.1,
 * 14.3, 15.3, 19.4.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:roteiro-aceite-fim-a-fim")
@AutoConfigureMockMvc
@ActiveProfiles("teste")
@Transactional
class RoteiroAceiteFimAFimTest {

    private static final String PROBLEM = "application/problem+json";
    private static final HttpServer VIACEP = iniciarViaCep();

    private static HttpServer iniciarViaCep() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/ws/", ex -> {
                boolean ok = ex.getRequestURI().getPath().contains("01001000");
                byte[] b = (ok ? "{\"logradouro\":\"Praça da Sé\",\"bairro\":\"Sé\",\"localidade\":\"São Paulo\","
                        + "\"uf\":\"SP\"}" : "{}").getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
                ex.sendResponseHeaders(ok ? 200 : 500, b.length);
                ex.getResponseBody().write(b);
                ex.close();
            });
            s.start();
            return s;
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("aurora.viacep.url-base",
                () -> "http://127.0.0.1:" + VIACEP.getAddress().getPort() + "/ws/{cep}/json/");
        r.add("aurora.viacep.timeout-ms", () -> "1500");
    }

    @AfterAll
    static void parar() {
        VIACEP.stop(0);
    }

    @Autowired
    MockMvc mvc;

    private static final String ITENS_37 = "\"itens\":[{\"produtoCodigo\":\"P02\",\"quantidade\":2},"
            + "{\"produtoCodigo\":\"P03\",\"quantidade\":1}]";

    private static String pedido(String modalidade, String cep, String rua, String itens) {
        String end = "ENTREGA".equals(modalidade)
                ? ",\"endereco\":{\"cep\":\"" + cep + "\"" + (rua == null ? "" : ",\"rua\":\"" + rua + "\"")
                        + ",\"numeroEndereco\":\"10\",\"bairro\":\"Centro\",\"cidade\":\"São Paulo\",\"uf\":\"SP\"}"
                : "";
        return "{\"modalidade\":\"" + modalidade + "\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"telefone\":\"11912345678\"" + end + "," + itens + "}";
    }

    private long criar(String json) throws Exception {
        String resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(resp, "$.numero").longValue();
    }

    private void confirmar(long n) throws Exception {
        mvc.perform(post("/api/pedidos/" + n + "/confirmar")).andExpect(status().isOk());
    }

    private void avancar(long n, String para) throws Exception {
        mvc.perform(post("/api/pedidos/" + n + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"" + para + "\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value(para));
    }

    @Test
    void roteiroDeAceite1a11() throws Exception {
        // 1: entrega com 2x Cappuccino + 1x Pão de queijo = 37,00 (subtotal 30,00 + taxa 7,00)
        long entrega = criar(pedido("ENTREGA", "01001000", "Praça da Sé", ITENS_37));
        mvc.perform(post("/api/pedidos/" + entrega + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotalCentavos").value(3000))
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(700))
                .andExpect(jsonPath("$.totalCentavos").value(3700));

        // 2: retirada = 30,00, sem endereço e sem taxa
        long retirada = criar(pedido("RETIRADA", null, null, ITENS_37));
        mvc.perform(post("/api/pedidos/" + retirada + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(0))
                .andExpect(jsonPath("$.totalCentavos").value(3000))
                .andExpect(jsonPath("$.rua").doesNotExist());

        // 3: pedido 101 mantém a taxa gravada de 5,00 e o total de 35,00
        mvc.perform(get("/api/pedidos/101")).andExpect(status().isOk())
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(500))
                .andExpect(jsonPath("$.totalCentavos").value(3500));

        // 4: Croissant indisponível é recusado
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content(pedido("RETIRADA", null, null,
                                "\"itens\":[{\"produtoCodigo\":\"P05\",\"quantidade\":1}]")))
                .andExpect(status().is4xxClientError())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.detalhe").isNotEmpty());

        // 5: CEP encontrado preenche a rua; falha de CEP permite digitar o endereço
        mvc.perform(get("/api/cep/01001000")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rua").value("Praça da Sé"));
        mvc.perform(get("/api/cep/50000000")).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detalhe").value("Não foi possível buscar o CEP. Digite o endereço."));
        long manual = criar(pedido("ENTREGA", "50000000", "Rua Digitada", ITENS_37));
        mvc.perform(post("/api/pedidos/" + manual + "/confirmar")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rua").value("Rua Digitada"));

        // 6: entrega sem telefone e sem rua é recusada, com as pendências
        mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modalidade\":\"ENTREGA\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                                + "\"endereco\":{\"cep\":\"01001000\",\"numeroEndereco\":\"10\","
                                + "\"bairro\":\"Sé\",\"cidade\":\"São Paulo\",\"uf\":\"SP\"}," + ITENS_37 + "}"))
                .andExpect(status().isCreated());
        long semDados = criar("{\"modalidade\":\"ENTREGA\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"endereco\":{\"cep\":\"01001000\",\"numeroEndereco\":\"10\",\"bairro\":\"Sé\","
                + "\"cidade\":\"São Paulo\",\"uf\":\"SP\"}," + ITENS_37 + "}");
        mvc.perform(post("/api/pedidos/" + semDados + "/confirmar"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.pendencias[?(@ == 'telefone')]").isNotEmpty())
                .andExpect(jsonPath("$.pendencias[?(@ == 'rua')]").isNotEmpty());
        mvc.perform(get("/api/pedidos/" + semDados)).andExpect(jsonPath("$.situacao").value("RASCUNHO"));

        // 7: buscar um produto e trocar o item no rascunho
        mvc.perform(get("/api/produtos").param("busca", "pão"))
                .andExpect(jsonPath("$[0].codigo").value("P03"));
        long rascunho = criar(pedido("RETIRADA", null, null,
                "\"itens\":[{\"produtoCodigo\":\"P02\",\"quantidade\":1}]"));
        mvc.perform(put("/api/pedidos/" + rascunho).contentType(MediaType.APPLICATION_JSON)
                        .content(pedido("RETIRADA", null, null,
                                "\"itens\":[{\"produtoCodigo\":\"P03\",\"quantidade\":2}]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].produtoCodigo").value("P03"))
                .andExpect(jsonPath("$.totalCentavos").value(1200));

        // 8: cozinha -> pronto -> fila do Rui (retirada fica fora; 103 também)
        mvc.perform(get("/api/filas/cozinha")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.numero==" + retirada + ")]").isNotEmpty());
        avancar(entrega, "EM_PREPARO");
        avancar(retirada, "EM_PREPARO");
        avancar(entrega, "PRONTO");
        avancar(retirada, "PRONTO");
        mvc.perform(get("/api/filas/cozinha"))
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")]").isEmpty());
        mvc.perform(get("/api/filas/entregas")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.numero==" + retirada + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.numero==103)]").isEmpty());

        // 9: cancelar sem motivo é bloqueado; com motivo funciona e o pedido segue consultável
        mvc.perform(post("/api/pedidos/" + manual + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        mvc.perform(get("/api/pedidos/" + manual)).andExpect(jsonPath("$.situacao").value("CONFIRMADO"));
        mvc.perform(post("/api/pedidos/" + manual + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"cliente desistiu\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("CANCELADO"));
        mvc.perform(get("/api/pedidos/" + manual))
                .andExpect(jsonPath("$.motivoCancelamento").value("cliente desistiu"));

        // 10: pedido inexistente
        mvc.perform(get("/api/pedidos/999999")).andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.detalhe").value("Pedido não encontrado."));

        // 11: mudar o preço não altera o pedido confirmado, mas vale para o novo
        mvc.perform(put("/api/produtos/P02").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Cappuccino\",\"categoria\":\"Bebidas\",\"preco\":\"15,00\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/pedidos/" + entrega))
                .andExpect(jsonPath("$.itens[?(@.produtoCodigo=='P02')].precoUnitarioCentavos").value(1200))
                .andExpect(jsonPath("$.totalCentavos").value(3700));
        long novo = criar(pedido("ENTREGA", "01001000", "Praça da Sé", ITENS_37));
        mvc.perform(post("/api/pedidos/" + novo + "/confirmar"))
                .andExpect(jsonPath("$.totalCentavos").value(4300));
        mvc.perform(get("/api/pedidos/101")).andExpect(jsonPath("$.totalCentavos").value(3500));
    }
}
