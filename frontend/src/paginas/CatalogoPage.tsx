import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ErroApi,
  Produto,
  cadastrarProduto,
  desativarProduto,
  editarProduto,
  listarProdutos,
} from '../api';
import { formatarReais } from '../formatarReais';

/** Converte centavos em texto de reais para o campo de edição (ex.: 1250 -> "12,50"). */
function centavosParaTexto(centavos: number): string {
  return (centavos / 100).toFixed(2).replace('.', ',');
}

const FORM_VAZIO = { nome: '', categoria: '', preco: '' };

export function CatalogoPage() {
  const [busca, setBusca] = useState('');
  const [produtos, setProdutos] = useState<Produto[]>([]);
  const [form, setForm] = useState(FORM_VAZIO);
  const [editando, setEditando] = useState<Produto | null>(null);
  const [disponivel, setDisponivel] = useState(true);
  const [erro, setErro] = useState('');
  const [errosCampos, setErrosCampos] = useState<Record<string, string>>({});

  const carregar = useCallback(async () => {
    try {
      setProdutos(await listarProdutos(busca));
      setErro('');
    } catch (e) {
      setErro((e as Error).message);
    }
  }, [busca]);

  useEffect(() => {
    void carregar();
  }, [carregar]);

  function limpar() {
    setForm(FORM_VAZIO);
    setEditando(null);
    setDisponivel(true);
    setErrosCampos({});
  }

  function iniciarEdicao(p: Produto) {
    setEditando(p);
    setDisponivel(p.disponivel);
    setForm({ nome: p.nome, categoria: p.categoria, preco: centavosParaTexto(p.precoCentavos) });
    setErrosCampos({});
    setErro('');
  }

  async function salvar(e: FormEvent) {
    e.preventDefault();
    try {
      if (editando) {
        await editarProduto(editando.codigo, { ...form, disponivel });
      } else {
        await cadastrarProduto(form);
      }
      limpar();
      setErro('');
      await carregar();
    } catch (err) {
      if (err instanceof ErroApi) {
        setErro(err.message);
        setErrosCampos(err.campos);
      } else {
        setErro('Ocorreu um erro inesperado.');
      }
    }
  }

  async function desativar(p: Produto) {
    try {
      await desativarProduto(p.codigo);
      if (editando?.codigo === p.codigo) limpar();
      await carregar();
    } catch (err) {
      setErro((err as Error).message);
    }
  }

  const campo = (nome: keyof typeof FORM_VAZIO, rotulo: string, extra = {}) => (
    <label>
      {rotulo}
      <input
        value={form[nome]}
        onChange={(ev) => setForm({ ...form, [nome]: ev.target.value })}
        aria-invalid={errosCampos[nome] ? true : undefined}
        {...extra}
      />
      {errosCampos[nome] && <span className="erro-campo">{errosCampos[nome]}</span>}
    </label>
  );

  return (
    <section>
      <h2>Catálogo</h2>
      {erro && (
        <p role="alert" className="erro">
          {erro}
        </p>
      )}

      <label className="busca">
        Buscar produto
        <input
          type="search"
          value={busca}
          onChange={(ev) => setBusca(ev.target.value)}
          placeholder="Digite parte do nome"
        />
      </label>

      <table>
        <thead>
          <tr>
            <th>Código</th>
            <th>Nome</th>
            <th>Categoria</th>
            <th>Preço</th>
            <th>Situação</th>
            <th>Ações</th>
          </tr>
        </thead>
        <tbody>
          {produtos.map((p) => (
            <tr key={p.codigo}>
              <td>{p.codigo}</td>
              <td>{p.nome}</td>
              <td>{p.categoria}</td>
              <td>{formatarReais(p.precoCentavos)}</td>
              <td>{p.disponivel ? 'Disponível' : 'Indisponível'}</td>
              <td>
                <button onClick={() => iniciarEdicao(p)}>Editar</button>{' '}
                {p.disponivel && <button onClick={() => void desativar(p)}>Desativar</button>}
              </td>
            </tr>
          ))}
          {produtos.length === 0 && (
            <tr>
              <td colSpan={6}>Nenhum produto encontrado.</td>
            </tr>
          )}
        </tbody>
      </table>

      <form onSubmit={salvar} className="formulario">
        <h3>{editando ? `Editar produto ${editando.codigo}` : 'Cadastrar produto'}</h3>
        {campo('nome', 'Nome')}
        {campo('categoria', 'Categoria')}
        {campo('preco', 'Preço (R$)', { inputMode: 'decimal', placeholder: '0,00' })}
        {editando && (
          <label className="linha">
            <input
              type="checkbox"
              checked={disponivel}
              onChange={(ev) => setDisponivel(ev.target.checked)}
            />
            Disponível
          </label>
        )}
        <div>
          <button type="submit">{editando ? 'Salvar alterações' : 'Cadastrar'}</button>{' '}
          {editando && (
            <button type="button" onClick={limpar}>
              Cancelar edição
            </button>
          )}
        </div>
      </form>
    </section>
  );
}
