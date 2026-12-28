package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:produto-controller")
@AutoConfigureMockMvc
@Transactional
class ProdutoControllerTest {

    @Autowired
    MockMvc mvc;

    private static final String PROBLEM = "application/problem+json";

    @Test
    void cadastraEBusca() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Pão de queijo\",\"categoria\":\"Salgado\",\"preco\":\"5,50\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.precoCentavos").value(550))
                .andExpect(jsonPath("$.disponivel").value(true));
        mvc.perform(get("/api/produtos").param("busca", "PAO DE QUE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Pão de queijo"));
    }

    @Test
    void precoInvalidoDevolve400ComCampo() throws Exception {
        mvc.perform(post("/api/produtos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"X\",\"categoria\":\"Y\",\"preco\":\"0\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.campos[0].campo").value("preco"))
                .andExpect(jsonPath("$.detalhe")
                        .value("Informe um preço maior que zero, com até duas casas decimais."));
    }

    @Test
    void produtoInexistenteDevolve404() throws Exception {
        mvc.perform(post("/api/produtos/P99/desativar"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        mvc.perform(put("/api/produtos/P99").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"X\",\"categoria\":\"Y\",\"preco\":\"1\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void desativaMantendoRegistroENaoExisteDelete() throws Exception {
        mvc.perform(post("/api/produtos/P01/desativar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponivel").value(false));
        mvc.perform(delete("/api/produtos/P01"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
    }
}
