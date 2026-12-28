package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import static org.assertj.core.api.Assertions.assertThat;

/** Catálogo pela API com carga inicial determinística (H2 em memória). Requisitos 1.2, 1.4, 2.1 a 2.3. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:catalogo-api")
@AutoConfigureMockMvc
@Transactional
class CatalogoApiTest {

    @Autowired MockMvc mvc;
    @Autowired RequestMappingHandlerMapping mapeamentos;

    @Test
    void listaCincoProdutosIniciaisComCroissantIndisponivel() throws Exception {
        mvc.perform(get("/api/produtos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].codigo").value("P01"))
                .andExpect(jsonPath("$[0].precoCentavos").value(700))
                .andExpect(jsonPath("$[1].nome").value("Cappuccino"))
                .andExpect(jsonPath("$[4].codigo").value("P05"))
                .andExpect(jsonPath("$[4].disponivel").value(false));
    }

    @Test
    void buscaCapAchaCappuccino() throws Exception {
        mvc.perform(get("/api/produtos").param("busca", "cap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nome").value("Cappuccino"));
    }

    @Test
    void desativarMantemProdutoNaLista() throws Exception {
        mvc.perform(post("/api/produtos/P01/desativar")).andExpect(status().isOk());
        mvc.perform(get("/api/produtos"))
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].disponivel").value(false));
    }

    @Test
    void deleteEmProdutosNaoExiste() throws Exception {
        mvc.perform(delete("/api/produtos/P01")).andExpect(status().isMethodNotAllowed());
        mvc.perform(delete("/api/produtos")).andExpect(status().isMethodNotAllowed());
        mvc.perform(get("/api/produtos")).andExpect(jsonPath("$.length()").value(5));
        List<String> rotasDelete = mapeamentos.getHandlerMethods().keySet().stream()
                .filter(i -> i.getMethodsCondition().getMethods().stream().anyMatch(m -> m.name().equals("DELETE")))
                .map(Object::toString).toList();
        assertThat(rotasDelete).noneMatch(r -> r.contains("/api/produtos"));
    }
}
