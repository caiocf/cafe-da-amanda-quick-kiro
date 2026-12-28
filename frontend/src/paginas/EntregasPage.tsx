import { useCallback, useEffect, useState } from 'react';
import { listarFilaEntregas, mudarSituacaoEntrega, type PedidoEntrega } from '../apiEntregas';

const ROTULO: Record<string, string> = {
  PRONTO: 'Pronto',
  SAIU_PARA_ENTREGA: 'Saiu para entrega',
};

export function EntregasPage() {
  const [pedidos, setPedidos] = useState<PedidoEntrega[]>([]);
  const [carregando, setCarregando] = useState(true);
  const [erro, setErro] = useState('');
  const [ocupado, setOcupado] = useState<number | null>(null);

  const carregar = useCallback(async () => {
    try {
      setPedidos(await listarFilaEntregas());
      setErro('');
    } catch (e) {
      setErro(e instanceof Error ? e.message : 'Ocorreu um erro inesperado.');
    } finally {
      setCarregando(false);
    }
  }, []);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  async function mudar(numero: number, para: 'SAIU_PARA_ENTREGA' | 'ENTREGUE') {
    setOcupado(numero);
    try {
      await mudarSituacaoEntrega(numero, para);
      await carregar();
    } catch (e) {
      setErro(e instanceof Error ? e.message : 'Ocorreu um erro inesperado.');
    } finally {
      setOcupado(null);
    }
  }

  return (
    <section>
      <h2>Entregas</h2>
      {erro && <p role="alert">{erro}</p>}
      {carregando ? (
        <p>Carregando…</p>
      ) : pedidos.length === 0 ? (
        <p>Nenhuma entrega na fila.</p>
      ) : (
        <ul className="fila-entregas">
          {pedidos.map((p) => (
            <li key={p.numero}>
              <h3>Pedido {p.numero}</h3>
              <dl>
                <dt>Cliente</dt>
                <dd>{p.clienteNome ?? '—'}</dd>
                <dt>Telefone</dt>
                <dd>{p.telefone ?? '—'}</dd>
                <dt>Endereço</dt>
                <dd>{p.endereco || '—'}</dd>
                <dt>Referência</dt>
                <dd>{p.referencia || '—'}</dd>
                <dt>Observações</dt>
                <dd>{p.observacoes || '—'}</dd>
                <dt>Situação</dt>
                <dd>{ROTULO[p.situacao] ?? p.situacao}</dd>
              </dl>
              {p.situacao === 'PRONTO' && (
                <button disabled={ocupado === p.numero} onClick={() => mudar(p.numero, 'SAIU_PARA_ENTREGA')}>
                  Saiu para entrega
                </button>
              )}
              {p.situacao === 'SAIU_PARA_ENTREGA' && (
                <button disabled={ocupado === p.numero} onClick={() => mudar(p.numero, 'ENTREGUE')}>
                  Entregue
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
