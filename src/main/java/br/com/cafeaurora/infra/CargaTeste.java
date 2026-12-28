package br.com.cafeaurora.infra;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carga dos pedidos 101, 102 e 103 (19.1, 19.3, 19.4). Só existe no perfil {@code teste}, que usa
 * o arquivo H2 próprio. Insere os valores já gravados, sem passar por {@code Calculo}, e deixa a
 * sequência de números em 104. Roda depois da carga inicial, que cria P01 a P05.
 */
@Component
@Profile("teste")
@Order(2)
public class CargaTeste implements ApplicationRunner {

    static final long PRIMEIRO_NUMERO_LIVRE = 104;

    private record Item(String produto, int quantidade, long precoCentavos) {}

    private record Marco(String situacao, int minutosDepois) {}

    private final JdbcTemplate jdbc;

    public CargaTeste(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        carregarSeAusente();
    }

    /** Retorna verdadeiro se carregou. Não faz nada se já existe algum pedido de 101 a 103. */
    @Transactional
    public boolean carregarSeAusente() {
        Integer existentes = jdbc.queryForObject(
                "select count(*) from pedido where numero between 101 and 103", Integer.class);
        if (existentes != null && existentes > 0) {
            return false;
        }
        // Datas de documentos/06-pedidos-existentes.csv (o CSV não traz horário; mantidos 13h, 14h e 15h UTC).
        Instant base101 = Instant.parse("2026-12-12T13:00:00Z");
        Instant base102 = Instant.parse("2026-12-12T14:00:00Z");
        Instant base103 = Instant.parse("2026-12-20T15:00:00Z");

        inserir(101, "ENTREGA", "ENTREGUE", "PIX", "Cliente Teste 101", "11988880101",
                new String[] {"01001000", "Rua de Teste", "101", "Apto teste", "Centro de Teste",
                        "São Paulo", "SP", "Endereço fictício (dados de teste)"},
                500, 3000, 3500, base101,
                List.of(new Item("P02", 2, 1200), new Item("P03", 1, 600)),
                List.of(new Marco("CONFIRMADO", 0), new Marco("EM_PREPARO", 5), new Marco("PRONTO", 20),
                        new Marco("SAIU_PARA_ENTREGA", 25), new Marco("ENTREGUE", 55)));

        inserir(102, "RETIRADA", "RETIRADO", "DINHEIRO", "Cliente Teste 102", "11988880102",
                null, 0, 1600, 1600, base102,
                List.of(new Item("P01", 1, 700), new Item("P04", 1, 900)),
                List.of(new Marco("CONFIRMADO", 0), new Marco("EM_PREPARO", 3), new Marco("PRONTO", 10),
                        new Marco("RETIRADO", 15)));

        inserir(103, "ENTREGA", "PRONTO", "DINHEIRO", "Cliente Teste 103", null,
                null, 700, 2400, 3100, base103,
                List.of(new Item("P02", 1, 1200), new Item("P03", 2, 600)),
                List.of(new Marco("CONFIRMADO", 0), new Marco("EM_PREPARO", 4), new Marco("PRONTO", 18)));

        jdbc.execute("alter sequence pedido_numero_seq restart with " + PRIMEIRO_NUMERO_LIVRE);
        return true;
    }

    private void inserir(long numero, String modalidade, String situacao, String pagamento, String nome,
            String telefone, String[] endereco, long taxa, long subtotal, long total, Instant criadoEm,
            List<Item> itens, List<Marco> historico) {
        String cep = endereco == null ? null : endereco[0];
        jdbc.update("insert into pedido (numero, situacao, modalidade, cliente_nome, telefone, pagamento,"
                + " observacoes, cep, rua, numero_endereco, complemento, bairro, cidade, uf, referencia,"
                + " taxa_entrega_centavos, subtotal_centavos, total_centavos, criado_em)"
                + " values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                numero, situacao, modalidade, nome, telefone, pagamento, "Pedido de teste " + numero,
                cep, endereco == null ? null : endereco[1], endereco == null ? null : endereco[2],
                endereco == null ? null : endereco[3], endereco == null ? null : endereco[4],
                endereco == null ? null : endereco[5], endereco == null ? null : endereco[6],
                endereco == null ? null : endereco[7], taxa, subtotal, total, utc(criadoEm));
        for (Item item : itens) {
            jdbc.update("insert into item_pedido (pedido_numero, produto_codigo, quantidade,"
                    + " preco_unitario_centavos) values (?,?,?,?)",
                    numero, item.produto(), item.quantidade(), item.precoCentavos());
        }
        for (Marco marco : historico) {
            jdbc.update("insert into historico_situacao (pedido_numero, situacao, registrado_em)"
                    + " values (?,?,?)",
                    numero, marco.situacao(), utc(criadoEm.plusSeconds(marco.minutosDepois() * 60L)));
        }
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }
}
