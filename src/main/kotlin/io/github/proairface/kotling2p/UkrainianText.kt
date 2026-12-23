package io.github.proairface.kotling2p

/**
 * Ukrainian for a Piper voice trained on plain text (`phoneme_type: text`): the voice reads Cyrillic
 * letters itself, so there are no phonemes here. What is left is what its alphabet lacks: digits are
 * spelled out and Latin names are written in Cyrillic, because the voice has no symbol for either.
 */
class UkrainianText {
    /** Named like the other languages' method, though what comes out is text and not IPA. */
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(ordinals(text), ::number, ::word) { LETTERS[it] ?: it.toString() }

    /** "2-й з'їзд" as "другий з'їзд": how Valhalla writes a roundabout exit. */
    private fun ordinals(text: String): String =
        ORDINAL.replace(text) { m -> FIRST_TEN.getOrNull(m.groupValues[1].toInt() - 1) ?: m.value }

    private fun word(raw: String): String {
        ABBREVIATIONS[raw]?.let { return it }
        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            val pair = if (i + 1 < raw.length) PAIRS[raw.substring(i, i + 2)] else null
            when {
                pair != null -> { out.append(pair); i++ }
                c in ALPHABET -> out.append(c)
                else -> out.append(SINGLES[c] ?: SINGLES[RuleSpeech.foreignLetter(c)] ?: "")
            }
            i++
        }
        return out.toString()
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "кома", ::below1000) { n ->
        // "тисяча" is feminine and counts like every Ukrainian noun: одна тисяча, дві тисячі, п'ять тисяч.
        val word = when {
            n % 100 in 11..14 -> "тисяч"
            n % 10 == 1 -> "тисяча"
            n % 10 in 2..4 -> "тисячі"
            else -> "тисяч"
        }
        if (n == 1) listOf(word) else below1000(n).map { if (it == "один") "одна" else if (it == "два") "дві" else it } + word
    }

    private fun below1000(n: Int): List<String> = when {
        n < 20 -> listOf(SMALL[n])
        n < 100 -> listOf(TENS[n / 10]) + if (n % 10 == 0) emptyList() else listOf(SMALL[n % 10])
        else -> listOf(HUNDREDS[n / 100]) + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        val ORDINAL = Regex("""(?<![\d.,])(\d{1,2})-(?:й|ий|ій)(?!\p{L})""")
        val FIRST_TEN = "перший другий третій четвертий п'ятий шостий сьомий восьмий дев'ятий десятий".split(' ')
        const val ALPHABET = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя'"
        val SMALL = ("нуль один два три чотири п'ять шість сім вісім дев'ять десять одинадцять дванадцять тринадцять чотирнадцять п'ятнадцять " +
            "шістнадцять сімнадцять вісімнадцять дев'ятнадцять").split(' ')
        val TENS = "- - двадцять тридцять сорок п'ятдесят шістдесят сімдесят вісімдесят дев'яносто".split(' ')
        val HUNDREDS = "- сто двісті триста чотириста п'ятсот шістсот сімсот вісімсот дев'ятсот".split(' ')
        val ABBREVIATIONS = mapOf("вул" to "вулиця", "просп" to "проспект", "пл" to "площа", "буд" to "будинок", "км" to "кілометрів", "м" to "метрів", "хв" to "хвилин", "бул" to "бульвар", "пров" to "провулок")
        val LETTERS = mapOf('м' to "ем", 'н' to "ен", 'р' to "ер", 'т' to "те", 'е' to "е", 'б' to "бе", 'в' to "ве", 'г' to "ге", 'д' to "де", 'к' to "ка", 'п' to "пе", 'с' to "ес", 'a' to "а", 'e' to "е", 'm' to "ем", 'h' to "аш", 'b' to "бе")
        val PAIRS = mapOf("sh" to "ш", "ch" to "ч", "zh" to "ж", "kh" to "х", "ts" to "ц", "ya" to "я", "yu" to "ю", "ye" to "є", "yi" to "ї", "th" to "т", "ph" to "ф", "ck" to "к", "ee" to "і", "oo" to "у")
        val SINGLES = mapOf(
            'a' to "а", 'b' to "б", 'c' to "к", 'd' to "д", 'e' to "е", 'f' to "ф", 'g' to "г", 'h' to "г", 'i' to "і", 'j' to "дж", 'k' to "к",
            'l' to "л", 'm' to "м", 'n' to "н", 'o' to "о", 'p' to "п", 'q' to "к", 'r' to "р", 's' to "с", 't' to "т", 'u' to "у", 'v' to "в",
            'w' to "в", 'x' to "кс", 'y' to "й", 'z' to "з", 'ы' to "и", 'э' to "е", 'ё' to "йо", '’' to "'",
        )
    }
}
