package br.com.cafeaurora.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cafeaurora.aplicacao.PedidoServico;
import br.com.cafeaurora.dominio.Calculo;
import br.com.cafeaurora.dominio.Pedido;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Requisitos 19.1 a 19.5: pedidos de teste 101 a 103 no perfil teste, valores gravados preservados
 * e 103 com pendências fora da fila de Entregas. Usa H2 em memória.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:carga-teste-api")
@AutoConfigureMockMvc
@ActiveProfiles("teste")
class CargaTesteApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    PedidoServico servico;

    private static Properties carregar(String nome) throws IOException {
        Properties p = new Properties();
        try (InputStream in = new ClassPathResource(nome).getInputStream()) {
            p.load(in);
        }
        return p;
    }

    @Test
    void perfisUsamArquivosH2Distintos() throws IOException {
        String padrao = carregar("application.properties").getProperty("spring.datasource.url");
        String teste = carregar("application-teste.properties").getProperty("spring.datasource.url");
        assertThat(padrao).startsWith("jdbc:h2:file:");
        assertThat(teste).startsWith("jdbc:h2:file:");
        assertThat(teste).isNotEqualTo(padrao);
    }

    @Test
    void pedido101MantemTaxaGravadaDeCincoReaisComConstanteEmSeteReais() throws Exception {
        assertThat(Calculo.TAXA_ENTREGA.centavos()).isEqualTo(700);
        mvc.perform(get("/api/pedidos/101"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taxaEntregaCentavos").value(500))
                .andExpect(jsonPath("$.totalCentavos").value(3500));
    }

    @Test
    void pedido103FicaForaDaFilaEntregasEAparecePendenciasDeTelefoneEEndereco() throws Exception {
        assertThat(servico.filaEntregas()).extracting(Pedido::getNumero).doesNotContain(103L);
        mvc.perform(get("/api/filas/entregas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero == 103)]").isEmpty());
        mvc.perform(get("/api/pedidos/103"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("PRONTO"))
                .andExpect(jsonPath("$.pendencias[0]").value("telefone"))
                .andExpect(jsonPath("$.pendencias[?(@ == 'rua')]").isNotEmpty());
    }

    @Test
    void pedidosDeTesteUsamAsDatasDoCsv() {
        assertThat(servico.obter(101).getCriadoEm().toString()).startsWith("2026-12-12");
        assertThat(servico.obter(102).getCriadoEm().toString()).startsWith("2026-12-12");
        assertThat(servico.obter(103).getCriadoEm().toString()).startsWith("2026-12-20");
    }

    @Test
    void pedidos101a103PresentesNoPerfilTeste() throws Exception {
        mvc.perform(get("/api/pedidos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero == 101)]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.numero == 102)]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.numero == 103)]").isNotEmpty());
    }
}
