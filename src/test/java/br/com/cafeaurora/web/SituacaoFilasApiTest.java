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

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:situacao-filas-api")
@AutoConfigureMockMvc
@Transactional
class SituacaoFilasApiTest {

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
    void avancaPeloFluxoEMostraHistorico() throws Exception {
        long n = confirmado(RETIRADA);
        avancar(n, "EM_PREPARO");
        avancar(n, "PRONTO");
        avancar(n, "RETIRADO");
        mvc.perform(get("/api/pedidos/" + n))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.historico.length()").value(4))
                .andExpect(jsonPath("$.historico[0].situacao").value("CONFIRMADO"))
                .andExpect(jsonPath("$.historico[3].situacao").value("RETIRADO"))
                .andExpect(jsonPath("$.historico[3].registradoEm").exists())
                .andExpect(jsonPath("$.motivoCancelamento").doesNotExist());
    }

    @Test
    void recusaPularRetrocederECorpoInvalido() throws Exception {
        long n = confirmado(RETIRADA);
        mvc.perform(post("/api/pedidos/" + n + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"PRONTO\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        mvc.perform(post("/api/pedidos/" + n + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"VOANDO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        mvc.perform(post("/api/pedidos/999999/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"EM_PREPARO\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
    }

    @Test
    void entregaIncompletaNaoSaiParaEntrega() throws Exception {
        long n = confirmado(ENTREGA);
        mvc.perform(patch("/api/pedidos/" + n + "/contato").contentType(MediaType.APPLICATION_JSON)
                .content("{\"endereco\":{\"rua\":\" \"}}")).andExpect(status().isOk());
        avancar(n, "EM_PREPARO");
        avancar(n, "PRONTO");
        mvc.perform(post("/api/pedidos/" + n + "/situacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"para\":\"SAIU_PARA_ENTREGA\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM))
                .andExpect(jsonPath("$.pendencias").isArray());
    }

    @Test
    void cancelaComMotivoERecusaSemMotivoOuDepoisDeSair() throws Exception {
        long n = confirmado(RETIRADA);
        mvc.perform(post("/api/pedidos/" + n + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
        mvc.perform(post("/api/pedidos/" + n + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"cliente desistiu\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("CANCELADO"));
        mvc.perform(get("/api/pedidos/" + n))
                .andExpect(jsonPath("$.motivoCancelamento").value("cliente desistiu"))
                .andExpect(jsonPath("$.historico[1].situacao").value("CANCELADO"));
        mvc.perform(post("/api/pedidos/" + n + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"de novo\"}"))
                .andExpect(status().isConflict());

        long pronto = confirmado(RETIRADA);
        avancar(pronto, "EM_PREPARO");
        avancar(pronto, "PRONTO");
        avancar(pronto, "RETIRADO");
        mvc.perform(post("/api/pedidos/" + pronto + "/cancelar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"tarde\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
    }

    @Test
    void listaComFiltrosSemConflitarComNumero() throws Exception {
        long a = confirmado(RETIRADA);
        long b = confirmado(ENTREGA);
        avancar(b, "EM_PREPARO");
        mvc.perform(get("/api/pedidos?situacao=EM_PREPARO&modalidade=ENTREGA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + b + ")]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.numero==" + a + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.situacao!='EM_PREPARO')]").isEmpty());
        mvc.perform(get("/api/pedidos")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + a + ")]").isNotEmpty());
        mvc.perform(get("/api/pedidos?situacao=XYZ"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM));
    }

    @Test
    void filaDaCozinhaTrazCamposDeExibicao() throws Exception {
        long n = confirmado(ENTREGA);
        mvc.perform(get("/api/filas/cozinha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].modalidade").value("ENTREGA"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].observacoes").value("sem açúcar"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].itens.length()").value(1))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].itens[*].quantidade").value(2))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].itens[*].produtoNome").isNotEmpty());
        avancar(n, "EM_PREPARO");
        avancar(n, "PRONTO");
        mvc.perform(get("/api/filas/cozinha"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")]").isEmpty());
    }

    @Test
    void filaDeEntregasTrazCamposDeExibicao() throws Exception {
        long retirada = confirmado(RETIRADA);
        long n = confirmado(ENTREGA);
        avancar(n, "EM_PREPARO");
        avancar(n, "PRONTO");
        avancar(retirada, "EM_PREPARO");
        avancar(retirada, "PRONTO");
        mvc.perform(get("/api/filas/entregas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].clienteNome").value("Bia"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].telefone").value("(11) 91234-5678"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].referencia").value("portão azul"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].observacoes").value("sem açúcar"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].situacao").value("PRONTO"))
                .andExpect(jsonPath("$[?(@.numero==" + n + ")].endereco").isNotEmpty())
                .andExpect(jsonPath("$[?(@.numero==" + retirada + ")]").isEmpty());
    }
}
