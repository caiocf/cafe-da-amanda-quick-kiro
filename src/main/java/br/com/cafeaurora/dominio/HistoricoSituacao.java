package br.com.cafeaurora.dominio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
/** Uma entrada do histórico de situações de um pedido. Instante gravado em UTC; imutável depois de criada. */
@Entity
@Table(name = "historico_situacao")
public class HistoricoSituacao {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_numero", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_historico_pedido"))
    private Pedido pedido;
    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, updatable = false)
    private Situacao situacao;
    @Column(name = "registrado_em", nullable = false, updatable = false)
    private Instant registradoEm;
    protected HistoricoSituacao() {
        // exigido pelo JPA
    }
    public HistoricoSituacao(Pedido pedido, Situacao situacao, Instant registradoEm) {
        this.pedido = pedido;
        this.situacao = situacao;
        this.registradoEm = registradoEm;
    }
    public Long getId() {
        return id;
    }
    public Pedido getPedido() {
        return pedido;
    }
    public Situacao getSituacao() {
        return situacao;
    }
    public Instant getRegistradoEm() {
        return registradoEm;
    }
}
