import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.text.Normalizer
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Base64

/**
 * Study-deck domain model. Keeps the original review() algorithm unchanged.
 */
data class StudyItem(
    val id: String,
    val question: String,
    val answer: String,
    val card: Card,
    val dueOn: LocalDate,
    val reviewCount: Int = 0,
    val lastReviewedOn: LocalDate? = null
)

data class DeckStats(
    val total: Int,
    val due: Int,
    val learning: Int,
    val mastered: Int,
    val reviewCount: Int,
    val nextDue: LocalDate?
)

/** Expected review load, not a notification or an automatic reschedule. */
data class DailyReviewLoad(val day: LocalDate, val count: Int)

private val latinMarks = Regex("(\\p{IsLatin})\\p{M}+")

private fun foldLatinAccents(text: String): String {
    val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
    return Normalizer.normalize(latinMarks.replace(decomposed, "$1"), Normalizer.Form.NFC)
}

class StudyDeck(initial: Collection<StudyItem> = emptyList()) {
    private val cards = mutableMapOf<String, StudyItem>()
    private val dueOrder = compareBy<StudyItem> { it.dueOn }.thenBy { it.id }

    init {
        require(initial.size <= MAX_CARDS) { "Baralho grande demais" }
        for (item in initial) {
            validate(item)
            require(cards.putIfAbsent(item.id, item) == null) {
                "Identificador duplicado: " + item.id
            }
        }
    }

    fun all(): List<StudyItem> = cards.values
        .sortedWith(dueOrder)

    fun find(id: String): StudyItem =
        cards[id] ?: throw NoSuchElementException("Cartão inexistente: " + id)

    fun add(id: String, question: String, answer: String, initialDay: LocalDate): StudyItem {
        require(cards.size < MAX_CARDS) { "Limite de cartões atingido" }
        val item = StudyItem(
            id = id, question = question, answer = answer,
            card = Card(), dueOn = initialDay
        )
        validate(item)
        require(!cards.containsKey(id)) { "Cartão já cadastrado" }
        cards[id] = item
        return item
    }

    fun edit(id: String, question: String, answer: String): StudyItem {
        val original = find(id)
        val changed = original.copy(question = question, answer = answer)
        validate(changed)
        cards[id] = changed
        return changed
    }

    fun remove(id: String): StudyItem =
        cards.remove(id) ?: throw NoSuchElementException("Cartão inexistente: " + id)

    fun answer(id: String, grade: Int, today: LocalDate): StudyItem =
        recordAnswer(id, grade, today, expectedReviewCount = null)

    fun answer(id: String, grade: Int, today: LocalDate, expectedReviewCount: Int): StudyItem {
        require(expectedReviewCount >= 0) { "Informe uma contagem de revisões não negativa" }
        return recordAnswer(id, grade, today, expectedReviewCount)
    }

    private fun recordAnswer(id: String, grade: Int, today: LocalDate, expectedReviewCount: Int?): StudyItem {
        val original = find(id)
        require(grade in 0..5) { "Nota deve ficar entre 0 e 5" }
        check(expectedReviewCount == null || original.reviewCount == expectedReviewCount) {
            "Total de revisões mudou (esperadas: $expectedReviewCount; atuais: ${original.reviewCount})"
        }
        require(original.lastReviewedOn == null || !today.isBefore(original.lastReviewedOn)) {
            "Revisões precisam respeitar a ordem cronológica"
        }
        require(original.reviewCount < Int.MAX_VALUE) { "Limite de revisões atingido" }
        val result = review(original.card, grade, today)
        val updated = original.copy(
            card = result.card, dueOn = result.next,
            reviewCount = original.reviewCount + 1, lastReviewedOn = today
        )
        validate(updated)
        cards[id] = updated
        return updated
    }

    fun overdueCount(today: LocalDate): Int = cards.values.count { it.dueOn.isBefore(today) }

    fun dueCount(today: LocalDate): Int = cards.values.count { !it.dueOn.isAfter(today) }

    fun dueTodayCount(today: LocalDate): Int = cards.values.count { it.dueOn == today }

    fun due(today: LocalDate, limit: Int = 100, overdueOnly: Boolean = false): List<StudyItem> =
        limitedDue(limit) { if (overdueOnly) it.dueOn.isBefore(today) else !it.dueOn.isAfter(today) }

    fun dueToday(today: LocalDate, limit: Int = 100): List<StudyItem> =
        limitedDue(limit) { it.dueOn == today }

    private fun limitedDue(limit: Int, matches: (StudyItem) -> Boolean): List<StudyItem> {
        require(limit in 1..1000) { "Limite precisa ficar entre 1 e 1000" }
        return cards.values.asSequence().filter(matches).sortedWith(dueOrder).take(limit).toList()
    }

    /**
     * Returns daily review counts for 1..31 consecutive days.
     * Already-overdue cards are included on the first day, never silently lost.
     * The forecast is read-only and leaves every due date unchanged.
     */
    fun studyPlan(start: LocalDate, days: Int = 7): List<DailyReviewLoad> {
        require(days in 1..31) { "Plano deve cobrir de 1 a 31 dias" }
        val lastSupportedDate = LocalDate.MAX
        require(ChronoUnit.DAYS.between(start, lastSupportedDate) >= days - 1) {
            "A janela ultrapassa a última data suportada ($lastSupportedDate); reduza DIAS"
        }
        val counts = IntArray(days)
        for (item in cards.values) {
            val offset = ChronoUnit.DAYS.between(start, item.dueOn)
            if (offset < days) {
                val position = if (offset < 0) 0 else offset.toInt()
                counts[position]++
            }
        }
        return List(days) { i -> DailyReviewLoad(start.plusDays(i.toLong()), counts[i]) }
    }

    fun search(query: String): List<StudyItem> {
        require(query.length <= 100) { "Consulta longa demais" }
        val needle = query.trim()
        if (needle.isEmpty()) return all()
        val textNeedle = foldLatinAccents(needle)
        return all().filter {
            it.id.contains(needle, ignoreCase = true) ||
                foldLatinAccents(it.question).contains(textNeedle, ignoreCase = true) ||
                foldLatinAccents(it.answer).contains(textNeedle, ignoreCase = true)
        }
    }

    fun stats(today: LocalDate): DeckStats {
        var due = 0
        var learning = 0
        var reviews = 0L
        var nextDue: LocalDate? = null
        for (item in cards.values) {
            if (!item.dueOn.isAfter(today)) due++
            if (item.card.streak < 3) learning++
            reviews += item.reviewCount
            if (nextDue == null || item.dueOn.isBefore(nextDue)) nextDue = item.dueOn
        }
        return DeckStats(cards.size, due, learning, cards.size - learning,
            reviews.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), nextDue)
    }

    companion object {
        const val MAX_CARDS = 2500
        const val MAX_TEXT = 2000

        fun validate(item: StudyItem) {
            require(item.id.matches(Regex("[A-Za-z0-9_-]{1,60}"))) {
                "Identificador inválido"
            }
            require(item.question.isNotBlank() && item.question.length <= MAX_TEXT) {
                "Pergunta inválida"
            }
            require(item.answer.isNotBlank() && item.answer.length <= MAX_TEXT) {
                "Resposta inválida"
            }
            // Allow human-readable multiline study cards, but no terminal control escapes.
            fun safeText(text: String): Boolean = text.none { char ->
                (char.code < 32 && char != '\n' && char != '\t' && char != '\r') ||
                    char.code == 127
            }
            require(safeText(item.question) && safeText(item.answer)) {
                "Caracteres inválidos"
            }
            // UTF-8 encoding would replace isolated UTF-16 surrogates on save.
            fun completeUnicode(text: String) =
                text.codePoints().noneMatch { it in 0xD800..0xDFFF }
            require(completeUnicode(item.question) && completeUnicode(item.answer)) {
                "Texto contém caracteres Unicode incompletos"
            }
            require(item.card.interval >= 0 && item.card.streak >= 0 &&
                item.card.ease.isFinite() && item.card.ease >= 1.3
            ) { "Estado de revisão inválido" }
            require(item.reviewCount >= 0) { "Contagem de revisões inválida" }
            require(item.lastReviewedOn == null || item.reviewCount > 0) {
                "Data de revisão exige contagem positiva"
            }
            require(item.lastReviewedOn == null ||
                !item.dueOn.isBefore(item.lastReviewedOn)) {
                "Próxima revisão não pode anteceder a última"
            }
        }
    }
}

/** Versioned TSV, with URL-safe Base64 for multiline content. */
object DeckStore {
    private const val HEADER = "GX_STUDY_DECK_V1"
    private const val MAX_BYTES = 1_000_000

    private fun encode(text: String): String =
        Base64.getUrlEncoder().withoutPadding()
            .encodeToString(text.toByteArray(StandardCharsets.UTF_8))

    private fun decodeUtf8(bytes: ByteArray): String {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return decoder.decode(ByteBuffer.wrap(bytes)).toString()
    }

    private fun decode(text: String): String =
        decodeUtf8(Base64.getUrlDecoder().decode(text))

    fun render(deck: StudyDeck): String {
        val rows = mutableListOf(HEADER)
        for (item in deck.all()) {
            rows += listOf(
                item.id, encode(item.question), encode(item.answer),
                item.card.interval.toString(), item.card.streak.toString(),
                item.card.ease.toString(), item.dueOn.toString(),
                item.reviewCount.toString(),
                item.lastReviewedOn?.toString() ?: "-"
            ).joinToString("\t")
        }
        return rows.joinToString("\n") + "\n"
    }

    fun parse(contents: String): StudyDeck {
        require(contents.toByteArray(StandardCharsets.UTF_8).size <= MAX_BYTES) {
            "Baralho ultrapassa 1 MB"
        }
        val lines = contents.removePrefix("\uFEFF").lines()
        require(lines.firstOrNull() == HEADER) { "Versão de arquivo inválida" }
        val items = mutableListOf<StudyItem>()
        for ((index, line) in lines.drop(1).withIndex()) {
            if (line.isEmpty()) {
                // A single trailing newline is normal; blank rows in between are corruption.
                require(index == lines.size - 2) { "Registro de cartão em branco" }
                continue
            }
            val fields = line.split('\t')
            require(fields.size == 9) { "Registro de cartão malformado" }
            val lineNumber = index + 2
            fun <T : Any> field(value: T?, name: String): T =
                requireNotNull(value) { "Linha $lineNumber: $name inválido" }
            fun date(value: String, name: String): LocalDate =
                try { LocalDate.parse(value) }
                catch (_: java.time.format.DateTimeParseException) {
                    throw IllegalArgumentException("Linha $lineNumber: $name inválido")
                }
            fun text(value: String, name: String): String =
                try { decode(value) }
                catch (_: IllegalArgumentException) {
                    throw IllegalArgumentException("Linha $lineNumber: $name inválida")
                }
                catch (_: java.nio.charset.CharacterCodingException) {
                    throw IllegalArgumentException("Linha $lineNumber: $name inválida")
                }
            val item = StudyItem(
                id = fields[0], question = text(fields[1], "pergunta"),
                answer = text(fields[2], "resposta"),
                card = Card(
                    interval = field(fields[3].toLongOrNull(), "intervalo"),
                    streak = field(fields[4].toIntOrNull(), "sequência"),
                    ease = field(fields[5].toDoubleOrNull(), "facilidade")
                ),
                dueOn = date(fields[6], "próxima revisão"),
                reviewCount = field(fields[7].toIntOrNull(), "contagem"),
                lastReviewedOn = if (fields[8] == "-") null
                    else date(fields[8], "última revisão")
            )
            StudyDeck.validate(item)
            items += item
            require(items.size <= StudyDeck.MAX_CARDS) {
                "Limite de cartões excedido"
            }
        }
        return StudyDeck(items)
    }

    fun load(path: Path): StudyDeck {
        if (!Files.exists(path)) return StudyDeck()
        require(Files.isRegularFile(path)) { "Arquivo não é regular" }
        Files.newInputStream(path).use { input ->
            val bytes = input.readNBytes(MAX_BYTES + 1)
            require(bytes.size <= MAX_BYTES) { "Baralho ultrapassa 1 MB" }
            return parse(decodeUtf8(bytes))
        }
    }

    // Lock the stable sidecar, not the TSV inode replaced by save().
    @Synchronized
    fun <T> update(path: Path, action: (StudyDeck) -> T): T {
        val absolute = path.toAbsolutePath()
        val name = absolute.fileName?.toString() ?: error("Nome de baralho inválido")
        val parent = absolute.parent ?: error("Diretório de baralho inválido")
        val suffix = ".gx-deck.lock"
        require(!name.endsWith(suffix, ignoreCase = true)) { "Nome de baralho reservado" }
        Files.createDirectories(parent)
        val canonicalParent = parent.toRealPath()
        val deckPath = canonicalParent.resolve(name)
        val lockPath = canonicalParent.resolve(name + suffix)
        FileChannel.open(
            lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS
        ).use { channel ->
            channel.lock().use {
                require(!Files.isSymbolicLink(deckPath)) { "Use o caminho real do baralho para gravar" }
                val deck = load(deckPath)
                val result = action(deck)
                save(deckPath, deck)
                return result
            }
        }
    }

    fun save(path: Path, deck: StudyDeck) {
        val data = render(deck)
        require(data.toByteArray(StandardCharsets.UTF_8).size <= MAX_BYTES) {
            "Baralho ultrapassa 1 MB"
        }
        val parent = path.toAbsolutePath().parent
        Files.createDirectories(parent)
        val temporary = Files.createTempFile(parent, ".gx-deck-", ".tmp")
        try {
            Files.writeString(temporary, data, StandardCharsets.UTF_8)
            try {
                Files.move(
                    temporary, path,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
