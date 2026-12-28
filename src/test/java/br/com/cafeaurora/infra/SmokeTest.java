package br.com.cafeaurora.infra;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import br.com.cafeaurora.AuroraApplication;
import br.com.cafeaurora.aplicacao.CatalogoServico;
import br.com.cafeaurora.aplicacao.PedidoServico;
import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Modalidade;
import br.com.cafeaurora.dominio.Situacao;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Smoke: sem DELETE, sem login e publicação local (15.7, 18.1, 18.2, 18.3). */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:smoke")
@AutoConfigureMockMvc
class SmokeTest {
    @Autowired List<RequestMappingHandlerMapping> mapeamentos;
    @Autowired MockMvc mvc;

    @Test
    void nenhumaRotaDelete() {
        List<RequestMappingInfo> rotas = mapeamentos.stream()
                .flatMap(m -> m.getHandlerMethods().keySet().stream()).toList();
        assertThat(rotas).isNotEmpty();
        assertThat(rotas).noneMatch(r -> r.getMethodsCondition().getMethods().contains(RequestMethod.DELETE));
    }

    @Test
    void semLoginEAcessoSemCredenciais() throws Exception {
        assertThatThrownBy(() -> Class.forName("org.springframework.security.core.Authentication"))
                .isInstanceOf(ClassNotFoundException.class);
        mvc.perform(get("/api/produtos")).andExpect(status().isOk());
        mvc.perform(get("/api/pedidos")).andExpect(status().isOk());
    }

    @Test
    void composePublicaSomenteEmLocalhost() throws Exception {
        String compose = Files.readString(Path.of("docker-compose.yml"));
        assertThat(compose).contains("\"127.0.0.1:8082:8082\"");
    }

    @Test
    void pedidoEProdutoSobrevivemAoReinicio(@TempDir Path pasta) {
        String url = "--spring.datasource.url=jdbc:h2:file:" + pasta.resolve("aurora-smoke");
        long numero;
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(AuroraApplication.class)
                .web(WebApplicationType.NONE).run(url)) {
            ctx.getBean(CatalogoServico.class).cadastrar("Suco", "Bebidas", "8,50");
            var pedidos = ctx.getBean(PedidoServico.class);
            numero = pedidos.criarRascunho(new DadosRascunho(Modalidade.RETIRADA, null, "Ana", null,
                    List.of(new ItemEntrada("P01", "1")), "11912345678", null)).getNumero();
            pedidos.confirmar(numero);
        }
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(AuroraApplication.class)
                .web(WebApplicationType.NONE).run(url)) {
            assertThat(ctx.getBean(CatalogoServico.class).buscar("Suco")).hasSize(1);
            var pedido = ctx.getBean(PedidoServico.class).obter(numero);
            assertThat(pedido.getSituacao()).isEqualTo(Situacao.CONFIRMADO);
        }
    }
}
