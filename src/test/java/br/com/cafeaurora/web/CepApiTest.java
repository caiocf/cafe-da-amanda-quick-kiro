package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** ViaCEP simulado por servidor HTTP local. Nenhuma chamada real. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:cep-api")
@AutoConfigureMockMvc
class CepApiTest {
    private static final AtomicInteger CHAMADAS = new AtomicInteger();
    private static final HttpServer SERVIDOR = iniciar();

    private static HttpServer iniciar() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/ws/", ex -> {
                CHAMADAS.incrementAndGet();
                String cep = ex.getRequestURI().getPath().split("/")[2];
                int status = 200;
                String corpo;
                switch (cep) {
                    case "01001000" -> corpo = "{\"cep\":\"01001-000\",\"logradouro\":\"Praça da Sé\","
                            + "\"bairro\":\"Sé\",\"localidade\":\"São Paulo\",\"uf\":\"SP\"}";
                    case "99999999" -> corpo = "{\"erro\":true}";
                    case "50000000" -> {
                        status = 500;
                        corpo = "{}";
                    }
                    case "60000000" -> {
                        try {
                            Thread.sleep(3000);
                        } catch (InterruptedException ignorada) {
                            Thread.currentThread().interrupt();
                        }
                        corpo = "{}";
                    }
                    default -> corpo = "<html>";
                }
                byte[] b = corpo.getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
                try {
                    ex.sendResponseHeaders(status, b.length);
                    ex.getResponseBody().write(b);
                } catch (java.io.IOException ignorada) {
                    // cliente já desistiu (timeout)
                } finally {
                    ex.close();
                }
            });
            s.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r);
                t.setDaemon(true);
                return t;
            }));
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

    @Autowired
    MockMvc mvc;

    @Test
    void sucessoDevolveEndereco() throws Exception {
        mvc.perform(get("/api/cep/01001000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cep").value("01001000"))
                .andExpect(jsonPath("$.rua").value("Praça da Sé"))
                .andExpect(jsonPath("$.bairro").value("Sé"))
                .andExpect(jsonPath("$.cidade").value("São Paulo"))
                .andExpect(jsonPath("$.uf").value("SP"));
    }

    @Test
    void cepInvalidoNaoConsultaViaCep() throws Exception {
        int antes = CHAMADAS.get();
        for (String cep : new String[] {"1234567", "123456789", "0100100a", "01001-00"}) {
            mvc.perform(get("/api/cep/" + cep))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.detalhe").value("O CEP deve ter 8 dígitos."));
        }
        org.junit.jupiter.api.Assertions.assertEquals(antes, CHAMADAS.get());
    }

    @Test
    void naoEncontradoDevolve404() throws Exception {
        mvc.perform(get("/api/cep/99999999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detalhe").value("Não foi possível buscar o CEP. Digite o endereço."));
    }

    @Test
    void erroDoViaCepDevolve502() throws Exception {
        mvc.perform(get("/api/cep/50000000"))
                .andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detalhe").value("Não foi possível buscar o CEP. Digite o endereço."));
    }

    @Test
    void tempoEsgotadoDevolve502() throws Exception {
        mvc.perform(get("/api/cep/60000000"))
                .andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"));
    }

    @Test
    void respostaNaoJsonDevolve502() throws Exception {
        mvc.perform(get("/api/cep/12345678")).andExpect(status().isBadGateway());
    }
}
