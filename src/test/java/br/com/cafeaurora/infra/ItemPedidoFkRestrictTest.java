package br.com.cafeaurora.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** A chave item_pedido.produto_codigo -> produto não permite apagar produto referenciado (1.4). */
class ItemPedidoFkRestrictTest {

    @TempDir
    Path pasta;

    @Test
    void produtoReferenciadoPorItemNaoPodeSerApagado() {
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=jdbc:h2:file:" + pasta.resolve("aurora-fk"))) {
            JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);
            jdbc.update("insert into pedido (numero, situacao, modalidade, criado_em) "
                    + "values (1, 'RASCUNHO', 'RETIRADA', current_timestamp)");
            jdbc.update("insert into item_pedido (pedido_numero, produto_codigo, quantidade) values (1, 'P01', 1)");
            assertThatThrownBy(() -> jdbc.update("delete from produto where codigo = 'P01'"))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(jdbc.queryForObject("select count(*) from produto where codigo = 'P01'", Integer.class))
                    .isEqualTo(1);
        }
    }
}
