import { ErroApi } from './api';

export interface PedidoEntrega {
  numero: number;
  clienteNome: string | null;
  telefone: string | null;
  endereco: string;
  referencia: string | null;
  observacoes: string | null;
  situacao: string;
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
    let corpo: { detalhe?: string } = {};
    try {
      corpo = await resposta.json();
    } catch {
      /* corpo vazio */
    }
    throw new ErroApi(corpo.detalhe ?? 'Ocorreu um erro inesperado.');
  }
  return resposta.json() as Promise<T>;
}

export const listarFilaEntregas = () => chamar<PedidoEntrega[]>('/api/filas/entregas');

export const mudarSituacaoEntrega = (numero: number, para: 'SAIU_PARA_ENTREGA' | 'ENTREGUE') =>
  chamar<unknown>(`/api/pedidos/${numero}/situacao`, {
    method: 'POST',
    body: JSON.stringify({ para }),
  });
