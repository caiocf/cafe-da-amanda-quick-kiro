# Implementation Plan

## Overview

O plano tem cinco entregas, cada uma testável sozinha ao final. A linguagem é Java 21 (Spring Boot) no backend e TypeScript (React + Vite) na interface, conforme o design. Testes de propriedade usam jqwik com no mínimo 100 iterações. Cada entrega termina com um checkpoint que descreve o que a Bia ou a equipe pode conferir.

| Entrega | O que dá para testar ao final |
|---|---|
| 1. Base e Catálogo | Cadastrar, buscar, editar e desativar produtos. Os cinco produtos iniciais aparecem. |
| 2. Pedido com preço gravado | Criar rascunho, corrigir itens, confirmar e ver que mudar o preço não altera o pedido. |
| 3. Contato, endereço, CEP e horário | Entrega com endereço por CEP, retirada sem endereço, avisos do que falta e aviso fora do horário. |
| 4. Situações, filas e cancelamento | Cozinha (dentro de Acompanhamento), fila do Rui, fluxo de status, cancelamento e busca. |
| 5. Dados de teste e execução local | Pedidos 101 a 103 em base separada, Docker Compose em 127.0.0.1:8082 e o roteiro de aceite. |

## Tasks

- [x] 1. Entrega 1: Base do projeto e Catálogo
  - [x] 1.1 Criar o projeto Maven com Java 21, Spring Boot, JPA, Validation, H2 em arquivo, JUnit 5 e jqwik
    - Criar os pacotes `dominio`, `aplicacao`, `infra` e `web`
    - Configurar o perfil padrão com arquivo `./dados/aurora`, porta 8082 ligada a 127.0.0.1 e sem login
    - _Requirements: 18.1, 18.2, 18.3_
  - [x] 1.2 Implementar `Dinheiro` (centavos), `Validacao.precoValido`, a normalização de texto (caixa e acento) e a entidade `Produto`
    - _Requirements: 1.6, 8.6_
  - [x] 1.3 Escrever teste de propriedade para validação de preço
    - **Property 6: Validação de preço**
    - **Validates: Requirements 1.6**
  - [x] 1.4 Implementar persistência e `CatalogoServico` com cadastro, edição, desativação e busca por trecho do nome
    - Gerar código único de produto, sem operação de exclusão e com chave estrangeira `RESTRICT`
    - Carregar P01 a P05 só quando `produto` estiver vazio, sem criar pedidos
    - _Requirements: 1.1, 1.2, 1.3, 1.4, 1.5, 2.1, 2.2, 2.3_
  - [x] 1.5 Escrever teste de propriedade para a busca de produtos
    - **Property 19: Busca de produtos por trecho do nome**
    - **Validates: Requirements 1.5**
  - [x] 1.6 Criar os endpoints `/api/produtos` e o tratamento de erros `application/problem+json` em português
    - _Requirements: 1.1, 1.2, 1.3, 1.5, 1.6_
  - [x] 1.7 Criar a interface React + TypeScript com Vite (Node pelo Docker, `node:24-bookworm-slim`), a navegação com as quatro telas, `formatarReais` e a `CatalogoPage`
    - A tela de Catálogo tem busca, cadastro, edição e botão Desativar
    - _Requirements: 1.1, 1.2, 1.3, 1.5, 17.1, 17.2, 17.3_
  - [x] 1.8 Escrever testes de exemplo: carga inicial, reinício do contexto sem recarregar dados, API do catálogo, ausência de rota `DELETE` em produtos e `formatarReais`
    - _Requirements: 1.2, 1.4, 2.1, 2.2, 2.3, 17.3_
  - [x] 1.9 Checkpoint: Entrega 1
    - Rodar todos os testes. Conferir no navegador: cinco produtos, Croissant indisponível, busca por "cap" achando Cappuccino, edição de preço e desativação

- [x] 2. Entrega 2: Pedido com preço gravado na confirmação
  - [x] 2.1 Implementar o domínio `Pedido`, `ItemPedido`, `Modalidade`, `Pagamento`, `Situacao` e `Calculo`
    - Declarar `Calculo.TAXA_ENTREGA` (700 centavos) como único ponto da taxa, com `taxaPara(modalidade)`: entrega usa a constante e retirada usa zero
    - Em rascunho, calcular com o catálogo vigente e a taxa da modalidade. Depois de confirmado, usar só os valores gravados
    - `Pedido.confirmar` recebe a taxa como argumento, para os testes poderem simular outro valor da constante
    - `ItemPedido.precoUnitarioCentavos` e a taxa gravada não têm alteração depois da confirmação
    - _Requirements: 8.1, 8.2, 8.3, 8.4, 8.5, 8.6, 9.1, 9.5_
  - [x] 2.2 Escrever teste de propriedade para o cálculo
    - **Property 1: Cálculo de valores**
    - **Validates: Requirements 3.4, 8.1, 8.2, 8.3, 8.4, 8.6**
  - [x] 2.3 Implementar persistência de `pedido`, `item_pedido` e `historico_situacao`, e a sequência de números
    - A taxa fica só na coluna `taxa_entrega_centavos` do pedido, gravada na confirmação. Sem tabela, serviço ou endpoint de configuração
    - _Requirements: 3.1, 3.2, 9.1_
  - [x] 2.4 Implementar `PedidoServico`: criar rascunho, editar itens, recalcular, confirmar e gravar valores
    - Recusar item indisponível, quantidade que não seja inteiro positivo, confirmação sem itens e produto que ficou indisponível antes de confirmar
    - Descartar preço, subtotal, taxa e total enviados pelo cliente
    - Recusar alteração de itens fora do rascunho
    - Registrar a situação "confirmado" no histórico
    - _Requirements: 3.1, 3.2, 3.3, 3.4, 3.5, 3.6, 4.1, 4.2, 4.3, 4.4, 4.5, 9.1, 9.4, 9.5_
  - [x] 2.5 Escrever teste de propriedade: pedido confirmado não muda com o catálogo nem com o valor da taxa
    - **Property 2: Pedido confirmado não muda com o catálogo nem com o valor da taxa**
    - **Validates: Requirements 1.3, 9.2, 9.3**
  - [x] 2.6 Escrever teste de propriedade: a confirmação grava os valores em vigor
    - **Property 3: A confirmação grava os valores em vigor**
    - **Validates: Requirements 9.1**
  - [x] 2.7 Escrever teste de propriedade: valores enviados pelo cliente são ignorados
    - **Property 4: Valores enviados pelo cliente são ignorados**
    - **Validates: Requirements 4.4**
  - [x] 2.8 Escrever teste de propriedade para validação de itens
    - **Property 5: Validação de itens**
    - **Validates: Requirements 4.1, 4.2**
  - [x] 2.9 Escrever teste de propriedade para identificadores únicos
    - **Property 16: Identificadores únicos**
    - **Validates: Requirements 1.1, 3.1, 3.2**
  - [x] 2.10 Escrever teste de propriedade: itens imutáveis depois da confirmação
    - **Property 17: Itens imutáveis depois da confirmação**
    - **Validates: Requirements 3.6**
  - [x] 2.11 Criar os endpoints `POST /api/pedidos`, `PUT /api/pedidos/{numero}`, `POST /api/pedidos/{numero}/confirmar`, `GET /api/pedidos/{numero}`
    - Aceitar modalidade, pagamento (dinheiro, Pix ou cartão) e observações livres
    - A resposta devolve a taxa gravada e não traz prazo estimado. Não há endpoint para alterar a taxa
    - _Requirements: 3.1, 3.3, 3.5, 5.3, 5.4, 5.5, 5.6, 8.5, 16.1, 16.2, 16.6_
  - [x] 2.12 Criar a `NovoPedidoPage` básica: nome, itens (só produtos disponíveis), modalidade, pagamento, observações, salvar rascunho, corrigir itens, confirmar e exibir os valores calculados pelo servidor
    - _Requirements: 3.3, 3.4, 4.1, 5.3, 5.4, 5.5, 17.2, 17.3_
  - [x] 2.13 Escrever testes de exemplo de API e interface: o cenário de aceite 1 (entrega, total R$ 37,00), o 2 em valores (retirada, total R$ 30,00), o 4 (Croissant), o 7 (buscar e trocar item), o 11 (mudar preço) e a ausência de endpoint ou tela para alterar a taxa
    - _Requirements: 3.3, 4.1, 8.5, 9.2, 9.4, 16.1, 16.2_
  - [x] 2.14 Checkpoint: Entrega 2
    - Rodar todos os testes. Conferir: criar rascunho, trocar item, confirmar, alterar o preço do P02 e ver que o pedido confirmado mantém o preço antigo

- [x] 3. Entrega 3: Contato, endereço, CEP e horário
  - [x] 3.1 Implementar em `Validacao` o telefone (10 ou 11 dígitos), o CEP (oito dígitos), `pendenciasEntrega` e `entregaCompleta`
    - _Requirements: 5.2, 6.2, 7.1, 10.1_
  - [x] 3.2 Escrever teste de propriedade para telefone e CEP
    - **Property 7: Validação de telefone e CEP**
    - **Validates: Requirements 5.2, 7.1**
  - [x] 3.3 Escrever teste de propriedade para completude da entrega e confirmação
    - **Property 8: Completude da entrega e confirmação**
    - **Validates: Requirements 5.1, 6.2, 6.3, 10.1**
  - [x] 3.4 Estender `PedidoServico`: exigir nome e telefone válido na confirmação, exigir endereço completo na entrega, listar pendências, limpar endereço em retirada, permitir trocar a modalidade no rascunho e `PATCH /api/pedidos/{numero}/contato` para completar dados depois de confirmar
    - Incluir o aviso de horário na resposta de confirmação, sem bloquear
    - _Requirements: 5.1, 5.2, 6.3, 6.4, 6.5, 10.1, 10.3, 10.4, 11.1, 11.2_
  - [x] 3.5 Implementar `HorarioAtendimento` no fuso America/Sao_Paulo (8h inclusive, 18h exclusive) com relógio injetado
    - _Requirements: 11.1, 11.3_
  - [x] 3.6 Escrever teste de propriedade para o aviso de horário
    - **Property 20: Aviso de horário sem bloqueio**
    - **Validates: Requirements 11.1, 11.2**
  - [x] 3.7 Implementar `ViaCepClient` (limite de 3 s), `CepServico` e `GET /api/cep/{cep}`
    - CEP inválido não chama o ViaCEP. Não encontrado, erro e tempo esgotado devolvem mensagem em português
    - _Requirements: 7.1, 7.2, 7.3, 7.4_
  - [x] 3.8 Estender a `NovoPedidoPage`: telefone, bloco de endereço só na entrega, busca de CEP que preenche rua, bairro, cidade e UF sem tocar em número, complemento e referência, campos sempre editáveis, destaque do que falta e aviso de horário
    - _Requirements: 5.1, 6.1, 6.3, 6.5, 7.3, 7.4, 7.5, 10.2, 11.1_
  - [x] 3.9 Escrever testes de exemplo e integração: ViaCEP simulado (sucesso, não encontrado, tempo esgotado, erro 500), instantes UTC nas bordas de 8h e 18h, retirada sem endereço, completar dados depois de confirmar, e os cenários de aceite 2, 5 e 6
    - _Requirements: 6.3, 6.4, 7.2, 7.3, 7.4, 10.3, 10.4, 11.3_
  - [x] 3.10 Checkpoint: Entrega 3
    - Rodar todos os testes. Conferir: entrega com CEP preenchendo o endereço, falha de CEP com digitação manual, retirada sem endereço, recusa de entrega sem telefone ou rua, e aviso às 19h

- [x] 4. Entrega 4: Situações, filas, cancelamento e Acompanhamento
  - [x] 4.1 Implementar `FluxoSituacao` (sequências de entrega e de retirada, cancelamento permitido) e `Filas` (cozinha e entregas)
    - Cozinha: confirmado e em preparo, entrega e retirada. Entregas: entrega completa em pronto ou saiu para entrega
    - _Requirements: 12.1, 12.2, 12.3, 13.1, 13.2, 13.3, 14.1, 14.2, 14.3, 14.4, 14.6, 14.7_
  - [x] 4.2 Estender `PedidoServico`: avançar situação, registrar histórico, bloquear a saída de entrega incompleta, cancelar com motivo, listar com filtros e montar as filas
    - Pedidos nunca são excluídos. Cancelado continua na busca com o motivo
    - _Requirements: 12.1, 12.2, 12.3, 12.7, 12.8, 15.1, 15.2, 15.3, 15.4, 15.5, 15.6, 15.7_
  - [x] 4.3 Escrever teste de propriedade para transições de situação
    - **Property 9: Transições de situação**
    - **Validates: Requirements 12.1, 12.2, 12.3**
  - [x] 4.4 Escrever teste de propriedade para o histórico de situações
    - **Property 10: Histórico de situações**
    - **Validates: Requirements 12.7**
  - [x] 4.5 Escrever teste de propriedade: entrega incompleta não sai
    - **Property 11: Entrega incompleta não sai**
    - **Validates: Requirements 12.8**
  - [x] 4.6 Escrever teste de propriedade para a fila da Cozinha
    - **Property 12: Fila da Cozinha**
    - **Validates: Requirements 13.1, 13.2, 13.3, 15.5**
  - [x] 4.7 Escrever teste de propriedade para a fila de Entregas
    - **Property 13: Fila de Entregas**
    - **Validates: Requirements 14.1, 14.2, 14.3, 14.4, 14.6, 14.7, 15.5**
  - [x] 4.8 Escrever teste de propriedade para as regras de cancelamento
    - **Property 14: Regras de cancelamento**
    - **Validates: Requirements 15.1, 15.2, 15.3, 15.4**
  - [x] 4.9 Escrever teste de propriedade: pedido cancelado continua consultável
    - **Property 15: Pedido cancelado continua consultável**
    - **Validates: Requirements 15.6, 16.1**
  - [x] 4.10 Escrever teste de propriedade para os filtros do Acompanhamento
    - **Property 18: Filtros do Acompanhamento**
    - **Validates: Requirements 16.3, 16.4, 16.5**
  - [x] 4.11 Criar os endpoints `POST /api/pedidos/{numero}/situacao`, `POST /api/pedidos/{numero}/cancelar`, `GET /api/pedidos?situacao=&modalidade=`, `GET /api/filas/cozinha` e `GET /api/filas/entregas`
    - As filas devolvem os campos de exibição definidos nos requisitos 13.4 e 14.5
    - _Requirements: 12.1, 12.2, 12.3, 13.4, 14.5, 15.1, 15.2, 16.3, 16.4, 16.5_
  - [x] 4.12 Criar a `AcompanhamentoPage` com duas visões por abas, "Pedidos" e "Cozinha"
    - Pedidos: busca por número, filtros de situação e modalidade, detalhe com itens, preços e taxa gravados, histórico, motivo de cancelamento, pendências em destaque, botão Cancelar com motivo obrigatório e botão Marcar retirado
    - Cozinha: fila com número, itens, quantidades, modalidade e observações, e botões Em preparo e Pronto, para entregas e retiradas
    - _Requirements: 12.5, 12.6, 13.4, 15.1, 15.2, 15.3, 16.1, 16.2, 16.3, 16.4, 16.5, 16.6, 17.4_
  - [x] 4.13 Criar a `EntregasPage` com a fila do Rui (número, cliente, telefone, endereço, referência, observações e situação) e os botões Saiu para entrega e Entregue
    - _Requirements: 12.4, 14.5_
  - [x] 4.14 Escrever testes de exemplo e de interface: cenários de aceite 6, 8, 9 e 10, motivo vazio bloqueado, pedido inexistente, e as visões Cozinha e Pedidos
    - _Requirements: 12.4, 12.5, 12.6, 13.4, 14.5, 15.3, 15.6, 16.2, 16.6_
  - [x] 4.15 Checkpoint: Entrega 4
    - Rodar todos os testes. Conferir: uma entrega e uma retirada aparecem na visão Cozinha. Ao marcar pronto, só a entrega vai para o Rui. O fluxo não deixa pular etapas. Cancelar sem motivo é bloqueado e, com motivo, o pedido some das filas mas continua na busca

- [x] 5. Entrega 5: Dados de teste, execução local e conferência final
  - [x] 5.1 Criar o perfil `teste` com arquivo H2 próprio (`./dados/teste/aurora-teste`) e a carga dos pedidos 101, 102 e 103 com os valores gravados, sequência recomeçando em 104
    - 101: taxa R$ 5,00 e total R$ 35,00. 103: pronto, sem endereço e sem telefone
    - Dados fictícios de cliente nos pedidos 101 e 102 ficam identificados como teste
    - _Requirements: 19.1, 19.3_
  - [x] 5.2 Escrever testes de exemplo e smoke: perfil padrão sem pedidos e sem os dados de teste, arquivos H2 distintos, 101 com taxa R$ 5,00 mesmo com a constante em R$ 7,00, e 103 fora da fila de Entregas com pendências de endereço e telefone
    - _Requirements: 19.1, 19.2, 19.3, 19.4, 19.5_
  - [x] 5.3 Criar o `Dockerfile`, o `docker-compose.yml` publicando `127.0.0.1:8082:8082` com volume de dados, e o script que compila a interface com `node:24-bookworm-slim` e copia a saída para `src/main/resources/static`
    - Maven e Java ficam locais. Não publicar em servidor externo
    - _Requirements: 18.1, 18.2, 18.3, 18.4_
  - [x] 5.4 Escrever testes de smoke: nenhuma rota `DELETE`, nenhum login, `127.0.0.1:8082` no `docker-compose.yml` e persistência depois de reiniciar o contexto
    - _Requirements: 15.7, 18.1, 18.2, 18.3_
  - [x] 5.5 Escrever um teste de integração ponta a ponta com o roteiro de aceite 1 a 11 do briefing, usando o perfil `teste`
    - _Requirements: 4.1, 6.3, 7.4, 8.2, 8.3, 9.2, 10.1, 12.3, 13.1, 14.3, 15.3, 19.4_
  - [x] 5.6 Checkpoint final
    - Rodar todos os testes e subir com `docker compose up`. Conferir em http://127.0.0.1:8082 o roteiro de aceite da Bia, com o pedido 103 no perfil `teste`
    - Conferido: 134 testes Java e 23 da tela passaram. Imagem subida pelo Compose em 127.0.0.1:8082 (foi preciso `docker start` para concluir a subida). Pedido 101 manteve R$ 35,00, 103 ficou fora da fila de Entregas com 422 ao sair, 104 foi entregue por R$ 37,00, e os quatro pedidos ficaram iguais depois de parar e iniciar o contêiner

## Notes

- Todas as tarefas são obrigatórias, inclusive os testes de propriedade, que protegem as regras de dinheiro, situação e filas.
- Na Entrega 2, a confirmação ainda não exige telefone nem endereço. Essas exigências chegam na Entrega 3, e a confirmação de pedidos de retirada e entrega só fica completa depois dela.
- A visão Cozinha fica dentro de Acompanhamento, por decisão da oficina. O requisito 17.4 já permite "tela ou visão própria".
- O catálogo inicial e a lista de pedidos do atendimento começam sem pedidos. Os pedidos 101 a 103 só existem no perfil `teste`.
- Cada propriedade do design tem exatamente um teste de propriedade.

## Task Dependency Graph

```json
{
"waves": [
  { "id": 0, "tasks": ["1.1"] },
  { "id": 1, "tasks": ["1.2"] },
  { "id": 2, "tasks": ["1.3", "1.4"] },
  { "id": 3, "tasks": ["1.5", "1.6"] },
  { "id": 4, "tasks": ["1.7", "1.8"] },
  { "id": 5, "tasks": ["1.9"] },
  { "id": 6, "tasks": ["2.1"] },
  { "id": 7, "tasks": ["2.2", "2.3"] },
  { "id": 8, "tasks": ["2.4"] },
  { "id": 9, "tasks": ["2.5", "2.6", "2.7", "2.8", "2.9", "2.10", "2.11"] },
  { "id": 10, "tasks": ["2.12", "2.13"] },
  { "id": 11, "tasks": ["2.14"] },
  { "id": 12, "tasks": ["3.1", "3.5", "3.7"] },
  { "id": 13, "tasks": ["3.2", "3.3", "3.4"] },
  { "id": 14, "tasks": ["3.6", "3.8", "3.9"] },
  { "id": 15, "tasks": ["3.10"] },
  { "id": 16, "tasks": ["4.1"] },
  { "id": 17, "tasks": ["4.2"] },
  { "id": 18, "tasks": ["4.3", "4.4", "4.5", "4.6", "4.7", "4.8", "4.9", "4.10", "4.11"] },
  { "id": 19, "tasks": ["4.12", "4.13", "4.14"] },
  { "id": 20, "tasks": ["4.15"] },
  { "id": 21, "tasks": ["5.1"] },
  { "id": 22, "tasks": ["5.2", "5.3"] },
  { "id": 23, "tasks": ["5.4", "5.5"] },
  { "id": 24, "tasks": ["5.6"] }
]
}
```
