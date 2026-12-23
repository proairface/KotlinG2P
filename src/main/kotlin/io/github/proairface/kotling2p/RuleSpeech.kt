package io.github.proairface.kotling2p

/**
 * What the rule-based languages share: cutting a sentence into words, numbers and pauses. The
 * languages themselves ([SpanishG2P], [ItalianG2P]) are spelling rules written from the published
 * orthography of each language; espeak-ng's output was used to compare against, never copied from.
 */
internal object RuleSpeech {
    /** "1.500" (grouped), "3,5" and Valhalla's own "1.5", "12", a word with its inner apostrophes, or one pause mark. */
    private val TOKEN = Regex("""(\d{1,3}(?:\.\d{3})+(?![\d.])|\d+(?:[.,]\d{1,2}(?!\d))?)|([\p{L}\p{M}]+(?:['’][\p{L}\p{M}]*)*)|([,:;.!?])""")

    /**
     * [text] as pieces of sound joined with spaces, pause marks attached to the word before them.
     * [number] spells digits as words; [word] turns one lowercase word into sound (empty when it has
     * no letter this language can read); [letter] is a letter's name, for road numbers.
     */
    fun transcribe(
        text: String,
        number: (String) -> List<String>,
        word: (String) -> String,
        letter: (Char) -> String?,
    ): String {
        val out = StringBuilder()
        fun add(ipa: String) {
            if (ipa.isEmpty()) return
            if (out.isNotEmpty()) out.append(' ')
            out.append(ipa)
        }
        val tokens = TOKEN.findAll(text).toList()
        tokens.forEachIndexed { i, t ->
            val (digits, letters, pause) = t.destructured
            when {
                pause.isNotEmpty() -> if (out.isNotEmpty() && out.last() !in PAUSES) out.append(pause)
                digits.isNotEmpty() -> number(digits).forEach { add(word(it)) }
                isCode(text, tokens, i) -> letters.lowercase().forEach { c -> letter(c)?.let { add(word(it)) } }
                else -> add(word(letters.lowercase().replace('’', '\'')))
            }
        }
        return out.toString()
    }

    /** "A" in "A-7", "SS" in "SS16", "B" in "12B": capitals touching a number are read as letters. */
    private fun isCode(text: String, tokens: List<MatchResult>, i: Int): Boolean {
        val t = tokens[i]
        if (t.value.length > 3 || !t.value.all { it.isUpperCase() }) return false
        val next = tokens.getOrNull(i + 1)
        val previous = tokens.getOrNull(i - 1)
        val beforeNumber = next != null && next.value[0].isDigit() &&
            text.substring(t.range.last + 1, next.range.first).let { it.isEmpty() || it == "-" || it == " " }
        val afterNumber = previous != null && previous.value[0].isDigit() && previous.range.last + 1 == t.range.first
        return beforeNumber || afterNumber
    }

    /**
     * Digits to words with [below1000] for a group of three. Read digit by digit when nobody would say
     * it as an amount: a leading zero (postcodes, phone numbers) or a million and more.
     */
    fun spell(digits: String, comma: String, below1000: (Int) -> List<String>, thousands: (Int) -> List<String>): List<String> {
        // Three digits after a point are thousands, fewer are decimals.
        val grouped = digits.length - digits.lastIndexOf('.') == 4 && '.' in digits
        val parts = if (grouped) listOf(digits.replace(".", "")) else digits.replace('.', ',').split(',')
        val whole = parts[0]
        fun each(s: String) = s.flatMap { below1000(it - '0') }
        val words = if (whole.length > 6 || (whole.length > 1 && whole[0] == '0')) each(whole) else {
            val n = whole.toInt()
            when {
                n < 1000 -> below1000(n)
                n % 1000 == 0 -> thousands(n / 1000)
                else -> thousands(n / 1000) + below1000(n % 1000)
            }
        }
        return if (parts.size > 1) words + comma + each(parts[1]) else words
    }

    /** "2ª", "1.º" and "2°" as the ordinal words given, feminine for ª and after "salida"/"uscita". */
    fun ordinals(text: String, masculine: List<String>, feminine: List<String>): String =
        ORDINAL.replace(text) { m ->
            val n = m.groupValues[2].toInt() - 1
            val words = if (m.groupValues[3] == "ª" || m.groupValues[1].isNotEmpty()) feminine else masculine
            words.getOrNull(n)?.let { m.groupValues[1] + it } ?: m.value
        }

    private val ORDINAL = Regex("""((?:salida|uscita) )?(?<![\d.,])(\d{1,2})\.?([ªº°])""")

    /** Letters of neighbouring languages, as the nearest letter a reader of this language would say. */
    fun foreignLetter(c: Char): Char = FOREIGN[c] ?: c

    private const val PAUSES = ",:;.!?"
    private val FOREIGN: Map<Char, Char> = buildMap {
        for ((plain, letters) in listOf(
            'a' to "âäãåāăą", 'e' to "êëēėęě", 'i' to "îïīįı", 'o' to "ôöõøōő", 'u' to "ûūůűų", 'c' to "ćčç", 's' to "śšşșß",
            'z' to "źżž", 'n' to "ńňņ", 'l' to "łľļ", 'r' to "řŕ", 't' to "ťțţ", 'd' to "ďđð", 'g' to "ğģ", 'y' to "ýÿ", 'k' to "ķ",
        )) for (l in letters) put(l, plain)
    }
}
