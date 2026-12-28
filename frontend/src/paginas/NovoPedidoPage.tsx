import { useEffect, useState } from 'react';
import {
  DadosPedido,
  Endereco,
  ErroApi,
  Modalidade,
  Pagamento,
  Pedido,
  Produto,
  buscarCep,
  completarContato,
  confirmarPedido,
  criarPedido,
  editarPedido,
  listarProdutos,
} from '../api';
import { formatarReais } from '../formatarReais';

interface ItemEdicao {
  produtoCodigo: string;
  nome: string;
  quantidade: string;
}

const ENDERECO_VAZIO: Endereco = {
  cep: '',
  rua: '',
  numeroEndereco: '',
  complemento: '',
  bairro: '',
  cidade: '',
  uf: '',
  referencia: '',
};
/** Rótulo de pendência devolvido pela API, ligado ao campo da tela. */
const CAMPO_DA_PENDENCIA: Record<string, string> = {
  telefone: 'telefone',
  CEP: 'cep',
  rua: 'rua',
  número: 'numeroEndereco',
  bairro: 'bairro',
  cidade: 'cidade',
  UF: 'uf',
};
const ROTULO_SITUACAO: Record<string, string> = {
  RASCUNHO: 'Rascunho',
  CONFIRMADO: 'Confirmado',
};

/** A tela só monta e envia os dados. Subtotal, taxa e total vêm da resposta da API. */
export function NovoPedidoPage() {
  const [disponiveis, setDisponiveis] = useState<Produto[]>([]);
  const [busca, setBusca] = useState('');
  const [nome, setNome] = useState('');
  const [modalidade, setModalidade] = useState<Modalidade | ''>('');
  const [pagamento, setPagamento] = useState<Pagamento | ''>('');
  const [observacoes, setObservacoes] = useState('');
  const [itens, setItens] = useState<ItemEdicao[]>([]);
  const [pedido, setPedido] = useState<Pedido | null>(null);
  const [erro, setErro] = useState('');
  const [aviso, setAviso] = useState('');
  const [telefone, setTelefone] = useState('');
  const [endereco, setEndereco] = useState<Endereco>(ENDERECO_VAZIO);
  const [pendencias, setPendencias] = useState<string[]>([]);
  const [avisosConfirmacao, setAvisosConfirmacao] = useState<string[]>([]);
  const [mensagemCep, setMensagemCep] = useState('');

  useEffect(() => {
    listarProdutos(busca)
      .then((lista) => {
        setDisponiveis(lista.filter((p) => p.disponivel));
        setErro('');
      })
      .catch((e: Error) => setErro(e.message));
  }, [busca]);

  const confirmado = pedido !== null && pedido.situacao !== 'RASCUNHO';

  const entrega = modalidade === 'ENTREGA';
  const faltando = new Set(pendencias.map((p) => CAMPO_DA_PENDENCIA[p]).filter(Boolean));
  function marca(campo: string) {
    return faltando.has(campo)
      ? { 'aria-invalid': true as const, className: 'pendente' }
      : {};
  }
  function alterarEndereco(campo: keyof Endereco, valor: string) {
    setEndereco((atual) => ({ ...atual, [campo]: valor }));
  }
  /** Só consulta com 8 dígitos. Preenche rua, bairro, cidade e UF; não toca nos demais campos. */
  async function consultarCep(cep: string) {
    const digitos = cep.replace(/\D/g, '');
    if (digitos.length !== 8) {
      setMensagemCep('Informe um CEP com 8 dígitos.');
      return;
    }
    try {
      const r = await buscarCep(digitos);
      setEndereco((atual) => ({
        ...atual,
        rua: r.rua ?? '',
        bairro: r.bairro ?? '',
        cidade: r.cidade ?? '',
        uf: r.uf ?? '',
      }));
      setMensagemCep('');
    } catch (e) {
      setMensagemCep(
        e instanceof Error ? e.message : 'Não foi possível consultar o CEP. Digite o endereço.',
      );
    }
  }
  function alterarCep(valor: string) {
    alterarEndereco('cep', valor);
    if (valor.replace(/\D/g, '').length === 8) void consultarCep(valor);
    else setMensagemCep('');
  }
  function dados(): DadosPedido {
    return {
      telefone,
      endereco: entrega ? endereco : undefined,
      modalidade: modalidade || null,
      pagamento: pagamento || null,
      clienteNome: nome,
      observacoes,
      itens: itens.map((i) => ({ produtoCodigo: i.produtoCodigo, quantidade: i.quantidade })),
    };
  }

  async function salvarContato() {
    if (!pedido) return;
    try {
      const salvo = await completarContato(pedido.numero, telefone, entrega ? endereco : undefined);
      setPedido(salvo);
      setPendencias(salvo.pendencias ?? []);
      setErro('');
      setAviso('Dados de contato salvos.');
    } catch (e) {
      mostrarErro(e);
    }
  }
  function mostrarErro(e: unknown) {
    if (e instanceof ErroApi) setPendencias(e.pendencias);
    setAviso('');
    setErro(e instanceof ErroApi || e instanceof Error ? e.message : 'Ocorreu um erro inesperado.');
  }

  function adicionar(p: Produto) {
    setItens((atual) => {
      const existente = atual.find((i) => i.produtoCodigo === p.codigo);
      if (existente) {
        return atual.map((i) =>
          i === existente ? { ...i, quantidade: String((Number(i.quantidade) || 0) + 1) } : i,
        );
      }
      return [...atual, { produtoCodigo: p.codigo, nome: p.nome, quantidade: '1' }];
    });
  }

  function alterarQuantidade(codigo: string, quantidade: string) {
    setItens(itens.map((i) => (i.produtoCodigo === codigo ? { ...i, quantidade } : i)));
  }

  function remover(codigo: string) {
    setItens(itens.filter((i) => i.produtoCodigo !== codigo));
  }

  async function gravar(): Promise<Pedido> {
    const salvo = pedido ? await editarPedido(pedido.numero, dados()) : await criarPedido(dados());
    setPedido(salvo);
    setPendencias(salvo.pendencias ?? []);
    setItens(
      salvo.itens.map((i) => ({
        produtoCodigo: i.produtoCodigo,
        nome: i.produtoNome,
        quantidade: String(i.quantidade),
      })),
    );
    return salvo;
  }

  async function salvarRascunho() {
    try {
      const salvo = await gravar();
      setErro('');
      setAviso(`Rascunho salvo com o número ${salvo.numero}.`);
    } catch (e) {
      mostrarErro(e);
    }
  }

  async function confirmar() {
    try {
      const salvo = await gravar();
      const final = await confirmarPedido(salvo.numero);
      setPedido(final);
      setPendencias(final.pendencias ?? []);
      setAvisosConfirmacao(final.avisos ?? []);
      setMensagemCep('');
      setErro('');
      setAviso(`Pedido ${final.numero} confirmado.`);
    } catch (e) {
      mostrarErro(e);
    }
  }

  function novoPedido() {
    setPedido(null);
    setItens([]);
    setNome('');
    setModalidade('');
    setPagamento('');
    setObservacoes('');
    setTelefone('');
    setEndereco(ENDERECO_VAZIO);
    setPendencias([]);
    setAvisosConfirmacao([]);
    setMensagemCep('');
    setErro('');
    setAviso('');
  }

  return (
    <section>
      <h2>Novo pedido</h2>
      {erro && (
        <p role="alert" className="erro">
          {erro}
        </p>
      )}
      {aviso && <p role="status">{aviso}</p>}
      {avisosConfirmacao.map((a) => (
        <p key={a} role="status" className="aviso-horario">
          {a}
        </p>
      ))}
      {pendencias.length > 0 && (
        <p role="alert" className="erro">
          Falta preencher: {pendencias.join(', ')}.
        </p>
      )}
      {pedido && (
        <p>
          Pedido número {pedido.numero} ({ROTULO_SITUACAO[pedido.situacao] ?? pedido.situacao})
        </p>
      )}

      <div className="formulario">
        <label>
          Nome do cliente
          <input value={nome} disabled={confirmado} onChange={(e) => setNome(e.target.value)} />
        </label>
        <label>
          Modalidade
          <select
            value={modalidade}
            disabled={confirmado}
            onChange={(e) => setModalidade(e.target.value as Modalidade | '')}
          >
            <option value="">Selecione</option>
            <option value="ENTREGA">Entrega</option>
            <option value="RETIRADA">Retirada</option>
          </select>
        </label>
        <label>
          Forma de pagamento
          <select
            value={pagamento}
            disabled={confirmado}
            onChange={(e) => setPagamento(e.target.value as Pagamento | '')}
          >
            <option value="">Selecione</option>
            <option value="DINHEIRO">Dinheiro</option>
            <option value="PIX">Pix</option>
            <option value="CARTAO">Cartão</option>
          </select>
        </label>
        <label>
          Telefone
          <input
            type="tel"
            value={telefone}
            onChange={(e) => setTelefone(e.target.value)}
            {...marca('telefone')}
          />
        </label>
        {entrega && (
          <fieldset className="endereco">
            <legend>Endereço de entrega</legend>
            <label>
              CEP
              <input
                inputMode="numeric"
                value={endereco.cep}
                onChange={(e) => alterarCep(e.target.value)}
                {...marca('cep')}
              />
            </label>
            <button type="button" onClick={() => void consultarCep(endereco.cep)}>
              Buscar CEP
            </button>
            {mensagemCep && !confirmado && (
              <p role="status" className="erro-campo">
                {mensagemCep}
              </p>
            )}
            <label>
              Rua
              <input value={endereco.rua} onChange={(e) => alterarEndereco('rua', e.target.value)} {...marca('rua')} />
            </label>
            <label>
              Número
              <input
                value={endereco.numeroEndereco}
                onChange={(e) => alterarEndereco('numeroEndereco', e.target.value)}
                {...marca('numeroEndereco')}
              />
            </label>
            <label>
              Complemento
              <input value={endereco.complemento} onChange={(e) => alterarEndereco('complemento', e.target.value)} />
            </label>
            <label>
              Bairro
              <input value={endereco.bairro} onChange={(e) => alterarEndereco('bairro', e.target.value)} {...marca('bairro')} />
            </label>
            <label>
              Cidade
              <input value={endereco.cidade} onChange={(e) => alterarEndereco('cidade', e.target.value)} {...marca('cidade')} />
            </label>
            <label>
              UF
              <input value={endereco.uf} maxLength={2} onChange={(e) => alterarEndereco('uf', e.target.value)} {...marca('uf')} />
            </label>
            <label>
              Referência
              <input value={endereco.referencia} onChange={(e) => alterarEndereco('referencia', e.target.value)} />
            </label>
          </fieldset>
        )}
        <label>
          Observações
          <textarea
            value={observacoes}
            disabled={confirmado}
            onChange={(e) => setObservacoes(e.target.value)}
          />
        </label>
      </div>

      {!confirmado && (
        <>
          <h3>Produtos disponíveis</h3>
          <label className="busca">
            Buscar produto
            <input
              type="search"
              value={busca}
              onChange={(e) => setBusca(e.target.value)}
              placeholder="Digite parte do nome"
            />
          </label>
          <table aria-label="Produtos disponíveis">
            <thead>
              <tr>
                <th>Nome</th>
                <th>Preço</th>
                <th>Ações</th>
              </tr>
            </thead>
            <tbody>
              {disponiveis.map((p) => (
                <tr key={p.codigo}>
                  <td>{p.nome}</td>
                  <td>{formatarReais(p.precoCentavos)}</td>
                  <td>
                    <button type="button" onClick={() => adicionar(p)} aria-label={`Adicionar ${p.nome}`}>
                      Adicionar
                    </button>
                  </td>
                </tr>
              ))}
              {disponiveis.length === 0 && (
                <tr>
                  <td colSpan={3}>Nenhum produto disponível encontrado.</td>
                </tr>
              )}
            </tbody>
          </table>
        </>
      )}

      <h3>Itens do pedido</h3>
      <table aria-label="Itens do pedido">
        <thead>
          <tr>
            <th>Produto</th>
            <th>Quantidade</th>
            <th>Preço unitário</th>
            <th>Subtotal</th>
            <th>Ações</th>
          </tr>
        </thead>
        <tbody>
          {itens.map((i) => {
            const linha = pedido?.itens.find((x) => x.produtoCodigo === i.produtoCodigo);
            return (
              <tr key={i.produtoCodigo}>
                <td>{i.nome}</td>
                <td>
                  <input
                    inputMode="numeric"
                    aria-label={`Quantidade de ${i.nome}`}
                    value={i.quantidade}
                    disabled={confirmado}
                    onChange={(e) => alterarQuantidade(i.produtoCodigo, e.target.value)}
                  />
                </td>
                <td>{linha ? formatarReais(linha.precoUnitarioCentavos) : '—'}</td>
                <td>{linha ? formatarReais(linha.subtotalCentavos) : '—'}</td>
                <td>
                  {!confirmado && (
                    <button type="button" onClick={() => remover(i.produtoCodigo)}>
                      Remover {i.nome}
                    </button>
                  )}
                </td>
              </tr>
            );
          })}
          {itens.length === 0 && (
            <tr>
              <td colSpan={5}>Nenhum item no pedido.</td>
            </tr>
          )}
        </tbody>
      </table>

      {pedido && (
        <dl className="totais" aria-label="Valores do pedido">
          <dt>Subtotal</dt>
          <dd>{formatarReais(pedido.subtotalCentavos)}</dd>
          <dt>Taxa de entrega</dt>
          <dd>{formatarReais(pedido.taxaEntregaCentavos)}</dd>
          <dt>Total</dt>
          <dd>{formatarReais(pedido.totalCentavos)}</dd>
        </dl>
      )}

      <div>
        {!confirmado && (
          <>
            <button type="button" onClick={() => void salvarRascunho()}>
              {pedido ? 'Salvar alterações' : 'Salvar rascunho'}
            </button>{' '}
            <button type="button" onClick={() => void confirmar()}>
              Confirmar pedido
            </button>
          </>
        )}
        {confirmado && (
          <>
            <button type="button" onClick={() => void salvarContato()}>
              Salvar telefone e endereço
            </button>{' '}
            <button type="button" onClick={novoPedido}>
              Novo pedido
            </button>
          </>
        )}
      </div>
    </section>
  );
}
