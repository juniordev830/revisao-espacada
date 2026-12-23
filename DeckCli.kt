import java.nio.file.Path
import java.time.LocalDate

private const val DECK_HELP = """
Comandos de estudo em Kotlin:
  java -jar app.jar --deck ARQUIVO add ID "PERGUNTA" "RESPOSTA" AAAA-MM-DD
  java -jar app.jar --deck ARQUIVO edit ID "PERGUNTA" "RESPOSTA"
  java -jar app.jar --deck ARQUIVO review ID NOTA AAAA-MM-DD [--if-review-count N]
  java -jar app.jar --deck ARQUIVO due AAAA-MM-DD [LIMITE] [--overdue-only|--today-only] [--tsv|--count-only]
  java -jar app.jar --deck ARQUIVO plan AAAA-MM-DD [DIAS] [--tsv] [--skip-empty] [--summary-only]
  java -jar app.jar --deck ARQUIVO search "TERMO" [--count-only]
  java -jar app.jar --deck ARQUIVO stats AAAA-MM-DD [--json]
  java -jar app.jar --deck ARQUIVO show ID [--question-only]
  java -jar app.jar --deck ARQUIVO list
  java -jar app.jar --deck ARQUIVO remove ID

As notas vão de 0 a 5. Os dados são armazenados apenas no arquivo local.
"""

fun runDeckCli(args: List<String>) {
    if (args.size < 2 || args[1] == "help") {
        print(DECK_HELP)
        return
    }

    val path = Path.of(args[0])
    val command = args[1]
    val values = args.drop(2)
    val deck by lazy { DeckStore.load(path) }

    fun required(count: Int) {
        require(values.size == count) {
            "Número de argumentos inválido para " + command
        }
    }

    fun showSummary(item: StudyItem) {
        val question = item.question.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ')
        println(
            item.id + " | " + question +
                " | próxima=" + item.dueOn +
                " | sequência=" + item.card.streak +
                " | revisões=" + item.reviewCount
        )
    }

    when (command) {
        "add" -> {
            required(4)
            val day = LocalDate.parse(values[3])
            val item = DeckStore.update(path) { it.add(values[0], values[1], values[2], day) }
            println("Cartão criado: " + item.id)
        }
        "edit" -> {
            required(3)
            val item = DeckStore.update(path) { it.edit(values[0], values[1], values[2]) }
            println("Cartão atualizado: " + item.id)
        }
        "review" -> {
            require(values.size == 3 || (values.size == 5 && values[3] == "--if-review-count")) {
                "Use review ID NOTA AAAA-MM-DD [--if-review-count N]"
            }
            val grade = values[1].toInt()
            val day = LocalDate.parse(values[2])
            val expected = values.getOrNull(4)?.let { input ->
                val count = input.toIntOrNull()
                require(count != null && count >= 0) { "Informe uma contagem de revisões não negativa" }
                count
            }
            val item = DeckStore.update(path) {
                if (expected == null) it.answer(values[0], grade, day)
                else it.answer(values[0], grade, day, expected)
            }
            println(
                "Revisão registrada: " + item.id +
                    " | próxima=" + item.dueOn +
                    " | facilidade=" + item.card.ease
            )
        }
        "remove" -> {
            required(1)
            val deleted = DeckStore.update(path) { it.remove(values[0]) }
            println("Cartão excluído: " + deleted.id)
        }
        "due" -> {
            val positional = values.takeWhile { !it.startsWith("--") }
            val flags = values.drop(positional.size)
            val overdueOnly = "--overdue-only" in flags
            val todayOnly = "--today-only" in flags
            val countOnly = "--count-only" in flags
            val tsv = "--tsv" in flags
            require(positional.size in 1..2 && flags.distinct().size == flags.size &&
                flags.all { it in setOf("--overdue-only", "--today-only", "--tsv", "--count-only") } &&
                !(overdueOnly && todayOnly) && (!countOnly || (positional.size == 1 && !tsv))
            ) { "Uso: due AAAA-MM-DD [LIMITE] [--overdue-only|--today-only] [--tsv|--count-only]" }
            val day = LocalDate.parse(positional[0])
            if (countOnly) {
                println(when {
                    todayOnly -> deck.dueTodayCount(day)
                    overdueOnly -> deck.overdueCount(day)
                    else -> deck.dueCount(day)
                })
                return
            }
            val limit = positional.getOrNull(1)?.toInt() ?: 100
            val cards = if (todayOnly) deck.dueToday(day, limit) else deck.due(day, limit, overdueOnly)
            if (tsv) {
                println("cartao\tproxima_revisao")
                cards.forEach { println("${it.id}\t${it.dueOn}") }
                return
            }
            val (label, total) = when {
                todayOnly -> "Revisões do dia" to deck.dueTodayCount(day)
                overdueOnly -> "Revisões atrasadas" to deck.overdueCount(day)
                else -> "Revisões pendentes" to deck.dueCount(day)
            }
            println("$label: $total")
            if (cards.size < total) println("Exibindo: " + cards.size + " de " + total)
            cards.forEach(::showSummary)
        }
        "plan" -> {
            val positional = values.takeWhile { !it.startsWith("--") }
            val flags = values.drop(positional.size)
            val tsv = "--tsv" in flags
            val skipEmpty = "--skip-empty" in flags
            val summaryOnly = "--summary-only" in flags
            require(positional.size in 1..2 && flags.distinct().size == flags.size &&
                flags.all { it == "--tsv" || it == "--skip-empty" || it == "--summary-only" }
            ) { "Uso: plan AAAA-MM-DD [DIAS] [--tsv] [--skip-empty] [--summary-only]" }
            require(!summaryOnly || (!tsv && !skipEmpty)) {
                "--summary-only não pode ser combinado com --tsv ou --skip-empty"
            }
            val start = LocalDate.parse(positional[0])
            val days = positional.getOrNull(1)?.toInt() ?: 7
            val forecast = deck.studyPlan(start, days).filter { !skipEmpty || it.count > 0 }
            val overdue = deck.overdueCount(start)
            if (summaryOnly) {
                val scheduledDays = forecast.count { it.count > 0 }
                val total = forecast.sumOf { it.count }
                println("""{"dias":$days,"dias_com_revisoes":$scheduledDays,"revisoes":$total,"atrasadas":$overdue}""")
                return
            }
            if (tsv) {
                println("data\trevisoes\tatrasadas")
                forecast.forEach { load ->
                    val late = if (load.day == start) overdue else 0
                    println("${load.day}\t${load.count}\t$late")
                }
                return
            }
            println("Plano de revisão: $days dia(s)")
            if (overdue > 0) println("Já atrasados no primeiro dia: $overdue")
            forecast.forEach { println("${it.day} | revisões=${it.count}") }
        }
        "search" -> {
            require(values.size == 1 || (values.size == 2 && values[1] == "--count-only")) {
                "Uso: search TERMO [--count-only]"
            }
            val matches = deck.search(values[0])
            if (values.size == 2) {
                println(matches.size)
                return
            }
            println("Encontrados: " + matches.size)
            matches.forEach(::showSummary)
        }
        "stats" -> {
            require(values.size == 1 || (values.size == 2 && values[1] == "--json")) {
                "Uso: stats AAAA-MM-DD [--json]"
            }
            val result = deck.stats(LocalDate.parse(values[0]))
            if (values.size == 2) {
                val next = result.nextDue?.let { "\"$it\"" } ?: "null"
                println("""{"cartoes":${result.total},"pendentes":${result.due},"aprendendo":${result.learning},"dominados":${result.mastered},"revisoes":${result.reviewCount},"proxima_data":$next}""")
                return
            }
            println("Cartões: " + result.total)
            println("Pendentes: " + result.due)
            println("Aprendendo: " + result.learning)
            println("Dominados: " + result.mastered)
            println("Revisões registradas: " + result.reviewCount)
            println("Próxima data: " + (result.nextDue?.toString() ?: "nenhuma"))
        }
        "show" -> {
            require(values.size == 1 || (values.size == 2 && values[1] == "--question-only")) {
                "Uso: show ID [--question-only]"
            }
            val item = deck.find(values[0])
            fun display(text: String) = text.replace("\r\n", "\n").replace('\r', '\n')
            println("Cartão: " + item.id)
            println("Pergunta:")
            println(display(item.question))
            if (values.size == 1) {
                println("Resposta:")
                println(display(item.answer))
            }
            println("Próxima revisão: " + item.dueOn)
        }
        "list" -> {
            required(0)
            val cards = deck.all()
            println("Total de cartões: " + cards.size)
            cards.forEach(::showSummary)
        }
        else -> throw IllegalArgumentException("Comando desconhecido: " + command)
    }
}
