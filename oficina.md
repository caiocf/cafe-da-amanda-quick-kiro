# Decisões da oficina

A cafeteria se chama Café da Amanda. As pastas e os identificadores técnicos mantêm o nome original da gravação, como `cafe-aurora-oficina`.

Trabalhamos só na pasta cafe-aurora-oficina. O caminho antigo do briefing é uma referência do rascunho. As fontes válidas estão em documentos.

## Como a Bia vai usar

A Bia precisa de quatro telas em português. No Catálogo, ela procura por parte do nome, cadastra, edita e desativa produtos sem apagar vendas. Em Novo pedido, pode salvar um rascunho numerado, corrigir os itens e confirmar. O telefone com DDD é obrigatório também na retirada. Em Acompanhamento, busca pelo número e filtra por situação e modalidade. Em Entregas, o Rui só vê entregas completas prontas ou em trânsito.

O CEP de entrega tem oito dígitos. Consulte o ViaCEP e permita corrigir ou preencher os campos manualmente. A API confere preço, quantidade inteira positiva, disponibilidade e total. A taxa só vale para entrega. Fora de 8h às 18h no horário de São Paulo, avise sem impedir a venda. Para testar os exemplos 101 a 103, use dados de teste separados. O catálogo começa com os cinco produtos da planilha, sem pedidos antigos no atendimento.

## Ambiente da aula

Java 21, Spring Boot, API REST, H2 em arquivo, testes JUnit, React, TypeScript e Vite. Uma aplicação local sem login. Docker Compose em 127.0.0.1:8082, dados persistentes. Maven e Java locais. Node e npm pelo Docker com node:24-bookworm-slim. Não publicar. Código e testes ficam na pasta atual.
