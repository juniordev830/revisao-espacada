# Escritas concorrentes no baralho local

Substituir o TSV inteiro evita arquivos pela metade, mas não evita perder uma
alteração quando dois comandos carregam a mesma versão e gravam um após o outro.

- `add`, `edit`, `review` e `remove` devem carregar, alterar e salvar sob o
  mesmo bloqueio exclusivo por baralho. Só confirmar sucesso depois de salvar.
- Dois processos adicionando cartões diferentes ao mesmo baralho devem preservar
  ambos. Em caso de ID repetido, uma operação deve falhar sem gravar.
- Uma operação inválida não muda o TSV nem impede a próxima escrita.
- Comandos de leitura não criam trava nem gravam dados. Formato TSV e cálculo
  de revisão permanecem compatíveis.
- O arquivo auxiliar `*.gx-deck.lock` fica no diretório: não removê-lo enquanto
  houver processos ativos. Escopo: processos usando esta versão, o mesmo
  caminho canônico e um sistema de arquivos local com bloqueio de arquivos.
  Links simbólicos para o próprio TSV e nomes reservados são rejeitados em
  escritas; editores externos e caminhos distintos por hard link não cooperam.

Aceite: `--self-test` e teste com processos JVM separados no GitHub Actions,
incluindo concorrência, ID duplicado, operação inválida e leitura sem trava.
