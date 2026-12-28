# Como conferimos o Café da Amanda

A lista da Feature Spec, no fluxo Requirements-First, terminou com cinco entregas e 54 subtarefas concluídas. O Kiro gerou a aplicação e os testes do projeto. Na oficina, usamos também um roteiro independente de conferência em Python e gravações de navegação. Os testes automatizados do projeto passaram depois das correções.

| Verificação | Resultado observado |
|---|---|
| Maven e Java 21 | 134 testes, sem falhas, erros ou casos ignorados. Inclui 20 classes de testes de propriedade |
| React, TypeScript, Vite, Node 24 | Compilação concluída. 23 testes Vitest em 4 arquivos |
| Catálogo | Busca por pao encontra pão de queijo. Preço zero recusado. Chá cadastrado, editado e desativado. Sem o chá e o croissant na seleção |
| Cálculo | Dois cappuccinos e um pão de queijo deram R$ 30 na retirada e R$ 37 na entrega. O servidor ignorou um total de um centavo enviado pelo cliente |
| Venda anterior | Aumentamos o cappuccino para R$ 13. Ao reler o pedido confirmado, o item permaneceu em R$ 12 e a retirada em R$ 30 |
| CEP | A consulta real de 01001000 retornou Praça da Sé. Em outra instância, simulamos indisponibilidade apontando a consulta para uma porta local sem serviço. A Bia conseguiu preencher o endereço e confirmar |
| Fila | A cozinha recebeu entrega e retirada. O cliente retirou no balcão. O entregador recebeu o endereço e a referência Porta azul. A entrega saiu da fila ao terminar |
| Recusas | Quantidade zero ou fracionária, produto inativo, transição inválida, entrega incompleta e cancelamento sem motivo |
| Exemplos | 101 entregue com taxa de R$ 5 e total de R$ 35. 102 retirado por R$ 16. 103 pronto por R$ 31, fora da fila e bloqueado com HTTP 422 |
| Persistência | Comparamos a resposta completa da listagem antes e depois de reiniciar. Três pedidos idênticos no JAR e quatro no Docker, incluindo o 104 entregue por R$ 37 |

## O que a revisão encontrou

O primeiro conjunto de testes deixava passar um erro 500 ao cancelar um rascunho com justificativa. O cálculo procurava preços que só existem depois da confirmação. O Kiro corrigiu a leitura e criou um teste da API que confere a resposta, o histórico, o motivo e a listagem. A versão corrigida passou no navegador e pelo roteiro independente. O Kiro também corrigiu o contraste da aba Cozinha, a repetição do aviso de CEP, a permanência desse aviso após confirmar e as datas dos três exemplos. Os horários de teste são ilustrativos.

## Como a gravação foi feita

O Quick Desktop já tinha acesso a uma pasta maior. Limitamos o pedido às seis fontes da oficina. A integração usou o agente de programação do Kiro no Quick. Abrimos a mesma pasta manualmente no Kiro IDE para o fluxo guiado. O comando Run all tasks iniciou a implementação. Durante a segunda entrega o modo mudou para Approve for me. Use uma pasta de teste e revise as permissões da sua máquina.

A revisão do cancelamento foi feita com o Kiro CLI na mesma pasta. A numeração pode mudar entre as bases descartáveis usadas na demonstração.

## Verificação da versão pública

Ao repetir a suíte depois das 18h, o teste de confirmação recebeu o aviso de loja fechada. O cenário exigia atendimento em horário comercial. O teste PedidoControllerTest usa agora um relógio fixo às 10h de São Paulo. O relógio da aplicação continua funcionando normalmente.

## Limites da execução

A criação de novos contêineres ficou parada em Created nesta máquina. Compilamos a interface corrigida com Node 24 local e npm ci numa cópia limpa, executamos o Vitest e empacotamos com Maven. O Docker Compose construiu a imagem e criou o serviço. Usamos docker start para concluir a inicialização e confirmamos a execução pelo Compose. Depois de docker compose restart a porta ficou indisponível. Parar e iniciar o mesmo contêiner restaurou o acesso em 127.0.0.1:8082. A base persistiu. Confira docker compose ps e os logs antes de repetir qualquer operação.

A demonstração não cobre uso em produção, múltiplos atendentes simultâneos ou autenticação. Não há processamento de pagamentos nem envio de mensagens. O perfil teste usa dados locais descartáveis. Mantenha o acesso restrito ao computador.
