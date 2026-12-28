# Requirements Document

## Introduction

O Café da Amanda perdeu dois pedidos anotados em papel e hoje a atendente calcula valores de cabeça. Esta primeira versão entrega uma página web local, usada pelo atendente, para registrar e acompanhar pedidos recebidos presencialmente, por telefone ou por WhatsApp (digitados à mão). Ficam fora do escopo: loja virtual, pagamento online e integração automática com WhatsApp.

Fontes: e-mail da Marina (14, 20 e 21/12), ata de 15/12 com adendo de 21/12, política de entregas de 18/12 (vigente em 19/12), catálogo, conversas de WhatsApp, pedidos existentes, briefing do Quick e as decisões registradas em oficina.md. Quando o briefing e oficina.md divergem, vale oficina.md. Decisão posterior do usuário: a Taxa_de_Entrega é uma constante fixa de R$ 7,00 na entrega (R$ 0,00 na retirada), sem configuração por API ou tela.

## Glossary

- **Sistema_de_Pedidos**: a aplicação web local, com API REST e persistência em arquivo, usada pelo Atendente.
- **Atendente**: pessoa do balcão (Bia) que digita e acompanha pedidos.
- **Cozinha**: perfil (Leo) que prepara pedidos de entrega e de retirada.
- **Entregador**: perfil (Rui) que realiza as entregas.
- **Catálogo**: conjunto de Produtos cadastrados.
- **Produto**: item vendável com código, nome, categoria, preço em reais e disponibilidade.
- **Produto_Indisponível**: Produto marcado como não disponível ou desativado.
- **Pedido**: registro de venda com número, cliente, itens, modalidade, pagamento, valores e situação.
- **Rascunho**: Pedido salvo com número, ainda não confirmado e editável.
- **Modalidade**: "entrega" ou "retirada".
- **Telefone_Válido**: telefone com DDD, contendo 10 ou 11 dígitos numéricos.
- **Endereço_Completo**: CEP, rua, número, bairro, cidade e UF preenchidos; complemento e referência são opcionais.
- **Entrega_Completa**: Pedido de entrega com Endereço_Completo e Telefone_Válido.
- **Taxa_de_Entrega**: valor fixo cobrado em entregas, R$ 7,00 (700 centavos) desde 19/12/2026, definido como constante em um único ponto do domínio. Não é configurável pela API nem pela interface.
- **Situação**: estado do Pedido. Entrega: rascunho, confirmado, em preparo, pronto, saiu para entrega, entregue, cancelado. Retirada: rascunho, confirmado, em preparo, pronto, retirado, cancelado.
- **Fila_da_Cozinha**: lista de Pedidos que a Cozinha precisa preparar.
- **Fila_de_Entregas**: lista de Pedidos que o Entregador precisa levar.
- **Serviço_de_CEP**: serviço público ViaCEP, consultado para preencher endereço.
- **Horário_de_Atendimento**: das 8h às 18h no fuso de São Paulo.
- **Dados_de_Teste**: massa de dados separada da base operacional, com os exemplos 101, 102 e 103.

## Requirements

### Requirement 1: Cadastro e manutenção do Catálogo

**User Story:** Como Atendente, quero cadastrar, editar e desativar produtos, para manter preços e disponibilidade corretos sem perder o histórico de vendas.

#### Acceptance Criteria

1. WHEN o Atendente informa nome, categoria e preço válidos, THE Sistema_de_Pedidos SHALL cadastrar o Produto com um código único.
2. WHEN o Atendente edita nome, categoria, preço ou disponibilidade de um Produto, THE Sistema_de_Pedidos SHALL salvar a alteração.
3. WHEN o Atendente desativa um Produto, THE Sistema_de_Pedidos SHALL marcá-lo como Produto_Indisponível e manter o registro e as vendas anteriores.
4. THE Sistema_de_Pedidos SHALL NOT permitir a exclusão de um Produto que conste em algum Pedido.
5. WHEN o Atendente digita parte do nome de um Produto na busca do Catálogo, THE Sistema_de_Pedidos SHALL listar os Produtos cujo nome contém o texto, sem diferenciar maiúsculas, minúsculas e acentos.
6. IF o preço informado não for um valor maior que zero com até duas casas decimais, THEN THE Sistema_de_Pedidos SHALL rejeitar o cadastro ou a edição e informar o motivo.

### Requirement 2: Catálogo inicial

**User Story:** Como Atendente, quero começar com os produtos da planilha, para registrar pedidos desde o primeiro uso.

#### Acceptance Criteria

1. WHEN o Sistema_de_Pedidos é iniciado pela primeira vez com a base operacional vazia, THE Sistema_de_Pedidos SHALL carregar os Produtos P01 Espresso (Bebidas, R$ 7,00), P02 Cappuccino (Bebidas, R$ 12,00), P03 Pão de queijo (Salgados, R$ 6,00), P04 Bolo de cenoura (Doces, R$ 9,00) e P05 Croissant (Salgados, R$ 11,00, indisponível).
2. WHEN o Sistema_de_Pedidos carrega a base operacional inicial, THE Sistema_de_Pedidos SHALL manter a lista de Pedidos vazia.
3. WHEN o Sistema_de_Pedidos é reiniciado, THE Sistema_de_Pedidos SHALL manter os Produtos e Pedidos já gravados sem recarregar os dados iniciais.

### Requirement 3: Rascunho, número e correção do Pedido

**User Story:** Como Atendente, quero salvar um rascunho numerado e corrigir os itens antes de confirmar, para não perder pedidos nem confirmar algo errado.

#### Acceptance Criteria

1. WHEN o Atendente salva um novo Pedido sem confirmar, THE Sistema_de_Pedidos SHALL criá-lo como Rascunho com um número gerado automaticamente e único.
2. THE Sistema_de_Pedidos SHALL gerar números de Pedido que nunca se repetem, inclusive após cancelamentos.
3. WHILE o Pedido está como Rascunho, THE Sistema_de_Pedidos SHALL permitir ao Atendente adicionar, remover e alterar itens e quantidades.
4. WHEN o Atendente altera os itens de um Rascunho, THE Sistema_de_Pedidos SHALL recalcular subtotal e total.
5. WHEN o Atendente confirma um Rascunho válido, THE Sistema_de_Pedidos SHALL mudar a Situação para "confirmado".
6. WHILE o Pedido está em Situação diferente de Rascunho, THE Sistema_de_Pedidos SHALL NOT permitir alteração de itens e quantidades.

### Requirement 4: Validação dos itens

**User Story:** Como Atendente, quero que o sistema impeça itens inválidos, para que o valor cobrado esteja sempre certo.

#### Acceptance Criteria

1. IF o Atendente tenta incluir um Produto_Indisponível em um Pedido, THEN THE Sistema_de_Pedidos SHALL recusar a inclusão e informar que o Produto está indisponível.
2. IF a quantidade informada de um item não for um número inteiro maior que zero, THEN THE Sistema_de_Pedidos SHALL recusar o item e informar o motivo.
3. IF o Atendente tenta confirmar um Pedido sem nenhum item, THEN THE Sistema_de_Pedidos SHALL recusar a confirmação e informar que falta ao menos um item.
4. WHEN a API recebe um Pedido, THE Sistema_de_Pedidos SHALL obter o preço de cada item no Catálogo e recalcular subtotal e total, ignorando valores de preço ou total enviados pelo cliente da API.
5. IF um Produto de um Rascunho se tornar Produto_Indisponível antes da confirmação, THEN THE Sistema_de_Pedidos SHALL recusar a confirmação e indicar o item afetado.

### Requirement 5: Dados do cliente, modalidade, pagamento e observações

**User Story:** Como Atendente, quero registrar contato, modalidade, forma de pagamento e observações, para que cozinha e entrega tenham tudo o que precisam.

#### Acceptance Criteria

1. THE Sistema_de_Pedidos SHALL exigir nome do cliente e Telefone_Válido para confirmar um Pedido, tanto de entrega quanto de retirada.
2. IF o telefone informado não for um Telefone_Válido, THEN THE Sistema_de_Pedidos SHALL recusar o valor e pedir telefone com DDD.
3. THE Sistema_de_Pedidos SHALL permitir ao Atendente escolher a Modalidade "entrega" ou "retirada" em cada Pedido.
4. THE Sistema_de_Pedidos SHALL permitir registrar a forma de pagamento como dinheiro, Pix ou cartão, apenas como anotação, sem integração de cobrança.
5. THE Sistema_de_Pedidos SHALL permitir registrar observações em texto livre no Pedido.
6. THE Sistema_de_Pedidos SHALL NOT estimar ou exibir prazo de preparo ou de entrega.

### Requirement 6: Endereço de entrega

**User Story:** Como Atendente, quero campos de endereço separados e só para entrega, para que o Entregador saiba aonde ir.

#### Acceptance Criteria

1. WHERE a Modalidade é "entrega", THE Sistema_de_Pedidos SHALL oferecer os campos CEP, rua, número, complemento, bairro, cidade, UF e referência.
2. THE Sistema_de_Pedidos SHALL tratar complemento e referência como opcionais e os demais campos de endereço como obrigatórios para uma Entrega_Completa.
3. WHERE a Modalidade é "retirada", THE Sistema_de_Pedidos SHALL NOT solicitar nem exigir endereço.
4. WHEN o Atendente muda a Modalidade de "entrega" para "retirada", THE Sistema_de_Pedidos SHALL desconsiderar o endereço no Pedido e recalcular a taxa.
5. WHILE o Pedido ainda não foi confirmado, THE Sistema_de_Pedidos SHALL permitir corrigir manualmente qualquer campo de endereço.

### Requirement 7: Consulta de CEP

**User Story:** Como Atendente, quero digitar o CEP e ver o endereço preenchido, para ganhar tempo sem perder a chance de corrigir.

#### Acceptance Criteria

1. IF o CEP informado não tiver exatamente oito dígitos numéricos, THEN THE Sistema_de_Pedidos SHALL recusar o CEP e não consultar o Serviço_de_CEP.
2. WHEN o Atendente informa um CEP com oito dígitos, THE Sistema_de_Pedidos SHALL consultar o Serviço_de_CEP.
3. WHEN o Serviço_de_CEP retorna o endereço, THE Sistema_de_Pedidos SHALL preencher rua, bairro, cidade e UF, mantendo todos os campos editáveis.
4. IF o Serviço_de_CEP não encontrar o CEP, não responder ou retornar erro, THEN THE Sistema_de_Pedidos SHALL informar a falha e permitir ao Atendente digitar todos os campos manualmente.
5. WHEN o Serviço_de_CEP preenche campos já editados pelo Atendente, THE Sistema_de_Pedidos SHALL NOT sobrescrever o número, o complemento e a referência.

### Requirement 8: Cálculo de valores

**User Story:** Como Atendente, quero que o sistema calcule o total, para não usar calculadora.

#### Acceptance Criteria

1. THE Sistema_de_Pedidos SHALL calcular o subtotal como a soma de quantidade × preço do Produto de cada item.
2. WHERE a Modalidade é "entrega", THE Sistema_de_Pedidos SHALL aplicar a Taxa_de_Entrega de R$ 7,00.
3. WHERE a Modalidade é "retirada", THE Sistema_de_Pedidos SHALL aplicar taxa de R$ 0,00.
4. THE Sistema_de_Pedidos SHALL calcular o total como subtotal mais taxa.
5. THE Sistema_de_Pedidos SHALL definir a Taxa_de_Entrega como uma constante fixa de R$ 7,00 (700 centavos), declarada em um único ponto do domínio e usada em todo cálculo de taxa, sem configuração por API ou tela.
6. THE Sistema_de_Pedidos SHALL representar valores monetários com exatidão de centavos, sem erros de arredondamento.

### Requirement 9: Preservação de preço e taxa praticados

**User Story:** Como Marina, quero que pedidos antigos mantenham o preço da época, para que o histórico financeiro não mude.

#### Acceptance Criteria

1. WHEN um Pedido é confirmado, THE Sistema_de_Pedidos SHALL gravar no Pedido o preço unitário de cada item, a taxa, o subtotal e o total praticados naquele momento.
2. WHEN o preço de um Produto é alterado, THE Sistema_de_Pedidos SHALL manter inalterados os valores gravados nos Pedidos já confirmados.
3. IF o valor da constante Taxa_de_Entrega for diferente em uma versão futura do Sistema_de_Pedidos, THEN THE Sistema_de_Pedidos SHALL manter inalterada a taxa gravada (`taxaEntregaCentavos`) nos Pedidos já confirmados.
4. WHEN o preço de um Produto é alterado, THE Sistema_de_Pedidos SHALL aplicar o novo preço aos Pedidos criados ou recalculados depois da alteração, e a constante Taxa_de_Entrega em vigor aos Pedidos confirmados depois dela.
5. WHILE o Pedido está como Rascunho, THE Sistema_de_Pedidos SHALL exibir valores calculados com os preços do Catálogo e a Taxa_de_Entrega em vigor, e fixá-los na confirmação.

### Requirement 10: Confirmação e pendências de entrega

**User Story:** Como Atendente, quero ser avisada do que falta em uma entrega, para completar o pedido antes que ele trave a fila do Rui.

#### Acceptance Criteria

1. IF o Atendente tenta confirmar um Pedido de entrega que não seja uma Entrega_Completa, THEN THE Sistema_de_Pedidos SHALL recusar a confirmação e listar cada campo faltante (por exemplo, telefone, rua, número).
2. WHILE um Pedido de entrega não é uma Entrega_Completa, THE Sistema_de_Pedidos SHALL exibir em destaque, no Pedido e nas listagens, quais dados faltam.
3. WHEN o Atendente completa os dados faltantes de um Pedido de entrega, THE Sistema_de_Pedidos SHALL remover a sinalização de pendência.
4. WHILE o Pedido está em Situação diferente de cancelado, THE Sistema_de_Pedidos SHALL permitir ao Atendente completar telefone e endereço, mesmo depois da confirmação.

### Requirement 11: Horário de atendimento

**User Story:** Como Atendente, quero um aviso fora do horário, para avisar o cliente sem perder a venda.

#### Acceptance Criteria

1. WHEN o Atendente confirma um Pedido fora do Horário_de_Atendimento, THE Sistema_de_Pedidos SHALL exibir um aviso informando o horário de 8h às 18h.
2. WHEN o Atendente confirma um Pedido fora do Horário_de_Atendimento, THE Sistema_de_Pedidos SHALL concluir a confirmação normalmente.
3. THE Sistema_de_Pedidos SHALL avaliar o Horário_de_Atendimento no fuso de São Paulo, independentemente do fuso do computador.

### Requirement 12: Fluxo de situações

**User Story:** Como Atendente, quero que o pedido siga as etapas na ordem, para o histórico refletir o que aconteceu de fato.

#### Acceptance Criteria

1. WHERE a Modalidade é "entrega", THE Sistema_de_Pedidos SHALL permitir apenas a sequência confirmado, em preparo, pronto, saiu para entrega, entregue.
2. WHERE a Modalidade é "retirada", THE Sistema_de_Pedidos SHALL permitir apenas a sequência confirmado, em preparo, pronto, retirado.
3. IF alguém tenta pular, repetir ou retroceder uma etapa, THEN THE Sistema_de_Pedidos SHALL recusar a mudança e manter a Situação atual.
4. THE Sistema_de_Pedidos SHALL permitir ao Entregador marcar "saiu para entrega" e "entregue" na tela de Entregas.
5. THE Sistema_de_Pedidos SHALL permitir ao Atendente marcar "retirado" na tela de Acompanhamento.
6. THE Sistema_de_Pedidos SHALL permitir à Cozinha marcar "em preparo" e "pronto".
7. WHEN a Situação de um Pedido muda, THE Sistema_de_Pedidos SHALL registrar a data e a hora da mudança.
8. IF um Pedido de entrega que não seja Entrega_Completa tenta mudar para "saiu para entrega", THEN THE Sistema_de_Pedidos SHALL recusar a mudança e listar o que falta.

### Requirement 13: Fila da Cozinha

**User Story:** Como Leo, quero ver tudo o que preciso preparar, para não esquecer nenhuma retirada.

#### Acceptance Criteria

1. THE Sistema_de_Pedidos SHALL incluir na Fila_da_Cozinha os Pedidos de entrega e de retirada nas Situações "confirmado" e "em preparo".
2. WHEN a Cozinha marca um Pedido como "pronto", THE Sistema_de_Pedidos SHALL retirá-lo da Fila_da_Cozinha.
3. THE Sistema_de_Pedidos SHALL NOT incluir na Fila_da_Cozinha Pedidos em Rascunho ou cancelados.
4. THE Sistema_de_Pedidos SHALL exibir na Fila_da_Cozinha número, itens, quantidades, modalidade e observações de cada Pedido.

### Requirement 14: Fila de Entregas e o pedido sem dados completos

**User Story:** Como Rui, quero ver só entregas completas, para sair com endereço e contato em mãos.

#### Acceptance Criteria

1. THE Sistema_de_Pedidos SHALL incluir na Fila_de_Entregas apenas Pedidos de entrega que sejam Entrega_Completa e estejam nas Situações "pronto" ou "saiu para entrega".
2. THE Sistema_de_Pedidos SHALL NOT incluir na Fila_de_Entregas Pedidos de retirada.
3. THE Sistema_de_Pedidos SHALL NOT incluir na Fila_de_Entregas Pedidos de entrega sem Endereço_Completo ou sem Telefone_Válido, qualquer que seja a Situação, inclusive "pronto".
4. THE Sistema_de_Pedidos SHALL NOT incluir na Fila_de_Entregas Pedidos cancelados ou em Rascunho.
5. THE Sistema_de_Pedidos SHALL exibir na Fila_de_Entregas número, nome do cliente, telefone, endereço, referência, observações e Situação de cada Pedido.
6. WHEN um Pedido de entrega fora da Fila_de_Entregas por dados incompletos recebe os dados faltantes, THE Sistema_de_Pedidos SHALL incluí-lo na Fila_de_Entregas se estiver nas Situações "pronto" ou "saiu para entrega".
7. WHEN um Pedido entra na Situação "entregue", THE Sistema_de_Pedidos SHALL retirá-lo da Fila_de_Entregas.

### Requirement 15: Cancelamento

**User Story:** Como Marina, quero cancelar com motivo e sem apagar nada, para manter o histórico.

#### Acceptance Criteria

1. WHEN o Atendente informa um motivo não vazio para cancelar um Pedido de entrega que ainda não saiu para entrega, THE Sistema_de_Pedidos SHALL mudar a Situação para "cancelado" e gravar o motivo.
2. WHEN o Atendente informa um motivo não vazio para cancelar um Pedido de retirada que ainda não foi retirado, THE Sistema_de_Pedidos SHALL mudar a Situação para "cancelado" e gravar o motivo.
3. IF o motivo do cancelamento estiver vazio ou só com espaços, THEN THE Sistema_de_Pedidos SHALL recusar o cancelamento e manter a Situação atual.
4. IF o Pedido de entrega está em "saiu para entrega" ou "entregue", ou o Pedido de retirada está "retirado", THEN THE Sistema_de_Pedidos SHALL recusar o cancelamento.
5. WHEN um Pedido é cancelado, THE Sistema_de_Pedidos SHALL retirá-lo da Fila_da_Cozinha e da Fila_de_Entregas.
6. THE Sistema_de_Pedidos SHALL manter o Pedido cancelado, com itens, valores e motivo, disponível na busca e no histórico.
7. THE Sistema_de_Pedidos SHALL NOT permitir a exclusão de Pedidos.

### Requirement 16: Acompanhamento

**User Story:** Como Atendente, quero buscar e filtrar pedidos, para responder o cliente rapidamente.

#### Acceptance Criteria

1. WHEN o Atendente informa o número de um Pedido, THE Sistema_de_Pedidos SHALL exibir o Pedido correspondente, em qualquer Situação, inclusive cancelado.
2. IF não existe Pedido com o número informado, THEN THE Sistema_de_Pedidos SHALL informar que o Pedido não foi encontrado.
3. WHEN o Atendente filtra por Situação, THE Sistema_de_Pedidos SHALL listar apenas Pedidos naquela Situação.
4. WHEN o Atendente filtra por Modalidade, THE Sistema_de_Pedidos SHALL listar apenas Pedidos daquela Modalidade.
5. WHEN o Atendente combina filtros de Situação e Modalidade, THE Sistema_de_Pedidos SHALL listar apenas Pedidos que atendem aos dois.
6. WHEN o Atendente abre um Pedido, THE Sistema_de_Pedidos SHALL exibir itens, preços e taxa gravados, total, pagamento, observações, endereço, histórico de Situações e, se houver, o motivo do cancelamento.

### Requirement 17: Telas e idioma

**User Story:** Como Bia, quero quatro telas em português, para usar o sistema sem treinamento.

#### Acceptance Criteria

1. THE Sistema_de_Pedidos SHALL oferecer as telas Catálogo, Novo pedido, Acompanhamento e Entregas.
2. THE Sistema_de_Pedidos SHALL exibir textos, mensagens de erro e avisos em português do Brasil.
3. THE Sistema_de_Pedidos SHALL exibir valores monetários em reais no formato brasileiro (por exemplo, R$ 37,00).
4. THE Sistema_de_Pedidos SHALL oferecer a Fila_da_Cozinha à Cozinha, em tela ou visão própria.

### Requirement 18: Execução local e persistência

**User Story:** Como Marina, quero um sistema local que não perca dados, para usar no balcão sem depender de publicação.

#### Acceptance Criteria

1. THE Sistema_de_Pedidos SHALL funcionar como uma única aplicação local, sem login.
2. THE Sistema_de_Pedidos SHALL ser acessível apenas pelo endereço local 127.0.0.1, na porta 8082.
3. THE Sistema_de_Pedidos SHALL persistir produtos e pedidos em arquivo, de modo que sobrevivam à reinicialização.
4. THE Sistema_de_Pedidos SHALL NOT exigir publicação em servidor externo.

### Requirement 19: Dados de teste dos exemplos 101, 102 e 103

**User Story:** Como Atendente, quero conferir os exemplos do briefing sem poluir o atendimento, para validar o sistema com segurança.

#### Acceptance Criteria

1. THE Sistema_de_Pedidos SHALL manter os Dados_de_Teste em uma base separada da base operacional.
2. THE Sistema_de_Pedidos SHALL NOT incluir Dados_de_Teste na base operacional nem nas telas de atendimento.
3. WHERE os Dados_de_Teste estão carregados, THE Sistema_de_Pedidos SHALL conter o pedido 101 (entrega, 2x P02 + 1x P03, subtotal R$ 30,00, taxa R$ 5,00, total R$ 35,00, entregue), o pedido 102 (retirada, 1x P01 + 1x P04, subtotal R$ 16,00, taxa R$ 0,00, total R$ 16,00, retirado) e o pedido 103 (entrega, 1x P02 + 2x P03, subtotal R$ 24,00, taxa R$ 7,00, total R$ 31,00, pronto, sem endereço e sem telefone).
4. WHERE os Dados_de_Teste estão carregados, THE Sistema_de_Pedidos SHALL manter o pedido 101 com taxa de R$ 5,00 e total de R$ 35,00, mesmo com a Taxa_de_Entrega em R$ 7,00. A carga de teste grava esses valores diretamente no pedido, sem passar pelo cálculo.
5. WHERE os Dados_de_Teste estão carregados, THE Sistema_de_Pedidos SHALL manter o pedido 103 fora da Fila_de_Entregas e sinalizar que faltam endereço e telefone.
