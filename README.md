# Revisão Espaçada — Kotlin

**Navegação** · [Baralho e revisão](#baralho-e-revisão) · [Requisitos](#requisitos) · [Criar e revisar cartões](#criar-e-revisar-cartões) · [Código e estudo](docs/ENGENHARIA_REVERSA.md)

Ferramenta de estudo baseada em repetição espaçada com algoritmo de revisão em Kotlin e um **baralho local persistente**. O algoritmo original e seus comandos permanecem disponíveis.

## Mapa de arquitetura

<!-- mapa-arquitetura: referencia-2026-12-17 -->

O comando de simulação original é independente do baralho. A CLI do baralho usa o mesmo algoritmo para calcular a próxima revisão e guarda o progresso em um TSV local.

```mermaid
flowchart TD
  subgraph APP["Componentes do projeto"]
    START("Entrada e simulação<br/>Main.kt")
    CLI("Comandos do baralho<br/>DeckCli.kt")
    STORE("Leitura validada e gravação do TSV<br/>Deck.kt · DeckStore")
    DECK("Cartões e plano de estudo<br/>Deck.kt · StudyDeck")
    ALGO("Cálculo da próxima revisão<br/>Main.kt · review")
    START -->|"encaminha a opção baralho"| CLI
    START -->|"simula notas e intervalos"| ALGO
    CLI -->|"carrega e salva cartões"| STORE
    CLI -->|"consulta e organiza revisões"| DECK
    STORE -->|"carrega o modelo"| DECK
    DECK -->|"calcula a próxima data"| ALGO
  end
  classDef card fill:#f1f3ff,stroke:#8b80ad,color:#222440;
  class START,CLI,STORE,DECK,ALGO card;
  style APP fill:#e4e8fb,stroke:#9b8cba,color:#232642;
  linkStyle default stroke:#51466e,stroke-width:2px
```

Código e exemplos: [`Main.kt`](Main.kt) · [`DeckCli.kt`](DeckCli.kt) · [`Deck.kt`](Deck.kt).

## Baralho e revisão

- Criação, edição, consulta e exclusão de cartões de pergunta e resposta.
- Revisão por nota de 0 a 5, reaproveitando o algoritmo original de intervalo, sequência e facilidade.
- Listagem de cartões vencidos ou previstos para o dia, ordenados pela data da próxima revisão.
- Busca textual por identificador, pergunta ou resposta, sem distinguir acentos latinos nos textos.
- Estatísticas de cartões pendentes, em aprendizagem, dominados e revisões acumuladas.
- Armazenamento local em arquivo TSV versionado, com codificação Base64 URL-safe para textos multilinha. Acentos e emojis válidos são preservados; caracteres Unicode incompletos são rejeitados antes de gravar.
- Gravação por arquivo temporário e substituição, reduzindo o risco de arquivos incompletos.
- Testes automatizados com casos de validação, evolução dos cartões, persistência e CLI.

## Requisitos

Kotlin **2.1** e Java **17 ou superior**. O GitHub Actions baixa e instala o compilador Kotlin para compilar e executar os testes.

```bash
kotlinc Main.kt Deck.kt DeckCli.kt DeckTests.kt -include-runtime -d app.jar
java -jar app.jar --self-test
```

## Criar e revisar cartões

### Primeiro estudo em um baralho descartável

Na raiz do projeto, depois de gerar `app.jar`, use um shell compatível com
Bash (por exemplo, Git Bash no Windows). O diretório temporário permite
repetir o exemplo sem misturar os cartões fictícios com os seus:

```bash
demo_dir="$(mktemp -d)"
demo_deck="$demo_dir/baralho.local.tsv"
java -jar app.jar --deck "$demo_deck" add cartao-1 "O que é uma API?" "Interface de programação" 2026-11-08
java -jar app.jar --deck "$demo_deck" add cartao-2 "O que faz git status?" "Mostra alterações no repositório" 2026-11-08
java -jar app.jar --deck "$demo_deck" due 2026-11-08
java -jar app.jar --deck "$demo_deck" show cartao-1
java -jar app.jar --deck "$demo_deck" review cartao-1 5 2026-11-08
java -jar app.jar --deck "$demo_deck" stats 2026-11-09
java -jar app.jar --deck "$demo_deck" search API
java -jar app.jar --deck "$demo_deck" edit cartao-2 "Como verificar o status do Git?" "Usar git status"
java -jar app.jar --deck "$demo_deck" list
java -jar app.jar --deck "$demo_deck" remove cartao-2
```

O primeiro `due` lista dois cartões pendentes em 8 de novembro. A nota 5 em
`cartao-1` muda sua próxima revisão para 9 de novembro; `stats` ainda
conta dois cartões e uma revisão acumulada. Ao final, resta só
`cartao-1` no arquivo de demonstração. O caminho fica em `$demo_deck`.
Nos demais exemplos do guia, troque `baralho.local.tsv` pelo caminho
do seu baralho ou reutilize `"$demo_deck"` para continuar no teste.

Em `search`, pesquisar `ORACAO` encontra “oração” na pergunta ou na resposta. Use `search ORACAO --count-only` para receber somente a quantidade de cartões correspondentes, sem perguntas, respostas ou IDs, mantendo o baralho intacto. Campos numéricos, datas e textos codificados em Base64/UTF-8 malformados no arquivo indicam a linha e o campo, sem repetir seu valor.
A saída mantém a grafia original e não imprime a resposta. A busca pelo
identificador continua sem distinguir caixa e não remove acentos da consulta.
Veja os [critérios](docs/SPEC-BUSCA-ACENTOS.md).

`show ID` mostra a pergunta completa, a resposta e a próxima data, sem alterar o arquivo. Os resumos de `list`, `search` e `due` mostram uma linha por cartão,
mesmo quando a pergunta tem quebras de linha, e não revelam a resposta.

Para praticar a lembrança antes de conferir a resposta, use o cartão fictício
criado no primeiro exemplo:

```bash
java -jar app.jar --deck "$demo_deck" show cartao-1 --question-only
# Tente explicar o conceito em voz alta e depois confira:
java -jar app.jar --deck "$demo_deck" show cartao-1
```

A primeira consulta exibe a pergunta completa e a próxima revisão, sem a
resposta; a segunda revela a resposta. Nenhuma das duas registra uma nota.

`due AAAA-MM-DD [LIMITE]` mostra o total de cartões pendentes, mesmo quando exibe só os primeiros (100 por padrão). O comando não altera o baralho. Para usar o resultado em scripts, acrescente `--tsv` ao final: `due 2026-11-08 10 --tsv`. A saída contém somente o cabeçalho e as colunas `cartao` (ID) e `proxima_revisao` (data), sem perguntas ou respostas. O limite e a ordenação são os mesmos; se não houver pendências, sai apenas o cabeçalho.

Para focar no atraso, use `due AAAA-MM-DD [LIMITE] --overdue-only`.
A lista e a contagem passam a incluir apenas cartões com revisão anterior à
data informada. O filtro pode ser combinado com `--tsv` e não altera o baralho.

Para separar os cartões previstos para a data dos que já estavam atrasados,
use `due AAAA-MM-DD [LIMITE] --today-only`. A contagem e a lista incluem só
os cartões com revisão na data informada. A opção funciona com `--tsv`,
mas não pode ser usada junto de `--overdue-only`.

Para usar somente o total em scripts, execute `due AAAA-MM-DD --count-only`.
A saída é um único inteiro decimal, seguido de quebra de linha (inclusive
`0` quando não há pendências), sem conteúdo, IDs ou datas do baralho.
Combine com `--today-only` ou `--overdue-only` para contar apenas esse
grupo. Não use com `LIMITE` nem `--tsv`. O baralho continua sendo
validado e não é alterado.

Para usar as estatísticas em scripts, consulte um baralho existente com:

```bash
java -jar app.jar --deck cards.tsv stats 2026-11-09 --json
```

A saída inclui `cartoes`, `pendentes`, `aprendendo`, `dominados`, `revisoes`
e `proxima_data` (data ISO ou `null` para baralho vazio). O comando não
altera o baralho nem inclui IDs, perguntas ou respostas. A saída sem
`--json` continua legível no terminal.

Escritas simultâneas de comandos desta versão são serializadas no disco local. O arquivo auxiliar `*.gx-deck.lock` não guarda cartões e deve ficar ao lado do TSV enquanto o baralho estiver em uso. Veja o [escopo e as verificações](docs/SPEC-ESCRITAS-CONCORRENTES.md).

Cada nota (0–5) atualiza a próxima revisão. O programa valida datas em ordem cronológica e recusa notas fora do limite.

Para confirmar uma nota apenas se ninguém revisou o cartão desde a última
consulta, use a contagem de `list` ou da saída textual de `due`:

```bash
java -jar app.jar --deck baralho.local.tsv review cartao-1 5 2026-11-08 --if-review-count 0
```

Se a contagem mudou, o comando não altera o baralho. Para uma nova revisão
intencional, consulte a contagem atual. O contador começa novamente em zero
se o ID for removido e recriado. Sem a opção, nada muda.
Veja os [critérios](docs/SPEC-CONFIRMAR-CONTAGEM.md).

## Compatibilidade com o programa original

O cálculo individual ainda funciona:

```bash
java -jar app.jar 2026-11-08 5 0 0 2.5
```

Ou, para rodar os testes do algoritmo original e do novo baralho:

```bash
java -jar app.jar --self-test
```

## Privacidade e limites

A [arquitetura implementada](ARQUITETURA.md) explica o algoritmo, o TSV e o
bloqueio de gravação. O projeto atual é uma CLI JVM, sem interface Android,
Jetpack Compose ou Room.


O arquivo `baralho.local.tsv` contém suas perguntas, respostas e histórico de estudo. **Não é criptografado**, não deve ser publicado num repositório público e não é sincronizado com serviços externos. O limite do protótipo é **2.500 cartões**, com no máximo **1 MB** por baralho.

A nova ferramenta de terminal não inclui interface gráfica, notificações, contas de usuário ou sincronização entre dispositivos.

## Licença

Ainda não definida. A disponibilidade pública do código não concede autorização de redistribuição comercial. O pacote destina-se à validação privada pelo mantenedor.

## Planejamento de revisões para os próximos dias

O comando `plan` exibe quantos cartões estão previstos para cada dia de uma janela de **1 a 31 dias**, usando sete dias por padrão:

```bash
java -jar app.jar --deck baralho.local.tsv plan 2026-11-09
java -jar app.jar --deck baralho.local.tsv plan 2026-11-09 14
```

Revisões atrasadas são contabilizadas no **primeiro dia** da janela. Se houver cartões
com revisão prevista antes dessa data, a linha **Já atrasados no primeiro dia**
mostra quantos deles já estão incluídos nesse total. Se a janela ultrapassar a
última data suportada, reduza o número de dias; o comando rejeita a janela em
vez de truncá-la. O planejamento é apenas uma consulta: não muda notas nem datas,
não envia lembretes e não acessa serviços externos. Os testes verificam
distribuição diária, atrasos e limites.

Para abrir o planejamento em uma planilha ou processá-lo em um script:

```bash
java -jar app.jar --deck baralho.local.tsv plan 2026-11-09 14 --tsv
```

Adicione `--skip-empty` a `plan` para listar só datas com revisões, tanto
na saída de texto quanto em TSV. O intervalo e as contagens não mudam, e
revisões já atrasadas continuam agrupadas no primeiro dia do plano.

O TSV inclui as colunas `data`, `revisoes` (total do dia) e `atrasadas`
(parte desse total, informada apenas no primeiro dia; nos demais, zero).
Por padrão, dias sem revisão aparecem com zero. A saída não inclui cartões, perguntas
ou respostas, e o formato textual padrão permanece igual.

Use `plan AAAA-MM-DD [DIAS] --summary-only` para obter só o resumo JSON:
dias no intervalo, dias com revisões, total de revisões e quantas delas já
estão atrasadas. As atrasadas já fazem parte do total e não são somadas de
novo. O relatório não lista dias nem cartões e não se combina com
`--tsv` ou `--skip-empty`.

## Simular várias revisões

```sh
java -jar app.jar --simular 2026-11-03 5,5,0,5
```

A simulação começa com um cartão novo. Cada nota é aplicada na próxima data sugerida pela etapa anterior; não representa um histórico de sessões realmente realizadas. A saída TSV informa etapa, nota, próxima data, intervalo em dias, sequência de acertos e fator de facilidade.

Aceita entre 1 e 1000 notas inteiras de 0 a 5. Uma nota abaixo de 3 reinicia a sequência de acertos. `simulate(initial, grades, start)` permite escolher o estado inicial pela biblioteca, sem modificar o cartão recebido. O comando original para uma única revisão continua funcionando. A simulação mantém o baralho intacto e seus resultados servem para comparar sequências de notas.

Perguntas e respostas podem conter acentos, tabulações e quebras de linha, mas não outros controles ISO C0/C1 (inclusive `ESC`, `DEL` e U+009B). Mensagens de erro exibem controles literalmente como escapes Unicode, sem executá-los no terminal. Ao restaurar TSV, linhas vazias no meio do arquivo são interpretadas como dados corrompidos; somente a quebra final normal é aceita.

## Código e roteiro de estudo

Como manter uma revisão com nota baixa consistente com o reinício da sequência e o cálculo da próxima data? O [guia de engenharia reversa](docs/ENGENHARIA_REVERSA.md) reúne o mapa dos módulos e uma pergunta técnica baseada no projeto.

Mantido por [João Junior](https://github.com/juniordev830).

## Pacote fonte local — 0.1.0

Com Kotlin 2.1.0, JDK 17+, Python 3 e Bash, execute:

```sh
python3 tools/package_source.py
bash tools/verify_source.sh
```

O ZIP versionado contém apenas arquivos explícitos de código, documentação e
testes. Não inclui baralhos, JAR, dependências instaladas nem credenciais;
não substitui um arquivo existente. A verificação compara duas gerações,
extrai em diretório temporário e recompila e testa a CLI. Para reverter,
reconstrua a versão anterior em um checkout separado e preserve o TSV
original. Não há alteração do formato TSV. Consulte o [histórico](CHANGELOG.md).

A gravação concorrente só é coordenada entre usuários do mesmo mecanismo de
bloqueio, no disco local. Use diretório privado confiável, faça backup antes
de trocar versões e não compartilhe um baralho com processos que ignorem o
bloqueio. O arquivo contém texto codificado, não criptografado.
