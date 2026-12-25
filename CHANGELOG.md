# Histórico

## 0.1.0

- Rejeita controles ISO C0/C1 em cartões (exceto CR, LF e tabulações), inclusive ao restaurar o TSV.
- Escapa controles ISO em mensagens de erro para evitar sequências de terminal e diagnósticos com linhas forjadas.
- Pacote de código-fonte reproduzível, validado em extração independente.
