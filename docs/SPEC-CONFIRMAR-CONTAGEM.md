# Confirmar uma revisão pelo total lido

- `review ID NOTA DATA --if-review-count N` só registra a nota se o contador do cartão continuar igual ao número lido em `list` ou na saída textual de `due`. Aceita inteiros não negativos.
- A comparação ocorre dentro da transação de escrita do baralho. Uma contagem antiga é recusada, sem modificar bytes, data, estado ou total de revisões. Uma nota intencional adicional no mesmo dia é aceita quando usa a contagem atual.
- O comando sem opção mantém entrada e saída anteriores, inclusive tentativas iguais no mesmo dia. A opção não é idempotência geral: se um identificador for removido e recriado, o contador volta a zero.
