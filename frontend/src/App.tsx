import { useState } from 'react';
import { CatalogoPage } from './paginas/CatalogoPage';
import { NovoPedidoPage } from './paginas/NovoPedidoPage';
import { EntregasPage } from './paginas/EntregasPage';
import { AcompanhamentoPage } from './paginas/AcompanhamentoPage';
import { Placeholder } from './paginas/Placeholder';

const TELAS = ['Catálogo', 'Novo pedido', 'Acompanhamento', 'Entregas'] as const;
type Tela = (typeof TELAS)[number];

export function App() {
  const [tela, setTela] = useState<Tela>('Catálogo');
  return (
    <>
      <header className="topo">
        <h1>Café da Amanda</h1>
        <nav aria-label="Telas">
          {TELAS.map((t) => (
            <button
              key={t}
              className={t === tela ? 'aba ativa' : 'aba'}
              aria-current={t === tela ? 'page' : undefined}
              onClick={() => setTela(t)}
            >
              {t}
            </button>
          ))}
        </nav>
      </header>
      <main>
        {tela === 'Catálogo' && <CatalogoPage />}
        {tela === 'Novo pedido' && <NovoPedidoPage />}
        {tela === 'Entregas' && <EntregasPage />}
        {tela === 'Acompanhamento' && <AcompanhamentoPage />}
        {tela !== 'Catálogo' && tela !== 'Novo pedido' && tela !== 'Entregas' && tela !== 'Acompanhamento' && (
          <Placeholder titulo={tela} />
        )}
      </main>
    </>
  );
}
