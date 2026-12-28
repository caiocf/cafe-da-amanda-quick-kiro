import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  PedidoCozinha,
  PedidoDetalhe,
  ROTULO_MODALIDADE,
  ROTULO_PAGAMENTO,
  SITUACOES,
  Situacao,
  cancelarPedido,
  filaCozinha,
  listarPedidos,
  mudarSituacao,
  obterPedido,
  rotuloSituacao,
} from '../apiAcompanhamento';
import { formatarReais } from '../formatarReais';

const SEM_CANCELAR = ['CANCELADO', 'ENTREGUE', 'RETIRADO'];

function enderecoTexto(p: PedidoDetalhe): string {
  const cidade = [p.cidade, p.uf].filter(Boolean).join('/');
  return [p.rua, p.numeroEndereco, p.complemento, p.bairro, cidade, p.cep ? `CEP ${p.cep}` : '']
    .filter((x) => x && String(x).trim())
    .join(', ');
}

function formatarInstante(iso: string): string {
  const d = new Date(iso);
  return isNaN(d.getTime()) ? iso : d.toLocaleString('pt-BR');
}

function PedidosVisao() {
  const [numeroBusca, setNumeroBusca] = useState('');
  const [situacao, setSituacao] = useState('');
  const [modalidade, setModalidade] = useState('');
  const [lista, setLista] = useState<PedidoDetalhe[]>([]);
  const [detalhe, setDetalhe] = useState<PedidoDetalhe | null>(null);
  const [erro, setErro] = useState('');
  const [cancelando, setCancelando] = useState(false);
  const [motivo, setMotivo] = useState('');
  const [erroMotivo, setErroMotivo] = useState('');

  const carregar = useCallback(async () => {
    try {
      setLista(await listarPedidos(situacao, modalidade));
      setErro('');
    } catch (e) {
      setErro((e as Error).message);
    }
  }, [situacao, modalidade]);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  async function abrir(numero: number) {
    try {
      setDetalhe(await obterPedido(numero));
      setErro('');
      setCancelando(false);
      setMotivo('');
      setErroMotivo('');
    } catch (e) {
      setDetalhe(null);
      setErro((e as Error).message);
    }
  }

  async function buscar(e: FormEvent) {
    e.preventDefault();
    const n = Number(numeroBusca.trim());
    if (!numeroBusca.trim() || !Number.isInteger(n) || n <= 0) {
      setDetalhe(null);
      setErro('Pedido não encontrado.');
      return;
    }
    try {
      setDetalhe(await obterPedido(n));
      setErro('');
      setCancelando(false);
    } catch {
      setDetalhe(null);
      setErro('Pedido não encontrado.');
    }
  }

  async function marcarRetirado() {
    if (!detalhe) return;
    try {
      await mudarSituacao(detalhe.numero, 'RETIRADO');
      await abrir(detalhe.numero);
      await carregar();
    } catch (e) {
      setErro((e as Error).message);
    }
  }

  async function confirmarCancelamento(e: FormEvent) {
    e.preventDefault();
    if (!detalhe) return;
    if (!motivo.trim()) {
      setErroMotivo('Informe o motivo do cancelamento.');
      return;
    }
    try {
      await cancelarPedido(detalhe.numero, motivo.trim());
      await abrir(detalhe.numero);
      await carregar();
    } catch (err) {
      setErro((err as Error).message);
    }
  }

  return (
    <div>
      <form onSubmit={buscar} className="filtros">
        <label>
          Número do pedido
          <input value={numeroBusca} onChange={(e) => setNumeroBusca(e.target.value)} />
        </label>
        <button type="submit">Buscar</button>
        <label>
          Situação
          <select value={situacao} onChange={(e) => setSituacao(e.target.value)}>
            <option value="">Todas</option>
            {SITUACOES.map((s) => (
              <option key={s} value={s}>
                {rotuloSituacao(s)}
              </option>
            ))}
          </select>
        </label>
        <label>
          Modalidade
          <select value={modalidade} onChange={(e) => setModalidade(e.target.value)}>
            <option value="">Todas</option>
            <option value="ENTREGA">Entrega</option>
            <option value="RETIRADA">Retirada</option>
          </select>
        </label>
      </form>
      {erro && <p role="alert" className="erro">{erro}</p>}

      <table>
        <caption>Pedidos</caption>
        <thead>
          <tr>
            <th>Número</th>
            <th>Situação</th>
            <th>Modalidade</th>
            <th>Total</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          {lista.map((p) => (
            <tr key={p.numero}>
              <td>{p.numero}</td>
              <td>{rotuloSituacao(p.situacao)}</td>
              <td>{p.modalidade ? ROTULO_MODALIDADE[p.modalidade] : '—'}</td>
              <td>{formatarReais(p.totalCentavos)}</td>
              <td>
                <button onClick={() => void abrir(p.numero)} aria-label={`Ver pedido ${p.numero}`}>
                  Ver
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {lista.length === 0 && !erro && <p>Nenhum pedido encontrado.</p>}

      {detalhe && (
        <section aria-label="Detalhe do pedido">
          <h3>Pedido {detalhe.numero}</h3>
          <p>Situação: {rotuloSituacao(detalhe.situacao)}</p>
          <p>Modalidade: {detalhe.modalidade ? ROTULO_MODALIDADE[detalhe.modalidade] : '—'}</p>
          {detalhe.clienteNome && <p>Cliente: {detalhe.clienteNome}</p>}
          {detalhe.telefone && <p>Telefone: {detalhe.telefone}</p>}
          {detalhe.pendencias && detalhe.pendencias.length > 0 && (
            <p role="alert" className="pendencias">
              <strong>Pendências:</strong> {detalhe.pendencias.join(', ')}
            </p>
          )}
          <table>
            <caption>Itens</caption>
            <thead>
              <tr>
                <th>Produto</th>
                <th>Qtd.</th>
                <th>Preço unitário</th>
                <th>Subtotal</th>
              </tr>
            </thead>
            <tbody>
              {detalhe.itens.map((i) => (
                <tr key={i.produtoCodigo}>
                  <td>{i.produtoNome}</td>
                  <td>{i.quantidade}</td>
                  <td>{formatarReais(i.precoUnitarioCentavos)}</td>
                  <td>{formatarReais(i.subtotalCentavos)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <p>Subtotal: {formatarReais(detalhe.subtotalCentavos)}</p>
          <p>Taxa de entrega: {formatarReais(detalhe.taxaEntregaCentavos)}</p>
          <p>
            <strong>Total: {formatarReais(detalhe.totalCentavos)}</strong>
          </p>
          <p>Pagamento: {detalhe.pagamento ? (ROTULO_PAGAMENTO[detalhe.pagamento] ?? detalhe.pagamento) : '—'}</p>
          {detalhe.observacoes && <p>Observações: {detalhe.observacoes}</p>}
          {detalhe.modalidade === 'ENTREGA' && enderecoTexto(detalhe) && (
            <p>Endereço: {enderecoTexto(detalhe)}</p>
          )}
          {detalhe.referencia && <p>Referência: {detalhe.referencia}</p>}
          {detalhe.motivoCancelamento && <p>Motivo do cancelamento: {detalhe.motivoCancelamento}</p>}
          {detalhe.historico && detalhe.historico.length > 0 && (
            <>
              <h4>Histórico</h4>
              <ul>
                {detalhe.historico.map((h, idx) => (
                  <li key={idx}>
                    {rotuloSituacao(h.situacao)} em {formatarInstante(h.registradoEm)}
                  </li>
                ))}
              </ul>
            </>
          )}

          {detalhe.modalidade === 'RETIRADA' && detalhe.situacao === 'PRONTO' && (
            <button onClick={() => void marcarRetirado()}>Marcar retirado</button>
          )}
          {!SEM_CANCELAR.includes(detalhe.situacao) && !cancelando && (
            <button onClick={() => setCancelando(true)}>Cancelar</button>
          )}
          {cancelando && (
            <form onSubmit={confirmarCancelamento}>
              <label>
                Motivo do cancelamento
                <input value={motivo} onChange={(e) => setMotivo(e.target.value)} />
              </label>
              {erroMotivo && <span role="alert" className="erro">{erroMotivo}</span>}
              <button type="submit">Confirmar cancelamento</button>
              <button type="button" onClick={() => setCancelando(false)}>
                Voltar
              </button>
            </form>
          )}
        </section>
      )}
    </div>
  );
}

function CozinhaVisao() {
  const [fila, setFila] = useState<PedidoCozinha[]>([]);
  const [erro, setErro] = useState('');

  const carregar = useCallback(async () => {
    try {
      setFila(await filaCozinha());
      setErro('');
    } catch (e) {
      setErro((e as Error).message);
    }
  }, []);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  async function avancar(numero: number, para: Situacao) {
    try {
      await mudarSituacao(numero, para);
      await carregar();
    } catch (e) {
      setErro((e as Error).message);
    }
  }

  return (
    <div>
      {erro && <p role="alert" className="erro">{erro}</p>}
      {fila.length === 0 && !erro && <p>Nenhum pedido na fila da cozinha.</p>}
      <ul className="fila">
        {fila.map((p) => (
          <li key={p.numero}>
            <h3>Pedido {p.numero}</h3>
            <p>Modalidade: {p.modalidade ? ROTULO_MODALIDADE[p.modalidade] : '—'}</p>
            <ul>
              {p.itens.map((i, idx) => (
                <li key={idx}>
                  {i.quantidade} × {i.produtoNome}
                </li>
              ))}
            </ul>
            {p.observacoes && <p>Observações: {p.observacoes}</p>}
            <button onClick={() => void avancar(p.numero, 'EM_PREPARO')}>Em preparo</button>
            <button onClick={() => void avancar(p.numero, 'PRONTO')}>Pronto</button>
          </li>
        ))}
      </ul>
    </div>
  );
}

export function AcompanhamentoPage() {
  const [visao, setVisao] = useState<'Pedidos' | 'Cozinha'>('Pedidos');
  return (
    <section>
      <h2>Acompanhamento</h2>
      <div role="tablist" aria-label="Visões">
        {(['Pedidos', 'Cozinha'] as const).map((v) => (
          <button
            key={v}
            role="tab"
            aria-selected={visao === v}
            className={visao === v ? 'aba ativa' : 'aba'}
            onClick={() => setVisao(v)}
          >
            {v}
          </button>
        ))}
      </div>
      {visao === 'Pedidos' ? <PedidosVisao /> : <CozinhaVisao />}
    </section>
  );
}
