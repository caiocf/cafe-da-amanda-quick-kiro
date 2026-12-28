# Briefing: Sistema de pedidos do Café da Amanda (v1)

Projeto: `cafe-aurora-oficina`
Fontes: pasta `cafe-aurora-oficina/documentos` (e-mail da Marina, ata de 15/12 com adendo de 21/12, conversas de WhatsApp, catálogo, política de entregas, pedidos existentes).

## 1. Problema
No sábado, dois pedidos anotados em papel foram perdidos. Hoje a atendente (Bia) anota tudo em papel e calcula valores de cabeça. A cozinha (Leo) e as entregas (Rui) dependem do que ela repassa.

## 2. O que construir
Uma página web simples, usada pelo atendente, para registrar e acompanhar pedidos. **Fora do escopo desta versão:** loja virtual, pagamento online, integração automática com WhatsApp. O atendente digita na página também os pedidos recebidos por telefone e WhatsApp.

### 2.1 Registro do pedido
- Nome e contato do cliente, produtos e quantidades.
- Modalidade: **entrega** ou **retirada**.
- Pagamento anotado como dinheiro, Pix ou cartão (apenas registro, sem integração).
- Observações livres (ex.: "sem açúcar").
- Número do pedido gerado automaticamente. É possível buscar pelo número e **corrigir itens antes de confirmar**.

### 2.2 Endereço (somente entrega)
- Campos separados: CEP, rua, número, complemento (opcional), bairro, cidade, UF, referência (opcional).
- Ao informar o CEP, preencher o endereço automaticamente quando possível. Se falhar, o atendente digita, e todos os campos podem ser corrigidos à mão.
- **Retirada não pede endereço.** Entrega exige endereço **e** contato.

### 2.3 Cálculo automático
- Subtotal = soma de quantidade × preço do catálogo.
- Taxa de entrega fixa de **R$ 7,00** (vigente desde 19/12, substitui R$ 5,00). Retirada: **R$ 0,00**.
- Total = subtotal + taxa. Nada de calculadora.
- O pedido **guarda o preço e a taxa praticados na venda**. Alterar o catálogo ou a taxa depois não muda pedidos antigos.

### 2.4 Catálogo
- Cadastrar e editar produtos, categorias, preços e disponibilidade.
- Produto indisponível (ex.: croissant) não pode ser incluído em um novo pedido.
- Dados iniciais: P01 Espresso R$ 7,00; P02 Cappuccino R$ 12,00; P03 Pão de queijo R$ 6,00; P04 Bolo de cenoura R$ 9,00; P05 Croissant R$ 11,00 (indisponível).

### 2.5 Status e filas
- Entrega: confirmado > em preparo > pronto > saiu para entrega > entregue.
- Retirada: confirmado > em preparo > pronto > retirado.
- **Cozinha (Leo):** vê todos os pedidos confirmados, **de entrega e de retirada**, porque a retirada também precisa ser preparada. Marca "em preparo" e "pronto".
- **Entregas (Rui):** vê só pedidos de **entrega** que estão prontos, com endereço, contato e observações. Retirada **não entra** nessa fila.
- **Regra do pedido 103:** pedido de entrega **sem endereço ou sem contato não entra na fila de entrega**, mesmo que esteja "pronto". O sistema deve sinalizar o que falta, para a Bia completar.
- **Cancelamento:** permitido antes da saída para entrega ou da retirada, **com motivo obrigatório**. Pedido cancelado não aparece nas filas ativas e **não é apagado** (o histórico fica).
- Não prometer prazo automático.

### 2.6 Dados de exemplo para teste
| id | cliente | itens | modalidade | subtotal | taxa | total | status |
|---|---|---|---|---|---|---|---|
| 101 | Cliente A | 2x P02 + 1x P03 | entrega | 30,00 | 5,00 | 35,00 | entregue |
| 102 | Cliente B | 1x P01 + 1x P04 | retirada | 16,00 | 0,00 | 16,00 | retirado |
| 103 | Cliente D | 1x P02 + 2x P03 | entrega | 24,00 | 7,00 | 31,00 | pronto (sem endereço/contato: fora da fila de entrega) |

O 101 deve continuar mostrando taxa de R$ 5,00 (preço da época).

## 3. Como a Bia confere se ficou certo
Roteiro de aceite, com resultado esperado em cada passo:

1. **Repetir o pedido 101 como entrega.** 2 cappuccinos + 1 pão de queijo, com endereço completo. Esperado: subtotal R$ 30,00, taxa R$ 7,00, **total R$ 37,00**.
2. **Mesmo pedido como retirada.** Esperado: o endereço não é pedido, taxa R$ 0,00, **total R$ 30,00**.
3. **Pedido antigo.** Abrir o 101. Esperado: continua com taxa R$ 5,00 e total R$ 35,00.
4. **Croissant.** Tentar incluir no pedido. Esperado: o sistema não deixa, pois está indisponível.
5. **Endereço por CEP.** Digitar um CEP em uma entrega. Esperado: rua, bairro, cidade e UF preenchidos, e todos os campos editáveis. Simular falha digitando tudo à mão: deve funcionar.
6. **Entrega sem endereço ou contato.** Tentar confirmar. Esperado: o sistema avisa o que falta. O pedido 103 não aparece na fila do Rui.
7. **Corrigir antes de confirmar.** Buscar um pedido pelo número, trocar um item e conferir o novo total.
8. **Cozinha.** Confirmar uma entrega e uma retirada. Esperado: **as duas** aparecem para o Leo. Ao marcar "pronto", só a entrega vai para o Rui.
9. **Fluxo de status.** Passar um pedido de entrega por todos os estados até "entregue", e uma retirada até "retirado". Esperado: não é possível pular etapas.
10. **Cancelamento.** Cancelar um pedido sem informar o motivo (deve ser bloqueado) e depois informando. Esperado: sai das filas ativas, mas continua na busca com o motivo registrado.
11. **Catálogo.** Mudar o preço de um produto. Esperado: novos pedidos usam o preço novo e os antigos não mudam.

## 4. Pendências para confirmar com a Marina
- O 103 (20/12) está "pronto" há mais de uma semana. Foi entregue de fato? O status deve ser atualizado?
- Telefone e endereço do Cliente D, para o 103 poder sair.
