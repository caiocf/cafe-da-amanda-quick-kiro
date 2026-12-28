package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cenários de aceite 2 (retirada sem endereço, R$ 30,00), 5 (CEP encontrado e falha de CEP com digitação
 * manual) e 6 (entrega sem telefone ou rua recusada com pendências; completar depois de confirmar).
 * ViaCEP simulado por servidor local, H2 em memória. Requisitos 6.3, 6.4, 7.2, 7.3, 7.4, 10.3, 10.4.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:cenarios-endereco")
@AutoConfigureMockMvc
@Transactional
class CenariosAceiteEnderecoApiTest {
    private static final HttpServer SERVIDOR = iniciar();

    private static HttpServer iniciar() {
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
                () -> "http://127.0.0.1:" + SERVIDOR.getAddress().getPort() + "/ws/{cep}/json/");
        r.add("aurora.viacep.timeout-ms", () -> "1500");
    }

    @AfterAll
    static void parar() {
        SERVIDOR.stop(0);
    }

    @Autowired MockMvc mvc;

    private static final String ITENS = "\"itens\":[{\"produtoCodigo\":\"P02\",\"quantidade\":2},"
            + "{\"produtoCodigo\":\"P03\",\"quantidade\":1}]";

    private long criar(String json) throws Exception {
        String resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(resp, "$.numero").longValue();
    }

    @Test
    void cenario2RetiradaSemEnderecoConfirmaPor30Reais() throws Exception {
        long numero = criar("{\"modalidade\":\"RETIRADA\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"telefone\":\"11912345678\"," + ITENS + "}");
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CONFIRMADO"))
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(0))
                .andExpect(jsonPath("$.totalCentavos").value(3000))
                .andExpect(jsonPath("$.pendencias.length()").value(0))
                .andExpect(jsonPath("$.rua").doesNotExist());
    }

    @Test
    void cenario5CepEncontradoPreencheEPedidoGravaOEndereco() throws Exception {
        String corpo = mvc.perform(get("/api/cep/01001000")).andExpect(status().isOk())
                .andExpect(jsonPath("$.rua").value("Praça da Sé"))
                .andExpect(jsonPath("$.cidade").value("São Paulo"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String rua = JsonPath.read(corpo, "$.rua");
        long numero = criar("{\"modalidade\":\"ENTREGA\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"telefone\":\"11912345678\",\"endereco\":{\"cep\":\"01001000\",\"rua\":\"" + rua + "\","
                + "\"numeroEndereco\":\"10\",\"bairro\":\"Sé\",\"cidade\":\"São Paulo\",\"uf\":\"SP\"}," + ITENS + "}");
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rua").value("Praça da Sé"))
                .andExpect(jsonPath("$.totalCentavos").value(3700));
    }

    @Test
    void cenario5FalhaDoCepPermiteDigitarEnderecoManualmente() throws Exception {
        mvc.perform(get("/api/cep/50000000"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detalhe").value("Não foi possível buscar o CEP. Digite o endereço."));
        long numero = criar("{\"modalidade\":\"ENTREGA\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"telefone\":\"11912345678\",\"endereco\":{\"cep\":\"50000000\",\"rua\":\"Rua Digitada\","
                + "\"numeroEndereco\":\"5\",\"bairro\":\"Centro\",\"cidade\":\"Recife\",\"uf\":\"PE\"}," + ITENS + "}");
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rua").value("Rua Digitada"))
                .andExpect(jsonPath("$.cidade").value("Recife"));
    }

    @Test
    void cenario6EntregaSemTelefoneOuRuaERecusadaECompletarDepoisPermite() throws Exception {
        long numero = criar("{\"modalidade\":\"ENTREGA\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"endereco\":{\"cep\":\"01001000\",\"numeroEndereco\":\"10\",\"bairro\":\"Sé\","
                + "\"cidade\":\"São Paulo\",\"uf\":\"SP\"}," + ITENS + "}");
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.pendencias[0]").value("telefone"))
                .andExpect(jsonPath("$.pendencias[1]").value("rua"))
                .andExpect(jsonPath("$.pendencias.length()").value(2));
        mvc.perform(get("/api/pedidos/" + numero)).andExpect(jsonPath("$.situacao").value("RASCUNHO"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/pedidos/" + numero)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefone\":\"11912345678\",\"endereco\":{\"rua\":\"Praça da Sé\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendencias.length()").value(0));
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CONFIRMADO"));
    }

    @Test
    void completarContatoDepoisDeConfirmarNaoMudaValoresNemItens() throws Exception {
        long numero = criar("{\"modalidade\":\"ENTREGA\",\"pagamento\":\"PIX\",\"clienteNome\":\"Bia\","
                + "\"telefone\":\"11912345678\",\"endereco\":{\"cep\":\"01001000\",\"rua\":\"Praça da Sé\","
                + "\"numeroEndereco\":\"10\",\"bairro\":\"Sé\",\"cidade\":\"São Paulo\",\"uf\":\"SP\"}," + ITENS + "}");
        mvc.perform(post("/api/pedidos/" + numero + "/confirmar")).andExpect(status().isOk());
        mvc.perform(patch("/api/pedidos/" + numero + "/contato").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"telefone\":\"1132345678\",\"endereco\":{\"complemento\":\"apto 3\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefone").value("1132345678"))
                .andExpect(jsonPath("$.complemento").value("apto 3"))
                .andExpect(jsonPath("$.totalCentavos").value(3700))
                .andExpect(jsonPath("$.itens.length()").value(2));
    }
}
