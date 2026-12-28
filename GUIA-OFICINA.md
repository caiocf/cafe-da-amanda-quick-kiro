# Café da Amanda | Da pasta de documentos à primeira venda

A cafeteria se chama Café da Amanda. As pastas e os identificadores técnicos mantêm o nome original da gravação, como `cafe-aurora-oficina`.

A Marina perdeu dois pedidos num sábado. O que o sistema teria de fazer pra isso não acontecer de novo? Use a oficina pra experimentar com dados fictícios.

## Refazer a aula

1. Crie uma pasta vazia chamada `cafe-aurora-oficina` em outro local. Copie só a subpasta `documentos` pra dentro dela. Guarde a solução à parte. Assim o Quick não vai encontrar a resposta pronta.
2. No Amazon Quick Desktop, confira **Folder access** e selecione a pasta da oficina. Na demonstração o acesso já incluía a pasta pai. Pra repetir, prefira o acesso mais restrito. Abra uma conversa, desligue a pesquisa na web e pergunte o que acontece num sábado. Os textos em `conversas` estão na ordem da gravação. Adapte as perguntas ao que aparecer.
3. Use as falas 01 a 03 no Quick. Confira se ele encontrou quatro textos e duas planilhas em CSV. Leia as datas. O preço de uma entrega mudou. Faça a conta do 101 com a regra antiga e com a de hoje. Confira o que falta no 103. Só então peça o briefing.
4. Em **Coding agents**, conecte o Kiro no Quick Desktop. Confira o acesso às duas ferramentas e a disponibilidade de créditos. Use a fala 04 e acompanhe o agente no painel lateral. Confira a pasta de trabalho antes de autorizar a sessão. Leia cada comando antes de liberar a execução. Procure o briefing salvo na pasta.
5. Copie `oficina.md` pra pasta de trabalho e leia as decisões. Esse arquivo é a contribuição de quem conduz a aula. Na gravação, o briefing trazia o caminho de um rascunho antigo. Na cópia distribuída, a primeira referência de projeto foi substituída pelo nome relativo da pasta.
6. Abra a mesma pasta manualmente no **Kiro IDE**. A integração do Quick delegou trabalho ao Kiro por ACP. A sessão guiada é aberta na IDE. Na paleta (⌘⇧P no Mac), procure **Kiro: Create a new spec**. Use **Feature Spec** e **Requirements-First**. Comece com a fala 05. Leia Requirements e responda às dúvidas antes de avançar. A fala 06 pede o Design. Confira se o preço fica gravado na confirmação. A fala 07 pede a Task list.
7. Salve as alterações. Volte ao Quick com a fala 08. Se encontrar uma decisão que ninguém pediu, peça a correção ao agente, como na fala 09. Evite editar os mesmos arquivos nas duas ferramentas ao mesmo tempo. Reabra a Spec na IDE e confira se o plano acompanha a mudança. Na gravação, as tarefas 2.3 e 2.11 ainda mencionavam a configuração da taxa. Use a fala 10 como referência.
8. Em **Task list**, confira quais testes ficaram opcionais. Selecione **Run all tasks** ou, com a lista aberta, procure **Execute all incomplete required tasks in the spec** na paleta. Acompanhe os arquivos, as permissões e os resultados reais dos testes. Os números das tarefas e as respostas podem variar.

## Três perguntas pra levar a outro negócio

- Qual documento tem a regra que vale hoje? Guarde um exemplo de antes e outro de depois.
- Qual ação precisa ser bloqueada mesmo que alguém tente pela API? Tente reproduzir o erro com dados fictícios.
- Se eu desligar e ligar o serviço, o que precisa continuar lá?

Consulte os guias de [agentes no Quick](https://docs.aws.amazon.com/quick/latest/userguide/coding-agents.html) e [Requirements-First no Kiro](https://kiro.dev/docs/specs/feature-specs/requirements-first/).


## Quem aprova cada ação?

Durante a segunda entrega, as pausas pra liberar comandos começaram a atrapalhar. Na gravação dá pra ver três decisões diferentes.

- **Run all tasks** inicia o trabalho pendente da Spec. A lista continua sendo a mesma quando você troca o modo de permissão.
- **Always allow** cria uma regra pra um comando ou padrão. Confira **Pattern** e **Apply to**. Pra repetir o exercício, prefira um comando específico e **This workspace**. Revise as permissões que você criou quando terminar.
- **Approve for me** fica no menu ao lado de **Spec**, embaixo da caixa de conversa. Começamos em **Accept file changes** e trocamos durante a execução. O Kiro avalia ações sem regra prévia, libera as que julga seguras, bloqueia as que julga inseguras e pode pedir ajuda quando estiver em dúvida. Procure a marca **Approved for you** na ação. O modo é opcional. Se não estiver disponível, continue conferindo os comandos individualmente.

Use uma pasta de prática, dados fictícios e uma cópia recuperável. Confira os arquivos alterados em **View changes**, execute os testes e refaça o pedido pelo navegador. Menos interrupções não garantem economia de créditos. Veja [permissões do Kiro](https://kiro.dev/docs/cli/chat/permissions/) e [como funcionam os padrões de confiança](https://kiro.dev/docs/privacy-and-security/).

## Repetir a revisão do fim

As falas 11 a 13 são da revisão no Kiro CLI. Se estiver na IDE, você pode fazer a mesma revisão na conversa da Spec. Experimente cancelar um rascunho, consultar de novo a venda e conferir o histórico. Conte ao Kiro exatamente o que aconteceu. Se o seu programa já funcionar nesse caso, escolha um problema real da sua própria rodada. Para fechar o trabalho, compartilhe apenas os resultados que você de fato conferiu. Os exemplos de datas vieram de documentos/06-pedidos-existentes.csv.

Para testar a solução pronta, siga as [instruções de execução](README.md#rodar-no-computador).
