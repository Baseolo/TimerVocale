package it.timervocale

sealed interface Command {
    data object StartActivity : Command
    data object EndActivity : Command
    data class Countdown(val seconds: Int) : Command
    data object Stop : Command
    /** Ferma e azzera timer e countdown. */
    data object Reset : Command
    /** Chiude l'app. */
    data object Exit : Command
    /** Ha detto "countdown" ma il tempo non è comprensibile. */
    data object BadCountdown : Command
}

/** Numeri da 0 a 99 scritti in lettere, come li restituisce il riconoscitore. */
val ITALIAN_NUMBERS: Map<String, Int> = buildMap {
    listOf(
        "zero", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove",
        "dieci", "undici", "dodici", "tredici", "quattordici", "quindici", "sedici",
        "diciassette", "diciotto", "diciannove",
    ).forEachIndexed { n, word -> put(word, n) }
    put("un", 1)
    val units = listOf("", "uno", "due", "tre", "quattro", "cinque", "sei", "sette", "otto", "nove")
    listOf("venti", "trenta", "quaranta", "cinquanta", "sessanta", "settanta", "ottanta", "novanta")
        .forEachIndexed { i, tens ->
            units.forEachIndexed { u, unit ->
                // ventuno, ventotto: cade la vocale finale della decina
                val stem = if (u == 1 || u == 8) tens.dropLast(1) else tens
                put(stem + unit, (i + 2) * 10 + u)
            }
        }
}

private const val UNKNOWN = "[unk]"
private val RESET_WORDS = listOf("azzera", "resetta", "ricomincia")

/** Frasi che il riconoscitore deve aspettarsi; tutto il resto diventa [unk]. */
fun grammarPhrases(): List<String> = buildList {
    add("inizio attività")
    add("fine attività")
    add("stop")
    add("esci")
    for (word in RESET_WORDS) {
        add(word)
        add("$word tutto")
    }
    add("countdown")
    add("countdown un minuto")
    add("countdown un minuto e mezzo")
    add("countdown mezzo minuto")
    add("minuti e mezzo")
    for ((word, n) in ITALIAN_NUMBERS) {
        if (n == 0 || word == "uno") continue
        if (n > 1) add("countdown $word minuti")
        if (n > 1) add("countdown $word secondi")
        if (n in 2..59) {
            add("un minuto e $word secondi")
            add("minuti e $word secondi")
        }
    }
    add(UNKNOWN)
}

fun parseCommand(text: String): Command? {
    val words = text.lowercase().split(' ').filter { it.isNotEmpty() }
        .dropWhile { it == UNKNOWN }.dropLastWhile { it == UNKNOWN }
    when (words) {
        listOf("inizio", "attività") -> return Command.StartActivity
        listOf("fine", "attività") -> return Command.EndActivity
        listOf("esci") -> return Command.Exit
    }
    if (words.firstOrNull() in RESET_WORDS && words.drop(1).all { it == "tutto" }) return Command.Reset
    if (words.isNotEmpty() && words.all { it == "stop" }) return Command.Stop
    val start = words.lastIndexOf("countdown")
    if (start < 0) return null
    val seconds = parseDuration(words.drop(start + 1).dropWhile { it == UNKNOWN })
    return if (seconds == null) Command.BadCountdown else Command.Countdown(seconds)
}

/** "due minuti e trenta secondi", "un minuto e mezzo", "mezzo minuto", "un minuto e trenta"... */
internal fun parseDuration(words: List<String>): Int? {
    var i = 0
    var total = 0
    var minutesSeen = false
    fun peek() = words.getOrNull(i)

    if (words == listOf("mezzo", "minuto")) return 30
    var number = ITALIAN_NUMBERS[peek()] ?: return null
    i++
    if (peek() == "minuto" || peek() == "minuti") {
        i++
        minutesSeen = true
        total = number * 60
        if (peek() == null) return total.takeIf { it > 0 }
        if (peek() == "e") i++
        if (words.drop(i) == listOf("mezzo")) return total + 30
        number = ITALIAN_NUMBERS[peek()] ?: return null
        i++
    }
    when (peek()) {
        "secondo", "secondi" -> i++
        null -> if (!minutesSeen) return null // "countdown trenta": minuti o secondi?
        else -> return null
    }
    return if (i == words.size) (total + number).takeIf { it > 0 } else null
}

/**
 * Trasforma i risultati del riconoscitore in comandi.
 * Durante il countdown ascolta solo "stop" e "azzera"; altrimenti tutto tranne "stop".
 */
class VoiceInterpreter {
    private var stopPartials = 0
    private var pendingSince: Long? = null

    /** Risultato provvisorio: serve a reagire subito a "stop". */
    fun onPartial(text: String, countdownRunning: Boolean): Command? {
        if (!countdownRunning || parseCommand(text) != Command.Stop) {
            stopPartials = 0
            return null
        }
        // due conferme di fila, perché un rumore non fermi il countdown
        if (++stopPartials < 2) return null
        stopPartials = 0
        return Command.Stop
    }

    fun onFinal(text: String, countdownRunning: Boolean, nowMs: Long): Command? {
        stopPartials = 0
        if (text.isBlank()) return null
        val pending = pendingSince?.let { nowMs - it < PENDING_MS } == true
        pendingSince = null
        if (countdownRunning) {
            return parseCommand(text).takeIf { it == Command.Stop || it == Command.Reset }
        }

        // "countdown" ... pausa ... "due minuti"
        var command = parseCommand(text)
        if (command == null && pending) command = parseCommand("countdown $text")
        if (command == Command.BadCountdown && text.replace(UNKNOWN, "").trim() == "countdown") {
            pendingSince = nowMs
            return null
        }
        return command.takeIf { it != Command.Stop }
    }

    private companion object { const val PENDING_MS = 5_000L }
}
