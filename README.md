# Café da Amanda

Dois pedidos anotados em papel sumiram no sábado. A Marina quer saber quanto cobrar, o que ainda está na cozinha e quais pedidos já podem sair para entrega.

Esta oficina usa uma cafeteria fictícia para mostrar como transformar e-mails, anotações e planilhas em uma aplicação de pedidos. O Amazon Quick organiza as fontes e prepara o briefing. No Kiro, o desenvolvimento guiado por especificações (SDD) passa por requisitos, desenho técnico e tarefas. A cada entrega, conferimos uma regra da cafeteria na tela e na API.

## Por onde começar

| Se você quer… | Comece aqui |
| --- | --- |
| Repetir a experiência do zero | Siga o [guia da oficina](GUIA-OFICINA.md). Copie apenas os seis [documentos](documentos/) para uma pasta vazia. |
| Acompanhar a conversa com os agentes | Leia as [perguntas em ordem](conversas/), o [briefing](briefing-cafe-aurora.md) e as [decisões humanas](oficina.md). |
| Ver como uma regra vira código | Compare [requisitos](.kiro/specs/sistema-pedidos-cafe-aurora/requirements.md), [design](.kiro/specs/sistema-pedidos-cafe-aurora/design.md) e [tarefas](.kiro/specs/sistema-pedidos-cafe-aurora/tasks.md). |
| Experimentar o sistema pronto | Rode a aplicação e faça os testes abaixo. O programa funciona sem acesso ao Quick ou ao Kiro. |

A cafeteria foi renomeada para Café da Amanda. Para acompanhar a gravação, mantivemos os identificadores técnicos originais, como `cafe-aurora-oficina` e o serviço `aurora`.

## Rodar no computador

Use Java 21, Maven e Node.js 24. Na raiz do repositório, execute os comandos abaixo. O Vite gera os arquivos da interface que o Spring Boot inclui no JAR.

```sh
cd frontend
npm ci
npm test
npm run build
cd ..
mvn clean package
java -jar target/sistema-pedidos-0.0.1-SNAPSHOT.jar --spring.profiles.active=teste
```

Abra [o catálogo](http://127.0.0.1:8082). O perfil de teste carrega três pedidos de exemplo em uma base H2 separada. Encerre com Ctrl+C.

## Conferir o resultado

1. Em **Catálogo**, procure por `cap`. O cappuccino custa R$ 12.
2. Em **Acompanhamento**, abra o pedido 101. A taxa histórica é R$ 5 e o total continua em R$ 35, mesmo com a taxa atual de R$ 7.
3. Abra o pedido 103. A cozinha terminou o preparo, mas faltam telefone e endereço. Confira que ele fica fora de **Entregas**.

Com a aplicação em execução e os exemplos intactos, abra outro terminal na raiz e rode a verificação com Python 3. Ela também tenta despachar o pedido 103 pela API e confere se o sistema recusou.

```sh
python3 scripts/validar-oficina.py --historico
```

Para testar uma venda nova, encerre o serviço e inicie o JAR sem o parâmetro de perfil. Essa base começa sem pedidos. Somente em uma cópia descartável, execute `python3 scripts/validar-oficina.py --base-descartavel`. O roteiro cria pedidos, altera um preço temporariamente e testa o cancelamento.

Veja os [resultados e limites da oficina](VALIDACAO.md).

## Rodar com Docker Compose

No macOS ou Linux, com Java 21, Maven e Docker disponíveis, o script usa Node dentro de um contêiner. Mantenha a porta 8082 livre.

```sh
sh scripts/build-frontend.sh
mvn clean package
SPRING_PROFILES_ACTIVE=teste docker compose up -d --build
```

Use `docker compose logs aurora` para acompanhar a inicialização e `docker compose down` para encerrar. Os dados persistem em `dados/`.

## Limites e licença

Projeto educacional local, sem autenticação ou processamento de pagamentos. Use apenas dados fictícios. A consulta de CEP pode enviar o CEP informado ao ViaCEP. Mantenha a aplicação restrita ao computador.

[Licença MIT](LICENSE). As dependências e ferramentas mantêm suas próprias licenças.
