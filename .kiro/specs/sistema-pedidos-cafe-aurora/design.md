# Design Document

## Overview

O Sistema_de_Pedidos é uma aplicação local, sem login: uma API REST em Java 21 com Spring Boot, persistência em H2 com arquivo, e uma interface React + TypeScript (Vite) em português com quatro telas (Catálogo, Novo pedido, Acompanhamento, Entregas). A fila da Cozinha é uma visão dentro de Acompanhamento, sem tela extra. O Spring Boot serve a interface já compilada, então só há um processo e uma porta (127.0.0.1:8082).

### Decisões principais

| Decisão | Escolha | Motivo |
|---|---|---|
| Dinheiro | Inteiro em centavos (`long`) no domínio, no banco e na API. A interface formata como `R$ 37,00`. | Elimina erro de arredondamento (8.6). |
| Preço do pedido antigo | O item confirmado guarda `precoUnitarioCentavos` e o pedido guarda `taxaEntregaCentavos`. Pedido confirmado nunca lê o preço do catálogo. | Mudança de preço (ou de valor da constante da taxa em versão futura) não atinge o passado (9.1 a 9.3). |
| Taxa de entrega | Constante `Calculo.TAXA_ENTREGA` = 700 centavos, em um único ponto do domínio. Sem tabela, serviço ou endpoint de configuração. | 8.2, 8.5. |
| Rascunho | Guarda só produto e quantidade. Preço do catálogo e taxa constante são calculados e fixados na confirmação. | 9.5. |
| Regras no domínio puro | Cálculo, validação, máquina de estados e filas são classes Java sem Spring nem banco. O relógio é injetado. | Testes de propriedade rápidos e determinísticos. |
| Servidor é a autoridade | A API ignora preço, taxa e total enviados pelo cliente e recalcula (4.4). | Evita total adulterado ou desatualizado. |
| ViaCEP via backend | A interface chama `GET /api/cep/{cep}` e o backend consulta o ViaCEP com limite de 3 s. | Isola a falha externa e permite simular o serviço nos testes. |
| Pedido incompleto | Existe um único predicado `entregaCompleta(pedido)`, usado na confirmação, na saída para entrega e na Fila_de_Entregas. | Garante o comportamento do pedido 103 em todos os pontos. |
| Dados de teste | Perfil Spring `teste` com arquivo H2 próprio. O perfil padrão nunca carrega os pedidos 101 a 103. | Requisito 19. |
| Exclusão | Não há endpoint de exclusão de produto nem de pedido. Chaves estrangeiras são `RESTRICT`. | 1.4, 15.6 e 15.7. |

## Architecture

```mermaid
flowchart LR
  subgraph Navegador
    UI[React + TypeScript<br/>Catálogo / Novo pedido / Acompanhamento (com visão Cozinha) / Entregas]
  end
  subgraph "Spring Boot (127.0.0.1:8082)"
    API[Controllers REST]
    SRV[Serviços de aplicação]
    DOM[Domínio puro<br/>Dinheiro, Calculo, Pedido, Fluxo, Filas, Validadores]
    REPO[Repositórios JPA]
    CEP[CepClient]
  end
  DB[(H2 em arquivo)]
  VIACEP[ViaCEP]
  UI -->|JSON| API
  API --> SRV
  SRV --> DOM
  SRV --> REPO
  SRV --> CEP
  REPO --> DB
  CEP -->|HTTPS, 3 s| VIACEP
```

### Estrutura de pacotes (backend)

- `dominio`: `Dinheiro`, `Produto`, `Pedido`, `ItemPedido`, `Situacao`, `Modalidade`, `Calculo`, `FluxoSituacao`, `Filas`, `Validacao`, `HorarioAtendimento`.
- `aplicacao`: `CatalogoServico`, `PedidoServico`, `CepServico`.
- `infra`: repositórios JPA, `ViaCepClient`, carga inicial por perfil.
- `web`: controllers, DTOs e tratamento de erros.

### Execução e ambiente

- Maven e Java 21 locais geram o jar. Node e npm rodam só pelo Docker com `node:24-bookworm-slim` para compilar a interface, e a saída vai para `src/main/resources/static`.
- Docker Compose publica `127.0.0.1:8082:8082` e monta um volume para o arquivo H2 (18.1 a 18.3). Nada é publicado fora da máquina (18.4).
- Perfil padrão: arquivo `./dados/aurora`. Perfil `teste`: arquivo `./dados/teste/aurora-teste` (19.1, 19.2).

### Como preço e taxa antigos ficam protegidos

```mermaid
sequenceDiagram
  participant A as Atendente
  participant S as PedidoServico
  participant C as Catálogo
  participant P as Pedido

  A->>S: confirmar(pedido 120)
  S->>C: preços e disponibilidade atuais
  S->>P: confirmar(preços, Calculo.TAXA_ENTREGA, relógio)
  P->>P: copia precoUnitario em cada item
  P->>P: grava taxaEntrega, subtotal, total
  P->>P: situação = CONFIRMADO
  Note over P: A partir daqui o Pedido só lê os valores gravados
  A->>C: alterar preço do P02 para R$ 13,00
  A->>S: consultar(pedido 120)
  S->>P: valores gravados
  P-->>A: preços e taxa da época
```

Três barreiras, em camadas:

1. **Modelo:** `ItemPedido.precoUnitarioCentavos` é preenchido na confirmação e não tem setter depois disso. `Pedido.total()` em pedido não-rascunho soma só campos gravados, sem receber o catálogo como parâmetro.
2. **Serviço:** `CatalogoServico.editar` só altera a tabela `produto`. Nenhum caminho de código atualiza `item_pedido.preco_unitario_centavos` fora da confirmação.
3. **Banco:** a coluna é nula em rascunho e `NOT NULL` por regra de domínio na confirmação. A chave de `item_pedido.produto_id` é `RESTRICT`, e produto desativado continua no banco.

A taxa segue a mesma lógica: o valor vem da constante `Calculo.TAXA_ENTREGA` (700 centavos), é copiado para `pedido.taxa_entrega_centavos` na confirmação e nunca mais é relido da constante. Se uma versão futura mudar o valor da constante, os pedidos já confirmados continuam com a taxa gravada (8.5, 9.3, 9.4). O pedido 101 de teste é gravado direto com 500 centavos (19.4).

## Components and Interfaces

### Domínio

```java
public record Dinheiro(long centavos) {
    Dinheiro mais(Dinheiro o);
    Dinheiro vezes(int quantidade);
}

public enum Modalidade { ENTREGA, RETIRADA }
public enum Pagamento { DINHEIRO, PIX, CARTAO }
public enum Situacao { RASCUNHO, CONFIRMADO, EM_PREPARO, PRONTO,
                       SAIU_PARA_ENTREGA, ENTREGUE, RETIRADO, CANCELADO }

public final class Calculo {
    // Único ponto onde a taxa de entrega é definida (8.5).
    static final Dinheiro TAXA_ENTREGA = new Dinheiro(700);
    static Dinheiro taxaPara(Modalidade m); // ENTREGA: TAXA_ENTREGA, RETIRADA: zero
    // Rascunho: usa o catálogo vigente e taxaPara(modalidade). Confirmado: usa os valores gravados.
    static Totais calcular(Pedido p, Catalogo catalogoVigente);
}
public record Totais(Dinheiro subtotal, Dinheiro taxa, Dinheiro total) {}

public final class FluxoSituacao {
    static Optional<Situacao> proxima(Modalidade m, Situacao atual);
    static boolean podeCancelar(Modalidade m, Situacao atual);
    static boolean transicaoValida(Modalidade m, Situacao de, Situacao para);
}

public final class Validacao {
    static boolean telefoneValido(String texto);   // 10 ou 11 dígitos, ignora ( ) - e espaços
    static boolean cepValido(String texto);        // exatamente 8 dígitos
    static boolean precoValido(String texto);      // > 0, até 2 casas
    static boolean quantidadeValida(String texto); // inteiro > 0
    static List<String> pendenciasEntrega(Pedido p); // campos faltantes em ordem fixa
    static boolean entregaCompleta(Pedido p);        // pendenciasEntrega vazia
}

public final class Filas {
    static List<Pedido> cozinha(Collection<Pedido> todos);
    static List<Pedido> entregas(Collection<Pedido> todos);
}

public final class HorarioAtendimento {
    static boolean dentro(Instant instante); // America/Sao_Paulo, 8h <= hora < 18h
}
```

O limite do Horário_de_Atendimento é 8h inclusive e 18h exclusive. Isso é uma decisão de design, porque a fonte diz apenas "das 8h às 18h".

### Fluxo de situações

```mermaid
stateDiagram-v2
  [*] --> RASCUNHO
  RASCUNHO --> CONFIRMADO: confirmar
  CONFIRMADO --> EM_PREPARO
  EM_PREPARO --> PRONTO
  PRONTO --> SAIU_PARA_ENTREGA: só entrega completa
  SAIU_PARA_ENTREGA --> ENTREGUE
  PRONTO --> RETIRADO: só retirada
  RASCUNHO --> CANCELADO
  CONFIRMADO --> CANCELADO
  EM_PREPARO --> CANCELADO
  PRONTO --> CANCELADO
  ENTREGUE --> [*]
  RETIRADO --> [*]
  CANCELADO --> [*]
```

Cancelar um Rascunho é permitido, porque o critério 15.1 e 15.2 vale para qualquer Pedido que ainda não saiu ou foi retirado.

### Regras das filas

- **Cozinha:** `situacao ∈ {CONFIRMADO, EM_PREPARO}`, ambas as modalidades.
- **Entregas:** `modalidade = ENTREGA` e `entregaCompleta` e `situacao ∈ {PRONTO, SAIU_PARA_ENTREGA}`.

Nenhuma fila é guardada: cada consulta aplica o filtro ao estado atual. Por isso um pedido sai e entra das filas (cancelamento, dados completados) sem rotina de sincronização.

### API REST

Todas as respostas de erro são `application/problem+json` com `titulo`, `detalhe` em português e, quando aplicável, `campos[]` e `pendencias[]`.

| Método e caminho | Função | Requisitos |
|---|---|---|
| `GET /api/produtos?busca=` | Lista e busca por parte do nome | 1.5 |
| `POST /api/produtos` | Cadastra | 1.1, 1.6 |
| `PUT /api/produtos/{codigo}` | Edita nome, categoria, preço, disponibilidade | 1.2 |
| `POST /api/produtos/{codigo}/desativar` | Desativa | 1.3 |
| `GET /api/cep/{cep}` | Consulta ViaCEP | 7.1 a 7.4 |
| `POST /api/pedidos` | Cria rascunho com número | 3.1 |
| `PUT /api/pedidos/{numero}` | Altera rascunho (itens, dados, endereço, modalidade) | 3.3, 3.6, 6.4, 6.5 |
| `PATCH /api/pedidos/{numero}/contato` | Completa telefone e endereço após confirmar | 10.4 |
| `POST /api/pedidos/{numero}/confirmar` | Confirma e fixa valores. Devolve `avisos[]` | 3.5, 9.1, 10.1, 11 |
| `POST /api/pedidos/{numero}/situacao` | Avança a situação (corpo: `para`) | 12 |
| `POST /api/pedidos/{numero}/cancelar` | Cancela com `motivo` | 15 |
| `GET /api/pedidos/{numero}` | Detalhe com histórico | 16.1, 16.6 |
| `GET /api/pedidos?situacao=&modalidade=` | Acompanhamento | 16.3 a 16.5 |
| `GET /api/filas/cozinha` | Fila da Cozinha | 13 |
| `GET /api/filas/entregas` | Fila de Entregas | 14 |

Não existe `DELETE` em nenhum recurso (1.4, 15.7). Requisições com `precoUnitario`, `subtotal`, `taxa` ou `total` no corpo têm esses campos descartados (4.4).

### Interface (React + TypeScript)

- `CatalogoPage`: busca, formulário de cadastro e edição, botão Desativar.
- `NovoPedidoPage`: itens (só produtos disponíveis), modalidade, pagamento, observações, telefone e bloco de endereço visível só na entrega. O bloco chama `/api/cep/{cep}` quando há oito dígitos, preenche rua, bairro, cidade e UF, não toca em número, complemento e referência, e mantém todos os campos editáveis. Mostra o total calculado pelo servidor e avisos de horário.
- `AcompanhamentoPage`: tem duas visões alternadas por abas, "Pedidos" e "Cozinha".
  - Visão Pedidos: busca por número, filtros de situação e modalidade, detalhe com histórico, botões Cancelar (exige motivo) e Marcar retirado, e destaque das pendências.
  - Visão Cozinha: a fila do Leo (`/api/filas/cozinha`) com os botões Em preparo e Pronto, para entregas e retiradas.
- `EntregasPage`: fila do Rui com os botões Saiu para entrega e Entregue.
- `formatarReais(centavos)`: usa `Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' })`.

A interface não calcula valores de pedido. Ela exibe o que a API devolve.

## Data Models

```mermaid
erDiagram
  PRODUTO ||--o{ ITEM_PEDIDO : "referenciado por"
  PEDIDO  ||--|{ ITEM_PEDIDO : contem
  PEDIDO  ||--|{ HISTORICO_SITUACAO : registra
  PRODUTO {
    string codigo PK
    string nome
    string categoria
    long preco_centavos
    boolean disponivel
  }
  PEDIDO {
    long numero PK
    string situacao
    string modalidade
    string cliente_nome
    string telefone
    string pagamento
    string observacoes
    string cep
    string rua
    string numero_endereco
    string complemento
    string bairro
    string cidade
    string uf
    string referencia
    long taxa_entrega_centavos
    long subtotal_centavos
    long total_centavos
    string motivo_cancelamento
    timestamp criado_em
  }
  ITEM_PEDIDO {
    long id PK
    long pedido_numero FK
    string produto_codigo FK
    int quantidade
    long preco_unitario_centavos
  }
  HISTORICO_SITUACAO {
    long id PK
    long pedido_numero FK
    string situacao
    timestamp registrado_em
  }
```

Regras do modelo:

- `pedido.numero` vem de uma sequência que só cresce. Números cancelados não voltam (3.2). No perfil `teste`, o arquivo inclui os pedidos 101 a 103 e a sequência recomeça em 104.
- `taxa_entrega_centavos`, `subtotal_centavos`, `total_centavos` e `item_pedido.preco_unitario_centavos` são nulos em rascunho e preenchidos na confirmação.
- `pedido.situacao` e `historico_situacao` são atualizados na mesma transação (12.7). Os instantes são gravados em UTC e exibidos em São Paulo.
- Endereço e telefone aceitam nulo, porque rascunhos e pedidos como o 103 podem não os ter. A completude é verificada por `Validacao.entregaCompleta`, não por restrição do banco.
- Em pedido de retirada, os campos de endereço são limpos ao salvar (6.3, 6.4).
- Dados iniciais: `produto` recebe P01 a P05 quando a base está vazia (2.1, 2.2). O carregamento só roda se `produto` estiver vazio (2.3).

### Dados de teste (perfil `teste`)

| Pedido | Itens (preço gravado) | Modalidade | Subtotal | Taxa | Total | Situação | Telefone e endereço |
|---|---|---|---|---|---|---|---|
| 101 | 2x P02 (12,00) + 1x P03 (6,00) | entrega | 30,00 | 5,00 (gravada direto) | 35,00 | entregue | preenchidos de exemplo |
| 102 | 1x P01 (7,00) + 1x P04 (9,00) | retirada | 16,00 | 0,00 | 16,00 | retirado | telefone de exemplo |
| 103 | 1x P02 (12,00) + 2x P03 (6,00) | entrega | 24,00 | 7,00 | 31,00 | pronto | ausentes |

Os dados do 101 e do 102 (nome, telefone, endereço) não vêm da fonte. A carga usa valores fictícios e marcados como teste. A carga de teste insere os pedidos já com os valores gravados da tabela, sem passar por `Calculo`. Assim o 101 mantém taxa de R$ 5,00 e total de R$ 35,00 mesmo com a constante em R$ 7,00 (19.4).

## Error Handling

| Situação | Resposta | Mensagem (exemplo) |
|---|---|---|
| Preço inválido | 400 com `campos[preco]` | "Informe um preço maior que zero, com até duas casas decimais." |
| Produto indisponível no item | 422 | "Croissant está indisponível." |
| Quantidade inválida | 400 com `campos[quantidade]` | "A quantidade deve ser um número inteiro maior que zero." |
| Confirmar sem itens | 422 | "Inclua ao menos um item." |
| Produto ficou indisponível antes de confirmar | 422 com o item afetado | "Cappuccino ficou indisponível. Remova o item." |
| Telefone inválido | 400 | "Informe o telefone com DDD." |
| Entrega incompleta (confirmar ou sair) | 422 com `pendencias[]` | "Faltam: telefone, rua, número." |
| CEP com tamanho errado | 400, sem consulta ao ViaCEP | "O CEP deve ter 8 dígitos." |
| ViaCEP sem resposta, erro ou CEP não encontrado | 404 ou 502 com mensagem. A interface libera a digitação | "Não foi possível buscar o CEP. Digite o endereço." |
| Transição de situação inválida | 409, situação mantida | "Não é possível ir de Pronto para Entregue." |
| Cancelar sem motivo | 400, situação mantida | "Informe o motivo do cancelamento." |
| Cancelar após saída, entrega ou retirada | 409 | "Este pedido não pode mais ser cancelado." |
| Alterar itens fora de rascunho | 409 | "Itens só podem ser alterados antes da confirmação." |
| Pedido inexistente | 404 | "Pedido não encontrado." |

Outras regras:

- Fora do Horário_de_Atendimento, `confirmar` responde 200 e inclui `avisos: ["Fora do horário de atendimento (8h às 18h)."]`. Não é erro (11.1, 11.2).
- Falha de ViaCEP nunca bloqueia o pedido. O timeout é de 3 s.
- Toda operação que muda um pedido é transacional. Se o registro no histórico falhar, a mudança de situação é desfeita.
- Mensagens inesperadas (500) mostram texto genérico em português, sem detalhes internos.

## Testing Strategy

### Abordagens

- **Propriedade (jqwik, JUnit 5):** domínio puro, sem Spring e sem banco. Cada propriedade roda 100 iterações no mínimo (`@Property(tries = 100)`, ou mais quando o gerador for barato). Cada teste leva o comentário `Feature: sistema-pedidos-cafe-aurora, Property N: <título>`.
- **Exemplo (JUnit 5 + Spring Boot Test, MockMvc):** fluxos da API, DTOs, carga inicial, os três pedidos de teste e o roteiro de aceite 1 a 11 do briefing.
- **Integração:** H2 em arquivo (reinício do contexto mantém dados) e `ViaCepClient` contra um servidor HTTP simulado (sucesso, 404, timeout, erro 500).
- **Interface (Vitest + Testing Library):** exemplos para busca de CEP sem sobrescrever número, complemento e referência, formato `R$`, bloco de endereço na entrega e ausência dele na retirada, e destaque de pendências. Não há testes de propriedade para renderização.
- **Smoke:** ausência de rotas `DELETE`, ausência de login, perfil padrão sem pedidos, arquivo H2 distinto no perfil `teste` e `127.0.0.1:8082` no `docker-compose.yml`.

### Geradores principais (jqwik)

- `Produto` com código, preço de 1 a 100000 centavos e disponibilidade aleatória.
- `Pedido` com 1 a 8 itens, quantidade de 1 a 50, modalidade, telefone e endereço presentes ou ausentes em combinações aleatórias.
- Sequências de comandos (criar, editar, confirmar, avançar, cancelar, alterar preço de produto, desativar produto) para os testes de modelo.
- `Instant` em qualquer momento de um ano, com viés para as bordas 8h e 18h de São Paulo.

### Cobertura por requisito

| Requisito | Estratégia principal |
|---|---|
| 1 | Propriedades 6, 16, 19 e exemplos |
| 2 | Exemplo e integração |
| 3 | Propriedades 1, 16, 17 e exemplos |
| 4 | Propriedades 4, 5 e exemplos |
| 5 | Propriedades 7, 8 e exemplos |
| 6 | Propriedade 8 e exemplos |
| 7 | Propriedade 7, integração com ViaCEP simulado, exemplos de interface |
| 8 | Propriedade 1 e exemplo da constante de R$ 7,00 |
| 9 | Propriedades 2 e 3 e exemplos |
| 10 | Propriedades 8 e exemplos |
| 11 | Propriedade 20 e exemplos de borda |
| 12 | Propriedades 9, 10, 11 e exemplos de interface |
| 13 | Propriedade 12 |
| 14 | Propriedade 13 e exemplo do pedido 103 |
| 15 | Propriedades 14, 15 e smoke |
| 16 | Propriedades 15, 18 e exemplos |
| 17 | Exemplos e smoke de interface |
| 18 | Smoke e integração |
| 19 | Smoke e exemplos |

## Correctness Properties

*Uma propriedade é uma característica que vale para toda execução válida do sistema. Cada uma liga a especificação em linguagem natural a uma verificação automática.*

### Property 1: Cálculo de valores

*Para qualquer* lista de itens (produto, quantidade inteira positiva) e modalidade, o subtotal é a soma de quantidade × preço em centavos, a taxa é a constante `Calculo.TAXA_ENTREGA` (700 centavos) se a modalidade é entrega e zero se é retirada, e o total é subtotal mais taxa. Alterar a lista de itens de um rascunho produz o novo cálculo para os itens atuais.

**Validates: Requirements 3.4, 8.1, 8.2, 8.3, 8.4, 8.6**

### Property 2: Pedido confirmado não muda com o catálogo nem com o valor da taxa

*Para qualquer* pedido confirmado e qualquer sequência de alterações de preço ou desativação de produto, a leitura posterior do pedido devolve itens, preços unitários, taxa, subtotal e total idênticos aos de antes da sequência. A mesma garantia vale quando o valor da constante da taxa muda em uma versão futura: no teste, novos pedidos são confirmados com uma taxa diferente da constante atual (passada como argumento a `Pedido.confirmar`), e o pedido anterior, relido do banco, mantém a taxa gravada.

**Validates: Requirements 1.3, 9.2, 9.3**

### Property 3: A confirmação grava os valores em vigor

*Para qualquer* rascunho válido, ao confirmar, o preço unitário gravado de cada item é o preço do catálogo naquele instante, a taxa gravada (`taxaEntregaCentavos`) é a taxa da modalidade (700 centavos em entrega, zero em retirada), e subtotal e total gravados são os calculados a partir deles.

**Validates: Requirements 9.1**

### Property 4: Valores enviados pelo cliente são ignorados

*Para quaisquer* valores arbitrários de preço unitário, subtotal, taxa e total enviados na requisição, o pedido resultante tem os valores calculados pelo servidor com o catálogo vigente e a constante da taxa.

**Validates: Requirements 4.4**

### Property 5: Validação de itens

*Para qualquer* item, a inclusão é aceita se e somente se o produto está disponível e a quantidade é um inteiro maior que zero. Quando recusada, o pedido permanece igual ao anterior.

**Validates: Requirements 4.1, 4.2**

### Property 6: Validação de preço

*Para qualquer* texto de preço, o cadastro ou a edição é aceito se e somente se o valor é maior que zero e tem até duas casas decimais.

**Validates: Requirements 1.6**

### Property 7: Validação de telefone e CEP

*Para qualquer* texto, o telefone é válido se e somente se, ignorando espaços, parênteses e hífens, tem 10 ou 11 dígitos. O CEP é válido se e somente se tem exatamente oito dígitos numéricos. Um CEP inválido nunca provoca consulta ao Serviço_de_CEP.

**Validates: Requirements 5.2, 7.1**

### Property 8: Completude da entrega e confirmação

*Para qualquer* pedido de entrega, `entregaCompleta` é verdadeiro se e somente se o telefone é válido e CEP, rua, número, bairro, cidade e UF estão preenchidos (complemento e referência não contam). A confirmação é aceita se e somente se o pedido tem ao menos um item, nome, telefone válido e, quando é entrega, é completa. Quando recusada por dados faltantes, a lista de pendências contém exatamente os campos ausentes. Em retirada, o endereço nunca é exigido.

**Validates: Requirements 5.1, 6.2, 6.3, 10.1**

### Property 9: Transições de situação

*Para qualquer* modalidade e qualquer par de situações, a transição é aceita se e somente se o destino é a próxima etapa da sequência da modalidade (entrega: confirmado, em preparo, pronto, saiu para entrega, entregue. Retirada: confirmado, em preparo, pronto, retirado) ou o cancelamento permitido. Qualquer outra tentativa é recusada e a situação não muda.

**Validates: Requirements 12.1, 12.2, 12.3**

### Property 10: Histórico de situações

*Para qualquer* sequência de mudanças aceitas, o histórico do pedido tem uma entrada por mudança, na mesma ordem e com instantes não decrescentes. Mudanças recusadas não geram entrada.

**Validates: Requirements 12.7**

### Property 11: Entrega incompleta não sai

*Para qualquer* pedido de entrega que não é completo, a mudança para "saiu para entrega" é recusada, com a lista de pendências, e a situação não muda.

**Validates: Requirements 12.8**

### Property 12: Fila da Cozinha

*Para qualquer* conjunto de pedidos, a Fila_da_Cozinha contém exatamente os pedidos, de entrega e de retirada, em situação "confirmado" ou "em preparo". Pedidos em rascunho, prontos, cancelados ou posteriores não aparecem.

**Validates: Requirements 13.1, 13.2, 13.3, 15.5**

### Property 13: Fila de Entregas

*Para qualquer* conjunto de pedidos, a Fila_de_Entregas contém exatamente os pedidos de entrega completos em situação "pronto" ou "saiu para entrega". Isso exclui retiradas, entregas sem endereço ou telefone (mesmo prontas), cancelados, rascunhos e entregues. Se um pedido excluído por dados incompletos passa a ser completo e está em situação elegível, ele passa a constar na fila.

**Validates: Requirements 14.1, 14.2, 14.3, 14.4, 14.6, 14.7, 15.5**

### Property 14: Regras de cancelamento

*Para qualquer* pedido e qualquer motivo, o cancelamento é aceito se e somente se a situação é anterior à saída para entrega (entrega) ou à retirada (retirada) e o motivo contém ao menos um caractere que não é espaço. Quando aceito, a situação passa a "cancelado" e o motivo é gravado. Quando recusado, a situação permanece.

**Validates: Requirements 15.1, 15.2, 15.3, 15.4**

### Property 15: Pedido cancelado continua consultável

*Para qualquer* pedido salvo, em qualquer situação, inclusive cancelado, a busca pelo número devolve o mesmo pedido, com itens, valores e, se houver, o motivo do cancelamento.

**Validates: Requirements 15.6, 16.1**

### Property 16: Identificadores únicos

*Para qualquer* sequência de cadastros de produtos e de criações de pedidos, intercalada com cancelamentos, os códigos de produto são distintos entre si e os números de pedido são distintos entre si e nunca reutilizados.

**Validates: Requirements 1.1, 3.1, 3.2**

### Property 17: Itens imutáveis depois da confirmação

*Para qualquer* pedido em situação diferente de rascunho e qualquer tentativa de adicionar, remover ou alterar itens ou quantidades, a tentativa é recusada e o pedido permanece idêntico.

**Validates: Requirements 3.6**

### Property 18: Filtros do Acompanhamento

*Para qualquer* conjunto de pedidos e qualquer combinação de filtros de situação e modalidade, o resultado contém exatamente os pedidos que satisfazem todos os filtros informados.

**Validates: Requirements 16.3, 16.4, 16.5**

### Property 19: Busca de produtos por trecho do nome

*Para qualquer* catálogo e qualquer trecho de texto, a busca devolve exatamente os produtos cujo nome contém o trecho, sem diferenciar maiúsculas, minúsculas e acentos. Isso inclui qualquer trecho tirado do nome de um produto, com a caixa trocada.

**Validates: Requirements 1.5**

### Property 20: Aviso de horário sem bloqueio

*Para qualquer* instante e qualquer pedido válido, a confirmação é aceita. A resposta traz o aviso de horário se e somente se a hora em São Paulo está fora do intervalo de 8h (inclusive) a 18h (exclusive).

**Validates: Requirements 11.1, 11.2**
