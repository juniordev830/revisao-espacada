# Guia técnico — Revisão Espaçada

## Estado atual

Lógica Kotlin de agendamento de revisão; ainda não oferece cadastro de cartões e interface móvel.

## Referências de código

`Main.kt` e `ARQUITETURA.md`.

## Validar mudanças

Compilar `kotlinc Main.kt -include-runtime -d app.jar` e executar o modo de demonstração/teste documentado no README.

Usar somente dados fictícios e registrar comandos executados com resultados no PR. A mera presença de um teste no repositório não comprova que ele passou.

## Cenários de regressão

Conferir datas de repetição, limite mínimo de intervalo, respostas inválidas, transição de desempenho e resultados com relógio de teste fixo.

## Próximo incremento

Adicionar persistência de cartões e coleções só depois de definir um formato de dados versionado; não prometer eficácia de aprendizagem.

## Critérios de revisão

- [ ] Código e documentação refletem o mesmo comportamento.
- [ ] Casos de fronteira estão protegidos por teste ou roteiro de validação.
- [ ] Arquivos e saídas geradas ficam fora do versionamento, quando contêm dados privados.
- [ ] Mudanças passam por branch e PR, sem integração automática.

## Pacote independente e regressões de terminal

`bash tools/verify_source.sh` compara duas gerações byte a byte, verifica
a integridade ZIP, recompila o pacote extraído e executa os testes do
domínio e cinco scripts de integração da CLI. O teste de controles usa
cartões fictícios, inclui tentativas inválidas de edição e restauração,
confere que o TSV permanece intacto e rejeita sequências de escape em
diagnósticos. Não há serviço de rede ou publicação do pacote.

## Medição local — 25/12/2026

Linux, JDK 17 e Kotlin 2.1.0. Uma execução de aquecimento e três medições
por tamanho de baralho fictício, incluindo a inicialização da JVM, leitura
TSV e `stats --json`. Os totais foram conferidos e o TSV permaneceu idêntico.

| Cartões | Bytes de entrada | Mediana (ms) |
| ---: | ---: | ---: |
| 10 | 567 | 104,986 |
| 1.000 | 55.017 | 187,135 |
| 2.500 | 137.517 | 218,973 |

Esta observação não representa SLA nem desempenho de uma versão Android.
A CLI limita cada baralho a 2.500 cartões e 1 MB de TSV.
