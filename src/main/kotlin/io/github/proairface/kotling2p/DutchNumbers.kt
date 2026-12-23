package io.github.proairface.kotling2p

/**
 * Spells out a Dutch number token ("263", "12,5", "2e", "123a") as spoken words, already in
 * espeak-style IPA, for [DutchG2P].
 *
 * Before this existed, digits went straight into the letter-to-sound model, which has never seen
 * one, so a house number or a distance simply vanished from the spoken sentence ("Keizersgracht
 * 123" came out as "Keizersgracht"). The transcriptions are fixed per number word rather than
 * predicted, because there are only a few dozen of them and each one is said in nearly every
 * route.
 *
 * The shape follows what espeak-ng produces for the same digits, since that is what the Piper
 * voices were trained on (checked against `piper_phonemize` output for verification only; no
 * espeak code or data is used here):
 *
 * - Dutch order and joining: "263" is "tweehonderd drieënzestig", units before tens with "en"
 *   in between, a word break after "honderd" and "duizend" when more follows.
 * - The first number word carries primary stress, every later one secondary stress
 *   (`tʋˈeːhˌɔndər trˌiɛnzˌɛstəx`). This is the one place this class uses secondary stress:
 *   a number is a run of separate words glued together, not an ordinary compound.
 * - The final `t` of "honderd"/"duizend" is dropped before a consonant and kept before a vowel
 *   or at the end, as espeak does ("honderd drieëntwintig" vs. "honderd één").
 * - The number one is `eːn`, never the article `ən`.
 *
 * Numbers above 999 999, and numbers written with a leading zero (phone numbers, postcodes),
 * are read digit by digit: nobody says a phone number as "zes miljoen ...".
 */
/** One spoken word: its parts as (ipa, stress) with stress 1 = primary, 2 = secondary. */
internal typealias Word = List<Pair<String, Int>>

internal object DutchNumbers {

    /**
     * A digit token, optionally with a decimal part, dot-grouped thousands, an ordinal suffix or
     * a house-number letter. "1.5" is a decimal too (Valhalla writes its distances that way), but
     * "10.30 uur" is a clock time. Matched before the word pattern in [DutchG2P]'s tokenizer.
     */
    val TOKEN = Regex("""\d{1,3}(?:\.\d{3})+(?![\d.])|\d+(?:,\d+|\.(?!\d\d\s*uur)\d+)?""")

    private val GROUPED = Regex("""\d{1,3}(?:\.\d{3})+""")
    private val ORDINAL_SUFFIX = Regex("""^(ste|de|e)$""")

    private val UNITS = listOf(
        "nɵl", "eːn", "tʋeː", "dri", "vir", "vɛɪf", "zɛs", "zeːvən", "ɑxt", "neːɣən",
        "tin", "ɛlf", "tʋaːlf", "dɛrtin", "veːrtin", "vɛɪftin", "zɛstin", "zeːvəntin", "ɑxtin", "neːɣəntin",
    )
    private val TENS = listOf(
        "", "", "tʋɪntəx", "dɛrtəx", "veːrtəx", "vɛɪftəx", "zɛstəx", "zeːvəntəx", "tɑxtəx", "neːɣəntəx",
    )
    private const val HONDERD = "hɔndərt"
    private const val DUIZEND = "dœyzənt"
    private const val EN = "ɛn"
    private const val KOMMA = "kɔmaː"

    /** Dutch letter names, for the "a" in "123a". */
    val LETTERS: Map<Char, String> = mapOf(
        'a' to "aː", 'b' to "beː", 'c' to "seː", 'd' to "deː", 'e' to "eː", 'f' to "ɛf",
        'g' to "ɣeː", 'h' to "haː", 'i' to "i", 'j' to "jeː", 'k' to "kaː", 'l' to "ɛl",
        'm' to "ɛm", 'n' to "ɛn", 'o' to "oː", 'p' to "peː", 'q' to "ky", 'r' to "ɛr",
        's' to "ɛs", 't' to "teː", 'u' to "y", 'v' to "veː", 'w' to "ʋeː", 'x' to "ɪks",
        'y' to "ɛɪ", 'z' to "zɛt",
    )

    /**
     * [digits] is the matched [TOKEN]; [suffix] is any letters written directly after it
     * ("e" in "2e", "a" in "123a"). Returns the spoken words, never empty.
     */
    fun spell(digits: String, suffix: String = ""): List<Word> {
        val ordinal = ORDINAL_SUFFIX.matches(suffix)
        val words = when {
            ',' in digits -> {
                val (whole, fraction) = digits.split(',', limit = 2)
                stressed(cardinal(whole)) + listOf(listOf(KOMMA to 2)) + fractionWords(fraction)
            }
            '.' in digits && !GROUPED.matches(digits) -> return spell(digits.replace('.', ','), suffix)
            '.' in digits -> stressed(cardinal(digits.replace(".", "")))
            else -> stressed(cardinal(digits))
        }.let { if (ordinal && ',' !in digits) toOrdinal(it) else it }

        if (ordinal || suffix.isEmpty()) return words
        // A house-number letter ("123a"), each letter said as its own name, stressed: espeak
        // gives "123a" a separate, primary-stressed ˈaː.
        return words + suffix.mapNotNull { LETTERS[it] }.map { listOf(it to 1) }
    }

    // "12,5" is "twaalf komma vijf", but "12,25" is "twaalf komma vijfentwintig".
    private fun fractionWords(fraction: String): List<Word> =
        if (fraction.length > 1 && fraction.startsWith('0')) digitByDigit(fraction, primaryFirst = false)
        else stressed(cardinal(fraction)).map { word -> word.map { (ipa, s) -> ipa to (if (s == 1) 2 else s) } }

    /** Raw parts per word, before stress: true marks a stressable number word, false the "en" joint. */
    private fun cardinal(digits: String): List<List<Pair<String, Boolean>>> {
        if (digits.length > 1 && digits.startsWith('0') || digits.length > 6) return digitParts(digits)
        val n = digits.toInt()
        if (n == 0) return listOf(listOf(UNITS[0] to true))

        val words = mutableListOf<List<Pair<String, Boolean>>>()
        val thousands = n / 1000
        val rest = n % 1000
        if (thousands > 0) {
            val word = mutableListOf<Pair<String, Boolean>>()
            if (thousands > 1) {
                below1000(thousands).let { parts -> parts.dropLast(1).forEach(words::add); word += parts.last() }
            }
            word += DUIZEND to true
            words += word
        }
        if (rest > 0) words += below1000(rest)
        return dropLinkingT(words)
    }

    private fun below1000(n: Int): List<List<Pair<String, Boolean>>> {
        val words = mutableListOf<List<Pair<String, Boolean>>>()
        val hundreds = n / 100
        val rest = n % 100
        if (hundreds > 0) {
            val word = mutableListOf<Pair<String, Boolean>>()
            if (hundreds > 1) word += UNITS[hundreds] to true
            word += HONDERD to true
            words += word
        }
        if (rest > 0) words += below100(rest)
        return words
    }

    private fun below100(n: Int): List<Pair<String, Boolean>> {
        if (n < 20) return listOf(UNITS[n] to true)
        val unit = n % 10
        val tens = TENS[n / 10] to true
        // "drieënzestig", "eenentwintig": the joint is its own unstressed syllable either way.
        return if (unit == 0) listOf(tens) else listOf(UNITS[unit] to true, EN to false, tens)
    }

    private fun digitParts(digits: String) = digits.map { listOf(UNITS[it - '0'] to true) }

    private fun digitByDigit(digits: String, primaryFirst: Boolean): List<Word> =
        digits.mapIndexed { i, c -> listOf(UNITS[c - '0'] to if (primaryFirst && i == 0) 1 else 2) }

    /**
     * Drops the final t of "honderd"/"duizend" when the next sound in the same number is a
     * consonant: "tweehonderd drieënzestig" is said `tʋˈeːhˌɔndər trˌiɛn...`.
     */
    private fun dropLinkingT(words: List<List<Pair<String, Boolean>>>): List<List<Pair<String, Boolean>>> {
        val flat = words.flatMapIndexed { w, parts -> parts.indices.map { w to it } }
        val result = words.map { it.toMutableList() }
        flat.forEachIndexed { i, (w, p) ->
            val ipa = result[w][p].first
            if (ipa != HONDERD && ipa != DUIZEND) return@forEachIndexed
            val next = flat.getOrNull(i + 1)?.let { (nw, np) -> result[nw][np].first } ?: return@forEachIndexed
            if (next.first() !in VOWEL_STARTS) result[w][p] = ipa.dropLast(1) to true
        }
        return result
    }

    private const val VOWEL_STARTS = "aeiouyɛɪɔʏɵəœɑ"

    private fun stressed(words: List<List<Pair<String, Boolean>>>): List<Word> {
        var first = true
        return words.map { parts ->
            parts.map { (ipa, stressable) ->
                ipa to when {
                    !stressable -> 0
                    first -> 1.also { first = false }
                    else -> 2
                }
            }
        }
    }

    /**
     * Writes a [Word] as IPA with its stress marks where espeak puts them: before the vowel,
     * after the syllable's onset (`tʋˈeː`, not `ˈtʋeː`). The model's own output already marks
     * stress per vowel; these hand-written number words are whole syllables, so they need this.
     */
    fun render(word: Word): String = word.joinToString("") { (ipa, stress) ->
        val marker = when (stress) { 1 -> "ˈ"; 2 -> "ˌ"; else -> return@joinToString ipa }
        val vowel = ipa.indexOfFirst { it in VOWEL_STARTS }.coerceAtLeast(0)
        ipa.substring(0, vowel) + marker + ipa.substring(vowel)
    }

    /** "twee" → "tweede", "acht" → "achtste", "twintig" → "twintigste", "honderd" → "honderdste". */
    private fun toOrdinal(words: List<Word>): List<Word> {
        val last = words.last()
        val (ipa, stress) = last.last()
        val full = if (ipa == "hɔndər" || ipa == "dœyzən") ipa + "t" else ipa
        val ordinal = ORDINAL_UNITS[full] ?: when {
            full.endsWith("tin") -> full + "də"
            else -> full + "stə"
        }
        return words.dropLast(1) + listOf(last.dropLast(1) + (ordinal to stress))
    }

    private val ORDINAL_UNITS = mapOf(
        "eːn" to "eːrstə", "tʋeː" to "tʋeːdə", "dri" to "dɛrdə", "vir" to "virdə",
        "vɛɪf" to "vɛɪfdə", "zɛs" to "zɛzdə", "zeːvən" to "zeːvəndə", "ɑxt" to "ɑxtstə",
        "neːɣən" to "neːɣəndə", "tin" to "tində", "ɛlf" to "ɛlfdə", "tʋaːlf" to "tʋaːlfdə",
        "nɵl" to "nɵlstə",
    )
}
