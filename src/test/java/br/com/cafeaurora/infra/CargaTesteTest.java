package br.com.cafeaurora.infra;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cafeaurora.aplicacao.PedidoServico;
import br.com.cafeaurora.aplicacao.PedidoServico.DadosRascunho;
import br.com.cafeaurora.aplicacao.PedidoServico.ItemEntrada;
import br.com.cafeaurora.dominio.Modalidade;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Requisitos 19.1 e 19.3: carga dos pedidos 101 a 103 só no perfil teste. Usa arquivos temporários. */
class CargaTesteTest {

    @TempDir
    Path pasta;

    private ConfigurableApplicationContext subir(String arquivo, String... perfis) {
        return new SpringApplicationBuilder(br.com.cafeaurora.AuroraApplication.class)
                .web(WebApplicationType.NONE)
                .profiles(perfis)
                .run("--spring.datasource.url=jdbc:h2:file:" + pasta.resolve(arquivo));
    }

    @Test
    void perfilTesteCarregaOs3PedidosComValoresGravadosECarregaUmaVez() {
        for (int i = 0; i < 2; i++) {
            try (ConfigurableApplicationContext ctx = subir("teste", "teste")) {
                JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);
                assertThat(jdbc.queryForObject("select count(*) from pedido", Integer.class)).isEqualTo(3);
                assertThat(jdbc.queryForObject("select count(*) from item_pedido", Integer.class)).isEqualTo(6);
                Map<String, Object> p101 = jdbc.queryForMap("select * from pedido where numero = 101");
                assertThat(p101.get("MODALIDADE")).isEqualTo("ENTREGA");
                assertThat(p101.get("SITUACAO")).isEqualTo("ENTREGUE");
                assertThat(p101.get("TAXA_ENTREGA_CENTAVOS")).isEqualTo(500L);
                assertThat(p101.get("SUBTOTAL_CENTAVOS")).isEqualTo(3000L);
                assertThat(p101.get("TOTAL_CENTAVOS")).isEqualTo(3500L);
                Map<String, Object> p102 = jdbc.queryForMap("select * from pedido where numero = 102");
                assertThat(p102.get("SITUACAO")).isEqualTo("RETIRADO");
                assertThat(p102.get("TAXA_ENTREGA_CENTAVOS")).isEqualTo(0L);
                assertThat(p102.get("TOTAL_CENTAVOS")).isEqualTo(1600L);
                Map<String, Object> p103 = jdbc.queryForMap("select * from pedido where numero = 103");
                assertThat(p103.get("SITUACAO")).isEqualTo("PRONTO");
                assertThat(p103.get("TAXA_ENTREGA_CENTAVOS")).isEqualTo(700L);
                assertThat(p103.get("SUBTOTAL_CENTAVOS")).isEqualTo(2400L);
                assertThat(p103.get("TOTAL_CENTAVOS")).isEqualTo(3100L);
                assertThat(p103.get("TELEFONE")).isNull();
                assertThat(p103.get("RUA")).isNull();
                assertThat(jdbc.queryForList(
                        "select situacao from historico_situacao where pedido_numero = 103 order by id",
                        String.class)).containsExactly("CONFIRMADO", "EM_PREPARO", "PRONTO");
            }
        }
    }

    @Test
    void proximoPedidoRecebeNumero104() {
        try (ConfigurableApplicationContext ctx = subir("seq", "teste")) {
            var servico = ctx.getBean(PedidoServico.class);
            var rascunho = servico.criarRascunho(new DadosRascunho(Modalidade.RETIRADA, null, null, null,
                    List.of(new ItemEntrada("P01", "1"))));
            assertThat(rascunho.getNumero()).isEqualTo(104L);
        }
    }

    @Test
    void perfilPadraoNaoCarregaPedidos() {
        try (ConfigurableApplicationContext ctx = subir("padrao")) {
            JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("select count(*) from pedido", Integer.class)).isZero();
            assertThat(ctx.getBeansOfType(CargaTeste.class)).isEmpty();
        }
    }
}
