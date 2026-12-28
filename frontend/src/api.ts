export interface Produto {
  codigo: string;
  nome: string;
  categoria: string;
  precoCentavos: number;
  disponivel: boolean;
}

export interface DadosProduto {
  nome: string;
  categoria: string;
  /** Preço em reais, como texto (ex.: "12,50"). */
  preco: string;
  disponivel?: boolean;
}

/** Erro da API (application/problem+json) com mensagem em português. */
export class ErroApi extends Error {
  campos: Record<string, string>;
  /** Dados que faltam para a entrega (ex.: "telefone", "CEP", "rua"), quando a API informa. */
  pendencias: string[];
  constructor(mensagem: string, campos: Record<string, string> = {}, pendencias: string[] = []) {
    super(mensagem);
    this.campos = campos;
    this.pendencias = pendencias;
  }
}

async function chamar<T>(url: string, init?: RequestInit): Promise<T> {
  let resposta: Response;
  try {
    resposta = await fetch(url, {
      ...init,
      headers: { 'Content-Type': 'application/json', ...init?.headers },
    });
  } catch {
    throw new ErroApi('Não foi possível falar com o servidor. Tente novamente.');
  }
  if (!resposta.ok) {
    let corpo: { detalhe?: string; campos?: { campo: string; mensagem: string }[]; pendencias?: string[] } = {};
    try {
      corpo = await resposta.json();
    } catch {
      /* corpo vazio */
    }
    const campos: Record<string, string> = {};
    corpo.campos?.forEach((c) => (campos[c.campo] = c.mensagem));
    throw new ErroApi(corpo.detalhe ?? 'Ocorreu um erro inesperado.', campos, corpo.pendencias ?? []);
  }
  return resposta.json() as Promise<T>;
}

export const listarProdutos = (busca: string) =>
  chamar<Produto[]>(`/api/produtos?busca=${encodeURIComponent(busca)}`);

export const cadastrarProduto = (dados: DadosProduto) =>
  chamar<Produto>('/api/produtos', { method: 'POST', body: JSON.stringify(dados) });

export const editarProduto = (codigo: string, dados: DadosProduto) =>
  chamar<Produto>(`/api/produtos/${encodeURIComponent(codigo)}`, {
    method: 'PUT',
    body: JSON.stringify(dados),
  });

export const desativarProduto = (codigo: string) =>
  chamar<Produto>(`/api/produtos/${encodeURIComponent(codigo)}/desativar`, { method: 'POST' });

export type Modalidade = 'ENTREGA' | 'RETIRADA';
export type Pagamento = 'DINHEIRO' | 'PIX' | 'CARTAO';

export interface ItemPedido {
  produtoCodigo: string;
  produtoNome: string;
  quantidade: number;
  precoUnitarioCentavos: number;
  subtotalCentavos: number;
}

/** Pedido como devolvido pela API. Todos os valores (em centavos) são calculados pelo servidor. */
export interface Pedido {
  numero: number;
  situacao: string;
  modalidade: Modalidade | null;
  pagamento: Pagamento | null;
  clienteNome: string | null;
  observacoes: string | null;
  itens: ItemPedido[];
  subtotalCentavos: number;
  taxaEntregaCentavos: number;
  totalCentavos: number;
  telefone?: string | null;
  cep?: string | null;
  rua?: string | null;
  numeroEndereco?: string | null;
  complemento?: string | null;
  bairro?: string | null;
  cidade?: string | null;
  uf?: string | null;
  referencia?: string | null;
  /** Dados de entrega que faltam. Vazio fora da entrega. */
  pendencias?: string[];
  /** Presente só na resposta de confirmar (ex.: fora do horário). Não bloqueia. */
  avisos?: string[];
}

export interface Endereco {
  cep: string;
  rua: string;
  numeroEndereco: string;
  complemento: string;
  bairro: string;
  cidade: string;
  uf: string;
  referencia: string;
}

export interface EnderecoCep {
  rua?: string;
  bairro?: string;
  cidade?: string;
  uf?: string;
}

export interface DadosPedido {
  modalidade: Modalidade | null;
  pagamento: Pagamento | null;
  clienteNome: string;
  observacoes: string;
  itens: { produtoCodigo: string; quantidade: string }[];
  telefone?: string;
  endereco?: Endereco;
}

export const criarPedido = (dados: DadosPedido) =>
  chamar<Pedido>('/api/pedidos', { method: 'POST', body: JSON.stringify(dados) });
export const editarPedido = (numero: number, dados: DadosPedido) =>
  chamar<Pedido>(`/api/pedidos/${numero}`, { method: 'PUT', body: JSON.stringify(dados) });
export const confirmarPedido = (numero: number) =>
  chamar<Pedido>(`/api/pedidos/${numero}/confirmar`, { method: 'POST' });
export const completarContato = (numero: number, telefone: string, endereco?: Endereco) =>
  chamar<Pedido>(`/api/pedidos/${numero}/contato`, {
    method: 'PATCH',
    body: JSON.stringify({ telefone, endereco }),
  });
export const buscarCep = (cep: string) =>
  chamar<EnderecoCep>(`/api/cep/${encodeURIComponent(cep)}`);
