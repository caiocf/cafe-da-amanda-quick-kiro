import { ErroApi, Modalidade, Pedido } from './api';

export type Situacao =
  | 'RASCUNHO'
  | 'CONFIRMADO'
  | 'EM_PREPARO'
  | 'PRONTO'
  | 'SAIU_PARA_ENTREGA'
  | 'ENTREGUE'
  | 'RETIRADO'
  | 'CANCELADO';

export const SITUACOES: Situacao[] = [
  'RASCUNHO',
  'CONFIRMADO',
  'EM_PREPARO',
  'PRONTO',
  'SAIU_PARA_ENTREGA',
  'ENTREGUE',
  'RETIRADO',
  'CANCELADO',
];

export const ROTULO_SITUACAO: Record<Situacao, string> = {
  RASCUNHO: 'Rascunho',
  CONFIRMADO: 'Confirmado',
  EM_PREPARO: 'Em preparo',
  PRONTO: 'Pronto',
  SAIU_PARA_ENTREGA: 'Saiu para entrega',
  ENTREGUE: 'Entregue',
  RETIRADO: 'Retirado',
  CANCELADO: 'Cancelado',
};

export const ROTULO_MODALIDADE: Record<Modalidade, string> = {
  ENTREGA: 'Entrega',
  RETIRADA: 'Retirada',
};

export const ROTULO_PAGAMENTO: Record<string, string> = {
  DINHEIRO: 'Dinheiro',
  PIX: 'Pix',
  CARTAO: 'Cartão',
};

export const rotuloSituacao = (s: string) => ROTULO_SITUACAO[s as Situacao] ?? s;

export interface HistoricoItem {
  situacao: string;
  registradoEm: string;
}

export interface PedidoDetalhe extends Pedido {
  historico?: HistoricoItem[];
  motivoCancelamento?: string;
}

export interface PedidoCozinha {
  numero: number;
  itens: { produtoNome: string; quantidade: number }[];
  modalidade: Modalidade | null;
  observacoes: string | null;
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
    let corpo: { detalhe?: string; campos?: { campo: string; mensagem: string }[] } = {};
    try {
      corpo = await resposta.json();
    } catch {
      /* corpo vazio */
    }
    const campos: Record<string, string> = {};
    corpo.campos?.forEach((c) => (campos[c.campo] = c.mensagem));
    throw new ErroApi(corpo.detalhe ?? 'Ocorreu um erro inesperado.', campos);
  }
  return resposta.json() as Promise<T>;
}

export const listarPedidos = (situacao: string, modalidade: string) =>
  chamar<PedidoDetalhe[]>(
    `/api/pedidos?situacao=${encodeURIComponent(situacao)}&modalidade=${encodeURIComponent(modalidade)}`,
  );

export const obterPedido = (numero: number) => chamar<PedidoDetalhe>(`/api/pedidos/${numero}`);

export const mudarSituacao = (numero: number, para: Situacao) =>
  chamar<PedidoDetalhe>(`/api/pedidos/${numero}/situacao`, {
    method: 'POST',
    body: JSON.stringify({ para }),
  });

export const cancelarPedido = (numero: number, motivo: string) =>
  chamar<PedidoDetalhe>(`/api/pedidos/${numero}/cancelar`, {
    method: 'POST',
    body: JSON.stringify({ motivo }),
  });

export const filaCozinha = () => chamar<PedidoCozinha[]>('/api/filas/cozinha');
