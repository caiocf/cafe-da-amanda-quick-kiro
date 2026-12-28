import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '../App';
import { NovoPedidoPage } from './NovoPedidoPage';

// Catálogo do briefing (Croissant indisponível). O servidor falso só repete as contas do servidor real
// para devolver valores; a tela não calcula nada.
const CATALOGO = [
  { codigo: 'P01', nome: 'Espresso', categoria: 'Bebidas', precoCentavos: 700, disponivel: true },
  { codigo: 'P02', nome: 'Cappuccino', categoria: 'Bebidas', precoCentavos: 1200, disponivel: true },
  { codigo: 'P03', nome: 'Pão de queijo', categoria: 'Salgados', precoCentavos: 600, disponivel: true },
  { codigo: 'P04', nome: 'Bolo de cenoura', categoria: 'Doces', precoCentavos: 900, disponivel: true },
  { codigo: 'P05', nome: 'Croissant', categoria: 'Salgados', precoCentavos: 1100, disponivel: false },
];

type Corpo = { modalidade: string | null; itens: { produtoCodigo: string; quantidade: string }[] };

function pedidoDe(corpo: Corpo, situacao: string) {
  const itens = corpo.itens.map((i) => {
    const p = CATALOGO.find((c) => c.codigo === i.produtoCodigo)!;
    const quantidade = Number(i.quantidade);
    return {
      produtoCodigo: p.codigo,
      produtoNome: p.nome,
      quantidade,
      precoUnitarioCentavos: p.precoCentavos,
      subtotalCentavos: p.precoCentavos * quantidade,
    };
  });
  const subtotal = itens.reduce((s, i) => s + i.subtotalCentavos, 0);
  const taxa = corpo.modalidade === 'ENTREGA' ? 700 : 0;
  return {
    numero: 101,
    situacao,
    modalidade: corpo.modalidade,
    itens,
    subtotalCentavos: subtotal,
    taxaEntregaCentavos: taxa,
    totalCentavos: subtotal + taxa,
  };
}

let chamadas: { url: string; method: string }[];

beforeEach(() => {
  chamadas = [];
  let ultimo: Corpo = { modalidade: null, itens: [] };
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const method = init?.method ?? 'GET';
      chamadas.push({ url, method });
      const json = (corpo: unknown) => ({ ok: true, json: async () => corpo }) as Response;
      if (url.startsWith('/api/produtos')) {
        const busca = decodeURIComponent(url.split('busca=')[1] ?? '').toLowerCase();
        return json(CATALOGO.filter((p) => p.nome.toLowerCase().includes(busca)));
      }
      if (url.endsWith('/confirmar')) return json(pedidoDe(ultimo, 'CONFIRMADO'));
      ultimo = JSON.parse(init!.body as string) as Corpo;
      return json(pedidoDe(ultimo, 'RASCUNHO'));
    }),
  );
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

async function montarPedido(modalidade: string) {
  const user = userEvent.setup();
  render(<NovoPedidoPage />);
  await screen.findByRole('button', { name: 'Adicionar Cappuccino' });
  await user.click(screen.getByRole('button', { name: 'Adicionar Cappuccino' }));
  await user.click(screen.getByRole('button', { name: 'Adicionar Cappuccino' }));
  await user.click(screen.getByRole('button', { name: 'Adicionar Pão de queijo' }));
  await user.selectOptions(screen.getByLabelText('Modalidade'), modalidade);
  await user.selectOptions(screen.getByLabelText('Forma de pagamento'), 'PIX');
  return user;
}

describe('Novo pedido: cenários de aceite', () => {
  it('cenário 1: entrega mostra subtotal R$ 30,00, taxa R$ 7,00 e total R$ 37,00 do servidor', async () => {
    const user = await montarPedido('ENTREGA');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    const totais = await screen.findByLabelText('Valores do pedido');
    expect(totais).toHaveTextContent(/Subtotal\s*R\$\s30,00/);
    expect(totais).toHaveTextContent(/Taxa de entrega\s*R\$\s7,00/);
    expect(totais).toHaveTextContent(/Total\s*R\$\s37,00/);
    expect(screen.getByRole('status')).toHaveTextContent('confirmado');
  });

  it('cenário 2: retirada mostra total R$ 30,00 e taxa zero', async () => {
    const user = await montarPedido('RETIRADA');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    const totais = await screen.findByLabelText('Valores do pedido');
    expect(totais).toHaveTextContent(/Taxa de entrega\s*R\$\s0,00/);
    expect(totais).toHaveTextContent(/Total\s*R\$\s30,00/);
  });

  it('cenário 4: Croissant indisponível não aparece para ser adicionado', async () => {
    render(<NovoPedidoPage />);
    await screen.findByRole('button', { name: 'Adicionar Cappuccino' });
    expect(screen.queryByText('Croissant')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Adicionar Croissant' })).not.toBeInTheDocument();
  });

  it('cenário 7: busca por trecho do nome e troca de item no rascunho', async () => {
    const user = userEvent.setup();
    render(<NovoPedidoPage />);
    await screen.findByRole('button', { name: 'Adicionar Cappuccino' });
    await user.click(screen.getByRole('button', { name: 'Adicionar Cappuccino' }));
    await user.selectOptions(screen.getByLabelText('Modalidade'), 'RETIRADA');
    await user.click(screen.getByRole('button', { name: 'Salvar rascunho' }));
    await screen.findByLabelText('Valores do pedido');

    await user.type(screen.getByLabelText('Buscar produto'), 'pão');
    await waitFor(() => expect(chamadas.some((c) => c.url.includes('busca=p%C3%A3o'))).toBe(true));
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Adicionar Cappuccino' })).not.toBeInTheDocument(),
    );
    await user.click(screen.getByRole('button', { name: 'Adicionar Pão de queijo' }));
    await user.click(screen.getByRole('button', { name: 'Remover Cappuccino' }));
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));

    const itens = screen.getByRole('table', { name: 'Itens do pedido' });
    await waitFor(() => expect(within(itens).queryByText('Cappuccino')).not.toBeInTheDocument());
    expect(within(itens).getByText('Pão de queijo')).toBeInTheDocument();
    expect(screen.getByLabelText('Valores do pedido')).toHaveTextContent(/Total\s*R\$\s6,00/);
    expect(chamadas.filter((c) => c.method === 'PUT')).toHaveLength(1);
  });

  it('a taxa é só exibida: não há campo nem tela para alterá-la', async () => {
    const user = await montarPedido('ENTREGA');
    await user.click(screen.getByRole('button', { name: 'Salvar rascunho' }));
    await screen.findByLabelText('Valores do pedido');
    expect(screen.queryByLabelText(/taxa/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('spinbutton', { name: /taxa/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('textbox', { name: /taxa/i })).not.toBeInTheDocument();
    cleanup();

    render(<App />);
    await screen.findByText('Espresso');
    const nav = screen.getByRole('navigation', { name: 'Telas' });
    const abas = within(nav).getAllByRole('button').map((b) => b.textContent);
    expect(abas).toEqual(['Catálogo', 'Novo pedido', 'Acompanhamento', 'Entregas']);
    expect(abas.some((a) => /taxa|configura/i.test(a ?? ''))).toBe(false);
  });
});
