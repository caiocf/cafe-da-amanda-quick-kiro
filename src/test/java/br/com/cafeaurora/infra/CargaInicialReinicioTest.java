package br.com.cafeaurora.infra;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.CatalogoServico;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Requisitos 2.1 a 2.3: reiniciar o contexto não recarrega a carga inicial. Usa arquivo temporário. */
class CargaInicialReinicioTest {

    @TempDir
    Path pasta;

    private ConfigurableApplicationContext subir() {
        return new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:file:" + pasta.resolve("aurora-reinicio"));
    }

    @Test
    void reinicioNaoRecarregaProdutosNemCriaPedidos() {
        try (ConfigurableApplicationContext ctx = subir()) {
            var catalogo = ctx.getBean(CatalogoServico.class);
            assertThat(catalogo.buscar("")).hasSize(5);
            catalogo.editar("P01", "Espresso duplo", "Bebidas", "8,00", true);
            catalogo.desativar("P02");
            catalogo.cadastrar("Suco", "Bebidas", "8,50");
        }
        try (ConfigurableApplicationContext ctx = subir()) {
            var catalogo = ctx.getBean(CatalogoServico.class);
            assertThat(catalogo.buscar("")).hasSize(6);
            assertThat(catalogo.obter("P01").getNome()).isEqualTo("Espresso duplo");
            assertThat(catalogo.obter("P01").getPreco().centavos()).isEqualTo(800);
            assertThat(catalogo.obter("P02").isDisponivel()).isFalse();
            var jdbc = ctx.getBean(JdbcTemplate.class);
            Integer pedidos = jdbc.queryForObject(
                    "select count(*) from pedido",
                    Integer.class);
            assertThat(pedidos).isZero();
        }
    }
}
