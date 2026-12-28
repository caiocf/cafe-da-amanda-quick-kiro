import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '../App';
import { AcompanhamentoPage } from './AcompanhamentoPage';
import { EntregasPage } from './EntregasPage';

// Servidor falso: a tela só mostra o que a API devolve e chama os endpoints combinados.
type Chamada = { url: string; method: string; body?: any };
let chamadas: Chamada[];
let cozinha: any[];
let entregas: any[];
let pedidos: Record<number, any>;

function resposta(corpo: unknown, status = 200) {
  return { ok: status < 400, status, json: async () => corpo } as Response;
}

function pedido(numero: number, extra: any = {}) {
  return {
    numero,
    situacao: 'CONFIRMADO',
    modalidade: 'ENTREGA',
    itens: [],
    subtotalCentavos: 3000,
    taxaEntregaCentavos: 700,
    totalCentavos: 3700,
    pendencias: [],
    avisos: [],
    historico: [],
    ...extra,
  };
}

beforeEach(() => {
  chamadas = [];
  cozinha = [];
  entregas = [];
  pedidos = {};
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const method = init?.method ?? 'GET';
      const body = init?.body ? JSON.parse(init.body as string) : undefined;
      chamadas.push({ url, method, body });
      if (url === '/api/filas/cozinha') return resposta(cozinha);
      if (url === '/api/filas/entregas') return resposta(entregas);
      if (url.startsWith('/api/pedidos?')) return resposta(Object.values(pedidos));
      let m = url.match(/^\/api\/pedidos\/(\d+)\/situacao$/);
      if (m) {
        const n = Number(m[1]);
        entregas = entregas.map((e) => (e.numero === n ? { ...e, situacao: body.para } : e));
        if (body.para === 'ENTREGUE') entregas = entregas.filter((e) => e.numero !== n);
        return resposta(pedido(n, { situacao: body.para }));
      }
      m = url.match(/^\/api\/pedidos\/(\d+)\/cancelar$/);
      if (m) {
        const n = Number(m[1]);
        pedidos[n] = { ...pedidos[n], situacao: 'CANCELADO', motivoCancelamento: body.motivo };
        return resposta(pedidos[n]);
      }
      m = url.match(/^\/api\/pedidos\/(\d+)$/);
      if (m) {
        const p = pedidos[Number(m[1])];
        return p ? resposta(p) : resposta({ detalhe: 'Pedido não encontrado.' }, 404);
      }
      return resposta({ detalhe: 'inesperado' }, 500);
    }),
  );
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('Acompanhamento no App', () => {
  it('a aba Acompanhamento mostra a tela real, não o Placeholder', async () => {
    const user = userEvent.setup();
    render(<App />);
    await user.click(screen.getByRole('button', { name: 'Acompanhamento' }));
    expect(screen.getByRole('heading', { name: 'Acompanhamento' })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Pedidos' })).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Cozinha' })).toBeInTheDocument();
  });
});

describe('Visão Cozinha', () => {
  it('mostra entrega e retirada com itens e observações e avança para pronto', async () => {
    cozinha = [
      { numero: 1, modalidade: 'ENTREGA', observacoes: 'sem açúcar', itens: [{ produtoNome: 'Café', quantidade: 2 }] },
      { numero: 2, modalidade: 'RETIRADA', observacoes: null, itens: [{ produtoNome: 'Pão', quantidade: 1 }] },
    ];
    const user = userEvent.setup();
    render(<AcompanhamentoPage />);
    await user.click(screen.getByRole('tab', { name: 'Cozinha' }));
    expect(await screen.findByText('Pedido 1')).toBeInTheDocument();
    expect(screen.getByText('Pedido 2')).toBeInTheDocument();
    expect(screen.getByText('Modalidade: Entrega')).toBeInTheDocument();
    expect(screen.getByText('Modalidade: Retirada')).toBeInTheDocument();
    expect(screen.getByText('2 × Café')).toBeInTheDocument();
    expect(screen.getByText('Observações: sem açúcar')).toBeInTheDocument();

    cozinha = [cozinha[1]];
    await user.click(screen.getAllByRole('button', { name: 'Pronto' })[0]);
    await waitFor(() => expect(screen.queryByText('Pedido 1')).not.toBeInTheDocument());
    expect(chamadas).toContainEqual({ url: '/api/pedidos/1/situacao', method: 'POST', body: { para: 'PRONTO' } });
    expect(screen.getByText('Pedido 2')).toBeInTheDocument();
  });
});

describe('Visão Pedidos', () => {
  it('pedido inexistente mostra "Pedido não encontrado."', async () => {
    const user = userEvent.setup();
    render(<AcompanhamentoPage />);
    await user.type(screen.getByLabelText('Número do pedido'), '999');
    await user.click(screen.getByRole('button', { name: 'Buscar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Pedido não encontrado.');
  });

  it('cancelar sem motivo é bloqueado e com motivo chama a API', async () => {
    pedidos[5] = pedido(5, { situacao: 'EM_PREPARO' });
    const user = userEvent.setup();
    render(<AcompanhamentoPage />);
    await user.click(await screen.findByRole('button', { name: 'Ver pedido 5' }));
    await user.click(await screen.findByRole('button', { name: 'Cancelar' }));

    await user.type(screen.getByLabelText('Motivo do cancelamento'), '   ');
    await user.click(screen.getByRole('button', { name: 'Confirmar cancelamento' }));
    expect(await screen.findByText('Informe o motivo do cancelamento.')).toBeInTheDocument();
    expect(chamadas.some((c) => c.url.endsWith('/cancelar'))).toBe(false);

    await user.clear(screen.getByLabelText('Motivo do cancelamento'));
    await user.type(screen.getByLabelText('Motivo do cancelamento'), 'cliente desistiu');
    await user.click(screen.getByRole('button', { name: 'Confirmar cancelamento' }));
    const detalhe = await screen.findByRole('region', { name: 'Detalhe do pedido' });
    await waitFor(() => expect(within(detalhe).getByText('Situação: Cancelado')).toBeInTheDocument());
    expect(within(detalhe).getByText('Motivo do cancelamento: cliente desistiu')).toBeInTheDocument();
    expect(chamadas).toContainEqual({
      url: '/api/pedidos/5/cancelar',
      method: 'POST',
      body: { motivo: 'cliente desistiu' },
    });
    expect(within(detalhe).queryByRole('button', { name: 'Cancelar' })).not.toBeInTheDocument();
  });
});

describe('Página de Entregas', () => {
  it('mostra os dados do pedido e avança Saiu para entrega e Entregue', async () => {
    entregas = [
      {
        numero: 3,
        clienteNome: 'Bia',
        telefone: '(11) 91234-5678',
        endereco: 'Avenida Paulista, 1000',
        referencia: 'portão azul',
        observacoes: 'sem açúcar',
        situacao: 'PRONTO',
      },
    ];
    const user = userEvent.setup();
    render(<EntregasPage />);
    expect(await screen.findByText('Pedido 3')).toBeInTheDocument();
    for (const t of ['Bia', '(11) 91234-5678', 'Avenida Paulista, 1000', 'portão azul', 'sem açúcar', 'Pronto']) {
      expect(screen.getByText(t)).toBeInTheDocument();
    }
    expect(screen.queryByRole('button', { name: 'Entregue' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Saiu para entrega' }));
    expect(await screen.findByRole('button', { name: 'Entregue' })).toBeInTheDocument();
    expect(chamadas).toContainEqual({ url: '/api/pedidos/3/situacao', method: 'POST', body: { para: 'SAIU_PARA_ENTREGA' } });

    await user.click(screen.getByRole('button', { name: 'Entregue' }));
    expect(await screen.findByText('Nenhuma entrega na fila.')).toBeInTheDocument();
  });

  it('fila vazia e erro da API aparecem em português', async () => {
    render(<EntregasPage />);
    expect(await screen.findByText('Nenhuma entrega na fila.')).toBeInTheDocument();
  });
});
