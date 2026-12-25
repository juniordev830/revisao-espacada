import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.time.LocalDate

private fun failure(block: () -> Unit) {
    check(runCatching(block).isFailure) {
        "A operação deveria rejeitar esta entrada"
    }
}

fun runDeckTests() {
    val today = LocalDate.parse("2026-11-08")
    val deck = StudyDeck()

    check(deck.all().isEmpty())
    check(deck.stats(today).total == 0)
    check(deck.stats(today).nextDue == null)
    check(deck.due(today).isEmpty())

    val mixed = StudyDeck(listOf(
        StudyItem("z", "Pergunta", "Resposta", Card(), today),
        StudyItem("a", "Pergunta", "Resposta", Card(6, 3), today, Int.MAX_VALUE, today.minusDays(6)),
        StudyItem("future", "Pergunta", "Resposta", Card(), today.plusDays(2)),
        StudyItem("late", "Pergunta", "Resposta", Card(1, 1), today.minusDays(2), 1, today.minusDays(3)),
    ))
    check(mixed.due(today, limit = 2).map { it.id } == listOf("late", "a"))
    check(mixed.due(today, overdueOnly = true).map { it.id } == listOf("late"))
    check(mixed.dueToday(today, limit = 1).map { it.id } == listOf("a"))
    check(mixed.stats(today) == DeckStats(4, 3, 3, 1, Int.MAX_VALUE, today.minusDays(2)))

    val unicode = StudyDeck()
    val intact = unicode.add("unicode", "O que estudar hoje? 📚", "Uma seção 🚀", today)
    val beforeUnicode = DeckStore.render(unicode)
    check(DeckStore.parse(beforeUnicode).find("unicode") == intact)
    for (invalid in listOf("Pergunta \uD83D", "\uDC00 resposta")) {
        failure { unicode.add("invalid", invalid, "Resposta", today) }
        failure { unicode.add("invalid", "Pergunta", invalid, today) }
        failure { unicode.edit("unicode", "Pergunta alterada", invalid) }
        check(DeckStore.render(unicode) == beforeUnicode)
    }

    val first = deck.add(
        "kotlin-1", "O que é uma data class?",
        "Uma classe com igualdade e cópia geradas", today
    )
    check(first.card.interval == 0L)
    check(first.reviewCount == 0)
    check(first.dueOn == today)
    check(deck.due(today).map { it.id } == listOf("kotlin-1"))

    deck.add(
        "git-1", "O que faz git status?",
        "Mostra o estado do repositório", today.plusDays(2)
    )
    check(deck.stats(today).total == 2)
    check(deck.stats(today).due == 1)
    check(deck.stats(today).learning == 2)
    check(deck.search("GIT").size == 1)
    check(deck.search("classe").size == 1)
    check(deck.search("").size == 2)
    check(deck.search("NÃO EXISTE").isEmpty())

    failure { deck.add("git-1", "Duplicado", "Resposta", today) }
    failure { deck.add("invalid id", "Pergunta", "Resposta", today) }
    failure { deck.add("ok", "", "Resposta", today) }
    failure { deck.add("ok", "Pergunta", "   ", today) }
    failure { deck.add("ok", "P".repeat(2001), "Resposta", today) }
    failure { deck.due(today, 0) }
    failure { deck.due(today, 1001) }
    failure { deck.search("x".repeat(101)) }
    failure { deck.studyPlan(today, 0) }
    failure { deck.studyPlan(today, 32) }
    val planning = StudyDeck()
    planning.add("late", "O que é atraso?", "Revisão pendente", today.minusDays(5))
    planning.add("today", "O que é hoje?", "Revisão do dia", today)
    planning.add("tomorrow", "O que vem depois?", "Amanhã", today.plusDays(1))
    planning.add("later", "Quando revisar?", "Próximo mês", today.plusDays(20))
    check(planning.studyPlan(today, 3) == listOf(
        DailyReviewLoad(today, 2),
        DailyReviewLoad(today.plusDays(1), 1),
        DailyReviewLoad(today.plusDays(2), 0)
    ))
    check(planning.find("late").dueOn == today.minusDays(5))
    check(StudyDeck().studyPlan(today, 1) == listOf(DailyReviewLoad(today, 0)))
    failure { deck.find("não-existe") }
    failure { deck.remove("não-existe") }

    val edited = deck.edit("git-1", "Qual comando mostra alterações?", "git status")
    check(edited.question == "Qual comando mostra alterações?")
    check(edited.answer == "git status")
    check(edited.reviewCount == 0)

    val firstReview = deck.answer("kotlin-1", 5, today)
    check(firstReview.reviewCount == 1)
    check(firstReview.card.streak == 1)
    check(firstReview.card.interval == 1L)
    check(firstReview.dueOn == today.plusDays(1))
    check(deck.stats(today).due == 0)

    val secondReview = deck.answer("kotlin-1", 5, today.plusDays(1))
    check(secondReview.reviewCount == 2)
    check(secondReview.card.streak == 2)
    check(secondReview.card.interval == 6L)
    check(secondReview.dueOn == today.plusDays(7))

    failure { deck.answer("kotlin-1", -1, today.plusDays(1)) }
    failure { deck.answer("kotlin-1", 6, today.plusDays(1)) }
    failure { deck.answer("kotlin-1", 5, today.minusDays(1)) }

    val failedReview = deck.answer("kotlin-1", 0, today.plusDays(7))
    check(failedReview.card.streak == 0)
    check(failedReview.card.interval == 1L)
    check(failedReview.dueOn == today.plusDays(8))
    check(deck.stats(today.plusDays(7)).reviewCount == 3)
    check(deck.stats(today.plusDays(7)).mastered == 0)

    failure { deck.add("invalid-control", "Pergunta\u0001X", "Resposta", today) }
    failure { deck.add("invalid-del", "Pergunta", "Resposta\u007F", today) }
    for (control in listOf('\u0085', '\u009B', '\u009D')) {
        failure { deck.add("invalid-c1", "Pergunta${control}X", "Resposta", today) }
        failure { deck.add("invalid-c1", "Pergunta", "Resposta${control}", today) }
    }
    check(deck.all().none { it.id.startsWith("invalid-") })

    // Study text may contain tabs, newlines and Unicode; serialization preserves all.
    deck.add(
        "complex-1", "Pergunta\ncom linha e tab\t",
        "Resposta com á, é, ç e emoji 🎸",
        today
    )
    check(deck.search("emoji").size == 1)
    val serialized = DeckStore.render(deck)
    check(serialized.startsWith("GX_STUDY_DECK_V1\n"))
    check(DeckStore.parse(serialized).all() == deck.all())

    val temporaryDirectory = Files.createTempDirectory("gx-study-tests-")
    val path = temporaryDirectory.resolve("private/deck.tsv")
    try {
        check(DeckStore.load(path).all().isEmpty())
        DeckStore.save(path, deck)
        check(Files.exists(path))
        val restored = DeckStore.load(path)
        check(restored.all() == deck.all())
        check(restored.stats(today).total == 3)
        check(restored.find("complex-1").question.contains("\n"))
        check(restored.find("complex-1").answer.contains("🎸"))

        // Saving a changed deck updates only the requested local file.
        restored.remove("git-1")
        DeckStore.save(path, restored)
        check(DeckStore.load(path).all().size == 2)

        val previousFile = Files.readString(path)
        failure { DeckStore.save(path, StudyDeck(listOf(
            first.copy(id = "broken id")
        ))) }
        check(Files.readString(path) == previousFile)

        Files.writeString(path, "INVALID\n")
        failure { DeckStore.load(path) }
        Files.writeString(path, "GX_STUDY_DECK_V1\nnot\ta\tvalid\n")
        failure { DeckStore.load(path) }
        Files.writeString(
            path, "x".repeat(1_000_001), StandardCharsets.UTF_8
        )
        failure { DeckStore.load(path) }
    } finally {
        Files.deleteIfExists(path)
        Files.deleteIfExists(path.parent)
        Files.deleteIfExists(temporaryDirectory)
    }

    failure { DeckStore.parse("GX_STUDY_DECK_V1\n\n") }
    failure { DeckStore.parse("GX_STUDY_DECK_V1\n\n" + DeckStore.render(deck).substringAfter('\n')) }
    check(DeckStore.parse("GX_STUDY_DECK_V1\n").all().isEmpty())

    failure { DeckStore.parse("INVALID\n") }
    failure { DeckStore.parse("GX_STUDY_DECK_V1\nbad\tentry\n") }
    failure { StudyDeck(listOf(first, first)) }
    failure { StudyDeck.validate(
        first.copy(card = Card(0, 0, Double.NaN))
    ) }

    val removed = deck.remove("kotlin-1")
    check(removed.id == "kotlin-1")
    check(deck.all().none { it.id == "kotlin-1" })

    // Real CLI integration: add, review and display from the same local file.
    val cliDirectory = Files.createTempDirectory("gx-study-cli-")
    val cliFile = cliDirectory.resolve("deck.tsv")
    try {
        runDeckCli(listOf(
            cliFile.toString(), "add", "card1",
            "O que é uma API?", "Interface de programação",
            "2026-11-08"
        ))
        check(DeckStore.load(cliFile).all().size == 1)
        runDeckCli(listOf(
            cliFile.toString(), "review", "card1", "5", "2026-11-08"
        ))
        check(DeckStore.load(cliFile).find("card1").reviewCount == 1)
        runDeckCli(listOf(cliFile.toString(), "due", "2026-11-09"))
        val largerDeck = DeckStore.load(cliFile)
        largerDeck.add("atrasado", "Pergunta A", "Resposta A", LocalDate.parse("2026-11-07"))
        largerDeck.add("futuro", "Pergunta B", "Resposta B", LocalDate.parse("2026-11-30"))
        DeckStore.save(cliFile, largerDeck)
        val beforeList = Files.readAllBytes(cliFile)
        fun cliOutput(vararg args: String): List<String> {
            val buffer = ByteArrayOutputStream()
            val before = System.out
            try {
                PrintStream(buffer, true, Charsets.UTF_8).use {
                    System.setOut(it)
                    runDeckCli(listOf(cliFile.toString(), *args))
                }
            } finally {
                System.setOut(before)
            }
            return buffer.toString(Charsets.UTF_8).trimEnd().lines()
        }
        check(cliOutput("stats", "2026-11-09", "--json") == listOf(
            """{"cartoes":3,"pendentes":2,"aprendendo":3,"dominados":0,"revisoes":1,"proxima_data":"2026-11-07"}"""
        ))
        check(runCatching { cliOutput("stats", "2026-11-09", "--jsno") }
            .exceptionOrNull() is IllegalArgumentException)
        check(Files.readAllBytes(cliFile).contentEquals(beforeList))
        val limited = cliOutput("due", "2026-11-09", "1")
        check(limited[0] == "Revisões pendentes: 2")
        check(limited[1] == "Exibindo: 1 de 2")
        check(limited.size == 3 && limited[2].startsWith("atrasado |"))
        val allDue = cliOutput("due", "2026-11-09", "2")
        check(allDue.size == 3 && allDue[0] == "Revisões pendentes: 2")
        check(allDue.none { it.startsWith("futuro |") || it.startsWith("Exibindo:") })
        check(cliOutput("show", "card1") == listOf(
            "Cartão: card1", "Pergunta:", "O que é uma API?", "Resposta:",
            "Interface de programação", "Próxima revisão: 2026-11-09"
        ))
        check(cliOutput("show", "card1", "--question-only") == listOf(
            "Cartão: card1", "Pergunta:", "O que é uma API?", "Próxima revisão: 2026-11-09"
        ))
        check(runCatching { cliOutput("show", "card1", "--question-only", "--question-only") }
            .exceptionOrNull() is IllegalArgumentException)
        check(runCatching { cliOutput("show", "card1", "--typo") }
            .exceptionOrNull() is IllegalArgumentException)
        check(Files.readAllBytes(cliFile).contentEquals(beforeList))
        check((allDue + cliOutput("list") + cliOutput("search", "API"))
            .none { it.contains("Interface de programação") })
        failure { cliOutput("show", "inexistente") }
        check(beforeList.contentEquals(Files.readAllBytes(cliFile)))
        largerDeck.remove("atrasado")
        largerDeck.remove("futuro")
        DeckStore.save(cliFile, largerDeck)
        runDeckCli(listOf(cliFile.toString(), "stats", "2026-11-09"))
        runDeckCli(listOf(cliFile.toString(), "plan", "2026-11-09", "3"))
        failure { runDeckCli(listOf(cliFile.toString(), "plan", "2026-11-09", "32")) }
        runDeckCli(listOf(cliFile.toString(), "search", "API"))
        runDeckCli(listOf(cliFile.toString(), "remove", "card1"))
        check(DeckStore.load(cliFile).all().isEmpty())
        check(cliOutput("stats", "2026-11-09", "--json") == listOf(
            """{"cartoes":0,"pendentes":0,"aprendendo":0,"dominados":0,"revisoes":0,"proxima_data":null}"""
        ))
    } finally {
        Files.deleteIfExists(cliFile)
        Files.deleteIfExists(cliDirectory.resolve("deck.tsv.gx-deck.lock"))
        Files.deleteIfExists(cliDirectory)
    }

    println("Baralho de revisão: testes aprovados.")

    val invalidUtf8 = Files.createTempFile("gx-deck-invalid-", ".tsv")
    try {
        Files.write(invalidUtf8, byteArrayOf(0xC3.toByte(), 0x28))
        failure { DeckStore.load(invalidUtf8) }
    } finally {
        Files.deleteIfExists(invalidUtf8)
    }

    val oversized = Files.createTempFile("gx-deck-oversized-", ".tsv")
    try {
        Files.write(oversized, ByteArray(1_000_001))
        failure { DeckStore.load(oversized) }
    } finally {
        Files.deleteIfExists(oversized)
    }
}
