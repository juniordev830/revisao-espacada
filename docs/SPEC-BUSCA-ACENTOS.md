# Encontrar cartões sem digitar acentos

A pessoa pode procurar termos latinos em perguntas e respostas sem precisar
digitar os mesmos acentos usados para cadastrar os cartões.

## Aceitação

- Uma busca por trecho em pergunta ou resposta ignora caixa e marcas de
  acentuação de letras latinas. A grafia original continua no baralho e na saída.
- O identificador continua pesquisável por trecho, sem distinguir caixa
  e sem passar pela remoção de acentos. A busca não remove marcas de
  acentuação de letras de outros alfabetos.
- Preserva ordenação, tamanho máximo e busca vazia. A listagem continua
  sem revelar respostas ou gravar o baralho.

Verificação: compile o JAR e rode `python3 tests/search_cli.py`.
