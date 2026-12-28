package br.com.cafeaurora.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/**
 * Cenários de aceite 6, 8, 9 e 10 (fluxo, filas, cancelamento e pedido inexistente).
 * Valida: Requisitos 12.4, 12.5, 12.6, 13.4, 14.5, 15.3, 15.6, 16.2, 16.6.
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:cenarios-fluxo-api")
@AutoConfigureMockMvc
@Transactional
class CenariosAceiteFluxoApiTest {

    @Autowired
    MockMvc mvc;

    private static final String PROBLEM = "application/problem+json";
    private static final String ENTREGA = """
            {"modalidade":"ENTREGA","pagamento":"PIX","clienteNome":"Bia","observacoes":"sem açúcar",
             "telefone":"(11) 91234-5678",
             "endereco":{"cep":"01310100","rua":"Avenida Paulista","numeroEndereco":"1000",
                         "bairro":"Bela Vista","cidade":"São Paulo","uf":"SP","referencia":"portão azul"},
             "itens":[{"produtoCodigo":"P01","quantidade":2}]}""";
    private static final String RETIRADA = """
            {"modalidade":"RETIRADA","pagamento":"DINHEIRO","clienteNome":"Caio",
             "telefone":"11912345678","itens":[{"produtoCodigo":"P01","quantidade":1}]}""";

    private long confirmado(String corpo) throws Exception {
        String resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long n = JsonPath.<Number>read(resp, "$.numero").longValue();
        mvc.perform(post("/api/pedidos/" + n + "/confirmar")).andExpect(status().isOk());
        return n;
    }

    private void avancar(long n, String para) throws Exception {
        mvc.perform(post("/api/pedidos/" + n + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"" + para + "\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value(para));
    }

    @Test
    void cenario6EntregaSemTelefoneEFicaForaDaFilaENaoSai() throws Exception {
        long n = confirmado(ENTREGA);
        mvc.perform(patch("/api/pedidos/" + n + "/contato").contentType(MediaType.APPLICATION_JSON)
                .content("{\"telefone\":\" \"}")).andExpect(status().isOk());
        avancar(n, "EM_PREPARO");
        avancar(n, "PRONTO");

        mvc.perform(get("/api/filas/entregas")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + n + ")]").isEmpty());
        mvc.perform(post("/api/pedidos/" + n + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"SAIU_PARA_ENTREGA\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        mvc.perform(get("/api/pedidos/" + n)).andExpect(jsonPath("$.situacao").value("PRONTO"));
    }

    @Test
    void cenario8FluxoDaCozinhaAteAEntregaEApenasEntregaVaiAoRui() throws Exception {
        long entrega = confirmado(ENTREGA);
        long retirada = confirmado(RETIRADA);

        mvc.perform(get("/api/filas/cozinha")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")].modalidade").value("ENTREGA"))
                .andExpect(jsonPath("$[?(@.numero==" + retirada + ")].modalidade").value("RETIRADA"));
        mvc.perform(get("/api/filas/entregas"))
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")]").isEmpty());

        avancar(entrega, "EM_PREPARO");
        avancar(retirada, "EM_PREPARO");
        avancar(entrega, "PRONTO");
        avancar(retirada, "PRONTO");

        mvc.perform(get("/api/filas/cozinha"))
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.numero==" + retirada + ")]").isEmpty());
        mvc.perform(get("/api/filas/entregas")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.numero==" + retirada + ")]").isEmpty());

        // retirada não pode virar entrega e entrega não pode ser "retirada"
        mvc.perform(post("/api/pedidos/" + retirada + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"SAIU_PARA_ENTREGA\"}")).andExpect(status().isConflict());
        mvc.perform(post("/api/pedidos/" + entrega + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"ENTREGUE\"}")).andExpect(status().isConflict());

        avancar(entrega, "SAIU_PARA_ENTREGA");
        mvc.perform(get("/api/filas/entregas"))
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")].situacao").value("SAIU_PARA_ENTREGA"));
        avancar(entrega, "ENTREGUE");
        avancar(retirada, "RETIRADO");
        mvc.perform(get("/api/filas/entregas"))
                .andExpect(jsonPath("$[?(@.numero==" + entrega + ")]").isEmpty());
    }

    @Test
    void cenario9CancelarSemMotivoBloqueadoComMotivoSomeDasFilasEContinuaNaBusca() throws Exception {
        long n = confirmado(ENTREGA);
        avancar(n, "EM_PREPARO");
        avancar(n, "PRONTO");

        for (String motivo : new String[] {"", "   "}) {
            mvc.perform(post("/api/pedidos/" + n + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"motivo\":\"" + motivo + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        }
        mvc.perform(post("/api/pedidos/" + n + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/pedidos/" + n)).andExpect(jsonPath("$.situacao").value("PRONTO"));
        mvc.perform(get("/api/filas/entregas"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")]").isNotEmpty());

        mvc.perform(post("/api/pedidos/" + n + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"cliente desistiu\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("CANCELADO"));

        mvc.perform(get("/api/filas/entregas"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")]").isEmpty());
        mvc.perform(get("/api/filas/cozinha"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")]").isEmpty());
        mvc.perform(get("/api/pedidos/" + n)).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CANCELADO"))
                .andExpect(jsonPath("$.motivoCancelamento").value("cliente desistiu"));
        mvc.perform(get("/api/pedidos?situacao=CANCELADO"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")]").isNotEmpty());
    }

    @Test
    void cancelarRascunhoComMotivoDevolve200ESegueConsultavel() throws Exception {
        String resp = mvc.perform(post("/api/pedidos").contentType(MediaType.APPLICATION_JSON).content(ENTREGA))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long n = JsonPath.<Number>read(resp, "$.numero").longValue();

        mvc.perform(post("/api/pedidos/" + n + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"cliente desistiu\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CANCELADO"));

        mvc.perform(get("/api/pedidos/" + n)).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CANCELADO"))
                .andExpect(jsonPath("$.motivoCancelamento").value("cliente desistiu"))
                .andExpect(jsonPath("$.historico[-1:].situacao").value("CANCELADO"));
        mvc.perform(get("/api/pedidos?situacao=CANCELADO")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + n + ")]").isNotEmpty());
    }

    @Test
    void cenario10PedidoInexistenteDevolvePedidoNaoEncontrado() throws Exception {
        mvc.perform(get("/api/pedidos/999999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.detalhe").value("Pedido não encontrado."));
        mvc.perform(post("/api/pedidos/999999/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"x\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detalhe").value("Pedido não encontrado."));
    }
}
