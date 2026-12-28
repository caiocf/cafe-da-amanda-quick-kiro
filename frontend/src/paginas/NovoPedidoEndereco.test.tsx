import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { NovoPedidoPage } from './NovoPedidoPage';

// Servidor falso: devolve o que a API devolveria para CEP, pendências e avisos. A tela não decide nada disso.
const CATALOGO = [
  { codigo: 'P02', nome: 'Cappuccino', categoria: 'Bebidas', precoCentavos: 1200, disponivel: true },
];

type Chamada = { url: string; method: string; body?: any };
let chamadas: Chamada[];
let cepResposta: 'ok' | 'falha';
let avisosNaConfirmacao: string[];

function pedido(corpo: any, situacao: string, pendencias: string[] = []) {
  return {
    numero: 7,
    situacao,
    modalidade: corpo.modalidade,
    itens: [
      { produtoCodigo: 'P02', produtoNome: 'Cappuccino', quantidade: 1, precoUnitarioCentavos: 1200, subtotalCentavos: 1200 },
    ],
    subtotalCentavos: 1200,
    taxaEntregaCentavos: corpo.modalidade === 'ENTREGA' ? 700 : 0,
    totalCentavos: corpo.modalidade === 'ENTREGA' ? 1900 : 1200,
    pendencias,
    avisos: [],
  };
}

function faltas(corpo: any): string[] {
  if (corpo.modalidade !== 'ENTREGA') return [];
  const f: string[] = [];
  if (!corpo.telefone) f.push('telefone');
  if (!corpo.endereco?.rua) f.push('rua');
  return f;
}

beforeEach(() => {
  chamadas = [];
  cepResposta = 'ok';
  avisosNaConfirmacao = [];
  let ultimo: any = {};
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      const method = init?.method ?? 'GET';
      const body = init?.body ? JSON.parse(init.body as string) : undefined;
      chamadas.push({ url, method, body });
      const json = (c: unknown, ok = true, status = 200) => ({ ok, status, json: async () => c }) as Response;
      if (url.startsWith('/api/produtos')) return json(CATALOGO);
      if (url.startsWith('/api/cep/')) {
        return cepResposta === 'ok'
          ? json({ cep: '01001000', rua: 'Praça da Sé', bairro: 'Sé', cidade: 'São Paulo', uf: 'SP' })
          : json({ detalhe: 'Não foi possível buscar o CEP. Digite o endereço.' }, false, 502);
      }
      if (url.endsWith('/confirmar')) {
        const f = faltas(ultimo);
        if (f.length) return json({ detalhe: `Faltam: ${f.join(', ')}.`, pendencias: f }, false, 422);
        return json({ ...pedido(ultimo, 'CONFIRMADO'), avisos: avisosNaConfirmacao });
      }
      if (url.endsWith('/contato')) {
        ultimo = { ...ultimo, telefone: body.telefone, endereco: { ...ultimo.endereco, ...body.endereco } };
        return json(pedido(ultimo, 'CONFIRMADO', faltas(ultimo)));
      }
      ultimo = body;
      return json(pedido(ultimo, 'RASCUNHO', faltas(ultimo)));
    }),
  );
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

async function abrir(modalidade: string) {
  const user = userEvent.setup();
  render(<NovoPedidoPage />);
  await user.click(await screen.findByRole('button', { name: 'Adicionar Cappuccino' }));
  await user.selectOptions(screen.getByLabelText('Modalidade'), modalidade);
  return user;
}

describe('Novo pedido: endereço, CEP, pendências e horário', () => {
  it('o bloco de endereço só aparece na entrega', async () => {
    const user = await abrir('RETIRADA');
    expect(screen.queryByLabelText('CEP')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Rua')).not.toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Modalidade'), 'ENTREGA');
    expect(screen.getByLabelText('CEP')).toBeInTheDocument();
    expect(screen.getByLabelText('Rua')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Modalidade'), 'RETIRADA');
    expect(screen.queryByLabelText('Rua')).not.toBeInTheDocument();
  });

  it('retirada sem endereço confirma e não envia endereço', async () => {
    const user = await abrir('RETIRADA');
    await user.type(screen.getByLabelText('Telefone'), '11912345678');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    expect(await screen.findByLabelText('Valores do pedido')).toHaveTextContent(/Total\s*R\$\s12,00/);
    expect(screen.getByRole('status')).toHaveTextContent('confirmado');
    expect(chamadas.find((c) => c.method === 'POST' && c.body)?.body.endereco).toBeUndefined();
  });

  it('CEP encontrado preenche rua, bairro, cidade e UF sem sobrescrever número, complemento e referência', async () => {
    const user = await abrir('ENTREGA');
    await user.type(screen.getByLabelText('Número'), '123');
    await user.type(screen.getByLabelText('Complemento'), 'apto 4');
    await user.type(screen.getByLabelText('Referência'), 'portão azul');
    await user.type(screen.getByLabelText('CEP'), '01001000');
    await waitFor(() => expect(screen.getByLabelText('Rua')).toHaveValue('Praça da Sé'));
    expect(screen.getByLabelText('Bairro')).toHaveValue('Sé');
    expect(screen.getByLabelText('Cidade')).toHaveValue('São Paulo');
    expect(screen.getByLabelText('UF')).toHaveValue('SP');
    expect(screen.getByLabelText('Número')).toHaveValue('123');
    expect(screen.getByLabelText('Complemento')).toHaveValue('apto 4');
    expect(screen.getByLabelText('Referência')).toHaveValue('portão azul');
    // campos continuam editáveis
    await user.clear(screen.getByLabelText('Rua'));
    await user.type(screen.getByLabelText('Rua'), 'Rua Nova');
    expect(screen.getByLabelText('Rua')).toHaveValue('Rua Nova');
  });

  it('falha do CEP mostra aviso e deixa digitar o endereço manualmente', async () => {
    cepResposta = 'falha';
    const user = await abrir('ENTREGA');
    await user.type(screen.getByLabelText('CEP'), '50000000');
    expect(await screen.findByText(/Não foi possível buscar o CEP\. Digite o endereço\./)).toBeInTheDocument();
    expect(screen.queryByText(/manualmente/)).not.toBeInTheDocument();
    await user.type(screen.getByLabelText('Rua'), 'Rua Digitada');
    await user.type(screen.getByLabelText('Cidade'), 'Recife');
    expect(screen.getByLabelText('Rua')).toHaveValue('Rua Digitada');
    expect(screen.getByLabelText('Cidade')).toHaveValue('Recife');
  });

  it('entrega sem telefone e sem rua é recusada e destaca só o que falta', async () => {
    const user = await abrir('ENTREGA');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    const alerta = await screen.findByText(/Falta preencher: telefone, rua\./);
    expect(alerta).toBeInTheDocument();
    expect(screen.getByLabelText('Telefone')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Rua')).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByLabelText('Bairro')).not.toHaveAttribute('aria-invalid');
    expect(screen.getByLabelText('Número')).not.toHaveAttribute('aria-invalid');
    expect(screen.queryByText('Pedido 7 confirmado.')).not.toBeInTheDocument();
  });

  it('completa telefone e rua e confirma; depois de confirmado, completa o contato', async () => {
    const user = await abrir('ENTREGA');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    await screen.findByText(/Falta preencher/);
    await user.type(screen.getByLabelText('Telefone'), '11912345678');
    await user.type(screen.getByLabelText('Rua'), 'Rua A');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    await screen.findByText('Pedido 7 confirmado.');
    expect(screen.queryByText(/Falta preencher/)).not.toBeInTheDocument();
    await user.type(screen.getByLabelText('Complemento'), 'apto 9');
    await user.click(screen.getByRole('button', { name: 'Salvar telefone e endereço' }));
    expect(await screen.findByText('Dados de contato salvos.')).toBeInTheDocument();
    const patch = chamadas.find((c) => c.method === 'PATCH')!;
    expect(patch.url).toBe('/api/pedidos/7/contato');
    expect(patch.body.endereco.complemento).toBe('apto 9');
  });

  it('pedido confirmado sem dados de entrega mostra as pendências para completar depois', async () => {
    const user = await abrir('ENTREGA');
    await user.type(screen.getByLabelText('Telefone'), '11912345678');
    await user.type(screen.getByLabelText('Rua'), 'Rua A');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    await screen.findByText('Pedido 7 confirmado.');
    await user.clear(screen.getByLabelText('Telefone'));
    await user.click(screen.getByRole('button', { name: 'Salvar telefone e endereço' }));
    expect(await screen.findByText(/Falta preencher: telefone\./)).toBeInTheDocument();
    expect(screen.getByLabelText('Telefone')).toHaveAttribute('aria-invalid', 'true');
  });

  it('o aviso do CEP some depois de confirmar o pedido', async () => {
    cepResposta = 'falha';
    const user = await abrir('ENTREGA');
    await user.type(screen.getByLabelText('CEP'), '50000000');
    await screen.findByText(/Não foi possível buscar o CEP/);
    await user.type(screen.getByLabelText('Telefone'), '11912345678');
    await user.type(screen.getByLabelText('Rua'), 'Rua A');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    await screen.findByText('Pedido 7 confirmado.');
    expect(screen.queryByText(/Não foi possível buscar o CEP/)).not.toBeInTheDocument();
  });

  it('mostra o aviso de fora do horário devolvido na confirmação, sem impedir a confirmação', async () => {
    avisosNaConfirmacao = ['Fora do horário de atendimento (8h às 18h).'];
    const user = await abrir('RETIRADA');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    const aviso = await screen.findByText('Fora do horário de atendimento (8h às 18h).');
    expect(aviso).toBeInTheDocument();
    expect(screen.getByText('Pedido 7 confirmado.')).toBeInTheDocument();
  });

  it('sem aviso do servidor, nenhum aviso de horário aparece', async () => {
    const user = await abrir('RETIRADA');
    await user.click(screen.getByRole('button', { name: 'Confirmar pedido' }));
    await screen.findByText('Pedido 7 confirmado.');
    expect(screen.queryByText(/Fora do horário/)).not.toBeInTheDocument();
  });
});
