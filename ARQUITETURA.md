# Arquitetura implementada — Revisão Espaçada

## Objetivo e stack atual
CLI Kotlin 2.1.0/JDK 17 para criar e estudar cartões locais, calcular próximas
revisões e simular o algoritmo. Jetpack Compose e Room foram considerados
para uma futura interface móvel; não estão implementados.

| Componente | Responsabilidade |
| --- | --- |
| [Main.kt](Main.kt) | Algoritmo de revisão, simulação e entrada original |
| [Deck.kt](Deck.kt) | Cartões, regras de domínio, busca, agenda, estatísticas e persistência |
| [DeckCli.kt](DeckCli.kt) | Comandos de baralho e formatação das consultas |
| [DeckTests.kt](DeckTests.kt) e [tests](tests) | Testes de domínio, CLI, persistência e gravação concorrente |

O [mapa do README](README.md#mapa-de-arquitetura) representa a estrutura.

## Persistência e regras
Um TSV versionado `GX_STUDY_DECK_V1` armazena ID, pergunta, resposta, intervalo,
sequência, facilidade, próxima data, contagem e última revisão. Base64 URL-safe
preserva texto multilinha válido, mas não é criptografia. O domínio rejeita
controles ISO C0/C1, salvo CR/LF/tabulação, e a CLI escapa controles em
diagnósticos de erro. A revisão calcula a próxima
data a partir do estado e da nota 0–5; menos de 3 reinicia a sequência.
Baralhos aceitam até 2.500 cartões e 1 MB. A soma das revisões em estatísticas
é limitada a Int.MAX_VALUE, conforme o contrato atual do modelo.

## Integridade
Comandos de escrita usam o arquivo lateral `*.gx-deck.lock` para serializar
processos cooperantes e gravação temporária com substituição atômica quando
suportada pelo sistema de arquivos. Uma falha na validação impede gravação.
O guardião opcional de contagem detecta uma revisão interveniente.
Consultas não alteram o arquivo. Não há coordenação distribuída, sincronização
remota, autenticação ou criptografia; não publique baralhos pessoais.

## Validação
Compile com `kotlinc Main.kt Deck.kt DeckCli.kt DeckTests.kt -include-runtime -d app.jar`.
Execute `java -jar app.jar --self-test` e os cinco scripts Python em
`tests/`. O CI repete esses cenários e os comandos legados, incluindo a suíte em uma extração do ZIP fonte.
