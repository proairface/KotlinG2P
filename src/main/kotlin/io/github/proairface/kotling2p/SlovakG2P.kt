package io.github.proairface.kotling2p

/**
 * Slovak text to the IPA a Piper voice expects, by rule. Slovak is written nearly as it is said, with the
 * stress on the first syllable. What the spelling leaves out: d, t and n are soft before e and i (but not in
 * the endings of adjectives, nor in borrowed words), neighbouring consonants agree on being voiced or not,
 * v closing a syllable becomes a w ("pravda"), and r and l can carry a syllable ("Trnava").
 *
 * Written from the published rules of Slovak spelling. espeak-ng's output was used to compare against,
 * never copied from.
 */
class SlovakG2P {
    fun toEspeakIpa(text: String): String = RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] }

    private fun prepare(text: String): String = text
        // "O 300 metrov": a word here, not the letter of a road.
        .replace(CAPITAL) { it.value.lowercase() }
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1].lowercase()) + " " }
        .replace(ORDINAL) { m ->
            val n = m.groupValues[1].toInt()
            val said = listOfNotNull(if (n >= 20) TENTHS[n / 10] else null, if (n < 20) FIRSTS[n] else if (n % 10 > 0) FIRSTS[n % 10] else null)
            val next = m.groupValues[2]
            // "1. výjazdom", "na 2. výjazde", "2. ulica": the ending follows the word after it.
            val ending = when {
                next.endsWith("om") -> "m"
                next.endsWith("de") || next.endsWith("te") -> null
                next.endsWith("a") && !next.startsWith("výjazd") -> "á"
                next.endsWith("u") && !next.startsWith("výjazd") -> "ú"
                else -> ""
            }
            said.joinToString(" ") { w ->
                when (ending) {
                    "" -> w
                    "m" -> w + "m"
                    null -> w.dropLast(1).replace(Regex("tret$"), "treť") + "om"
                    // The rule of rhythm: no long ending after a long syllable ("piata").
                    else -> w.dropLast(1) + if (w.last() in "yi") SHORT.getValue(ending) else ending
                }
            } + " " + next
        }
        .replace(UNIT) { m ->
            val (digits, unit) = m.destructured
            val (one, few, many, part) = UNITS.getValue(if (unit.startsWith("k")) "k" else "m")
            when {
                digits.endsWith(".5") || digits.endsWith(",5") -> digits.dropLast(2) + " a pol " + part
                ',' in digits || '.' in digits && digits.substringAfterLast('.').length < 3 -> "$digits $part"
                digits == "1" -> "$digits $one"
                digits in FEW -> "$digits $few"
                else -> "$digits $many"
            } + if (unit.endsWith("/h")) " za hodinu" else ""
        }
        .replace(FEMININE) { m -> (if (m.groupValues[1] == "1") "jedna " else "dve ") }
        // Where a speaker takes a breath: after the turn, before the name of the road.
        .replace(BREATH) { m -> m.groupValues[1] + ", " + m.groupValues[2] }
        .replace(PREPOSITION) { m -> m.groupValues[1] + "'" }

    private fun word(raw: String): String {
        // "Na Hlavnej", "v Trnave": the preposition and its word are one word, stressed on the preposition.
        val cut = raw.indexOf('\'')
        val head = if (cut > 0) raw.substring(0, cut) else ""
        val word = raw.substring(cut + 1).replace("'", "").map { if (it in ACCENTED) it else RuleSpeech.foreignLetter(it) }.joinToString("")
            .filter { it in 'a'..'z' || it in ACCENTED }
        if (word.isEmpty()) return ""
        if (head.isEmpty()) SOUNDS[word]?.let { return it }
        return stress(agree((sounds(head) + sounds(word)).toMutableList(), head.length), word !in UNSTRESSED)
    }

    private fun sounds(w: String): List<String> {
        val out = ArrayList<String>()
        fun at(k: Int) = w.getOrElse(k) { ' ' }
        val hard = w in HARD_WORDS || LOAN.containsMatchIn(w)
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val next = at(i + 1)
            var used = 1
            when {
                c == 'c' && next == 'h' -> { out += "x"; used = 2 }
                c == 'd' && next == 'z' && !w.startsWith("od") && !w.startsWith("nad") && !w.startsWith("pred") -> { out += "dz"; used = 2 }
                c == 'd' && next == 'ž' -> { out += "dʒ"; used = 2 }
                // "Hlavnej", "peknej": the adjective's ending keeps its n hard.
                c in "dtn" && next in "eií" && !hard && !(w.endsWith("ej") && i == w.length - 3 && w !in SOFT_EJ) && !(next == 'í' && i == w.length - 2) -> out += SOFT.getValue(c)
                c == 'i' && next in "aeu" && !hard -> { out += "i" + next; used = 2 }
                c == 'x' -> { out += "k"; out += "s" }
                c == 'q' -> { out += "k"; out += "v"; if (next == 'u') used = 2 }
                c == 'n' && next in "kg" -> out += "ŋ"
                c == 'v' && i > 0 && at(i - 1) in VOWELS && next !in VOWELS && next !in "rlľn" -> out += "w"
                c in "rl" && i > 0 && at(i - 1) !in VOWELS && next !in VOWELS -> out += c + SYLLABIC
                c == next && c !in VOWELS -> {}
                else -> out += LETTER_SOUNDS[c] ?: c.toString()
            }
            i += used
        }
        return out
    }

    /** Voiced and voiceless: a cluster follows its last consonant, and a word ends voiceless. */
    private fun agree(s: MutableList<String>, head: Int): List<String> {
        for (i in s.indices.reversed()) {
            val next = s.getOrNull(i + 1)
            when {
                next == null -> TO_VOICELESS[s[i]]?.let { if (s[i] != "v") s[i] = it }
                next in VOICELESS -> TO_VOICELESS[s[i]]?.let { s[i] = it }
                next in TO_VOICELESS && next != "v" -> TO_VOICED[s[i]]?.let { s[i] = it }
                // "S nami", "k autu": a preposition of one letter takes the voice of what follows, vowels included.
                head == 1 && i == 0 -> TO_VOICED[s[i]]?.let { s[i] = it }
            }
        }
        return s
    }

    private fun stress(s: List<String>, stressed: Boolean): String {
        val beats = s.indices.filter { s[it][0] in "aeiou" || SYLLABIC in s[it] }
        val out = s.toMutableList()
        fun mark(i: Int, m: String) { out[i] = if (out[i] in GLIDES) out[i].take(1) + m + out[i].drop(1) else m + out[i] }
        if (stressed && beats.isNotEmpty()) {
            mark(beats[0], "ˈ")
            // A long word gets a lighter beat on its third syllable.
            if (beats.size >= 4) mark(beats[2], "ˌ")
        }
        return out.joinToString("")
    }

    private fun number(digits: String): List<String> {
        val whole = digits.takeWhile(Char::isDigit)
        return RuleSpeech.spell(digits, if (whole == "1") "celá" else if (whole in FEW) "celé" else "celých", ::below1000) {
            if (it == 1) listOf("tisíc") else listOf(below1000(it).joinToString("") + "tisíc")
        }
    }

    private fun below1000(n: Int): List<String> = when {
        n < 20 -> listOf(ONES[n])
        n < 100 -> listOf(TENS[n / 10] + if (n % 10 == 0) "" else ONES[n % 10])
        else -> listOf(HUNDREDS[n / 100]) + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private data class Unit4(val one: String, val few: String, val many: String, val part: String)

    private companion object {
        const val SYLLABIC = "\u0329"
        const val VOWELS = "aeiouyáéíóúýäô"
        const val ACCENTED = "áäčďéíĺľňóôŕšťúýž"
        val GLIDES = setOf("ia", "ie", "iu")
        val SHORT = mapOf("á" to "a", "ú" to "u")
        val FEW = listOf("2", "3", "4")
        val SOFT = mapOf('d' to "dʲ", 't' to "tʲ", 'n' to "ɲ")
        val LETTER_SOUNDS = mapOf(
            'á' to "aː", 'ä' to "e", 'é' to "eː", 'í' to "iː", 'ý' to "iː", 'ó' to "oː", 'ô' to "uo", 'ú' to "uː", 'y' to "i", 'c' to "ts", 'č' to "tʃ", 'š' to "ʃ", 'ž' to "ʒ",
            'ď' to "dʲ", 'ť' to "tʲ", 'ň' to "ɲ", 'ľ' to "ʎ", 'ĺ' to "l${SYLLABIC}ː", 'ŕ' to "r${SYLLABIC}ː", 'g' to "ɡ", 'w' to "v",
        )
        val TO_VOICELESS = mapOf("b" to "p", "d" to "t", "dʲ" to "tʲ", "ɡ" to "k", "z" to "s", "ʒ" to "ʃ", "v" to "f", "h" to "x", "dz" to "ts", "dʒ" to "tʃ")
        val TO_VOICED = mapOf("p" to "b", "t" to "d", "tʲ" to "dʲ", "k" to "ɡ", "s" to "z", "ʃ" to "ʒ", "f" to "v", "ts" to "dz", "tʃ" to "dʒ")
        val VOICELESS = setOf("p", "t", "tʲ", "k", "s", "ʃ", "f", "x", "ts", "tʃ")

        /** Everyday words that keep d, t and n hard before e or i. */
        val HARD_WORDS = "jeden jedenásť ten tento tejto tej teda teraz vtedy hotel hoteli hotela tieto tie jedenástym jedenásty jednej onen hneď žiaden".split(' ').toSet() - "hneď"
        val SOFT_EJ = setOf("dnešnej")

        /** Borrowed words and names, where d, t and n stay hard and "ia" is two sounds. */
        val LOAN = Regex("jeden|meter|enter|partiz|telef|inter|centr|optim|aktiv|navig|univer|statist|techni|tehel|diesel|diagn|politi|auti|plastic|titul|martin|benzin|motiv|dispe|medi|radi|studi|audi|stadi|ident|limit|multi|anti|certif|kontin|lenin|monit|defin|termin|milión|región|matern|modern|extern|intern|teát|tesl|tenis|test|text|tepl.?k|napervil|student|študent|prezident|cintor|interiér|materiál|garanc|minist|industr|denis|edison|einstein|alexandr|genera")
        val UNSTRESSED = "a i o sa si je by že ste sme som".split(' ').toSet()
        val SOUNDS = mapOf("v" to "v", "z" to "z", "s" to "s", "k" to "k", "gps" to "ɡˈeːpeːˈes", "sms" to "ˈesemˈes")
        val PREPOSITION = Regex("""(?<![\p{L}\d'-])([kszvKSZV]|[Nn]a|[Dd]o|[Zz]a|[Pp]o|[Oo]d|[Zz]o|[Vv]o|[Kk]u|[Pp]ri) (?=\p{L}{3,})""")
        val CAPITAL = Regex("""(?<![\p{L}\d])[OVK] (?=\d)""")
        val BREATH = Regex("""(vľavo|vpravo|rovno|východ|západ|sever|juh|výjazde|výjazdom|výjazd|objazde|objazdu|objazd|metrov|metra|metre|kilometrov|kilometre|kilometra) (na \p{L}|na \d|po \p{L}|k \d|smerom|smer|použite|zíďte|odbočte|držte|do \p{Lu}|a vyjdite|a potom)""")
        val ORDINAL = Regex("""(?<![\d.,])([1-9]\d?)\. (\p{Ll}+)""")
        val FEMININE = Regex("""(?<![\d.,])([12]) (?=(?:zásielk|zastávk|minút|hodin|ulic|ton)\p{L}*)""")
        val UNITS = mapOf("k" to Unit4("kilometer", "kilometre", "kilometrov", "kilometra"), "m" to Unit4("meter", "metre", "metrov", "metra"))

        /** Also "3 kilometrov", as Valhalla writes it. */
        val UNIT = Regex("""(?<![\d.,])(\d[\d.,]*) ?(km/h|kilometrov|kilometra|kilometre|metrov|metre|km|m)(?![\p{L}/])""")
        val SHORT_FORMS = mapOf("nám" to "námestie", "ul" to "ulica", "tr" to "trieda", "sv" to "svätého", "dr" to "doktora", "gen" to "generála", "č" to "číslo", "nábr" to "nábrežie", "kpt" to "kapitána", "arm" to "armády")
        val SHORTENED = Regex("""(?<!\p{L})(nám|ul|tr|sv|dr|gen|č|nábr|kpt|arm)\. ?(?=[\p{L}\d]|$)""", RegexOption.IGNORE_CASE)
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "á", 'b' to "bé", 'c' to "cé", 'd' to "dé", 'e' to "é", 'f' to "ef", 'g' to "gé", 'h' to "há", 'i' to "í", 'j' to "jé", 'k' to "ká", 'l' to "el", 'm' to "em", 'n' to "en", 'o' to "ó",
            'p' to "pé", 'q' to "kvé", 'r' to "er", 's' to "es", 't' to "té", 'u' to "ú", 'v' to "vé", 'w' to "dvojité", 'x' to "iks", 'y' to "ypsilon", 'z' to "zet",
        )
        val FIRSTS = "- prvý druhý tretí štvrtý piaty šiesty siedmy ôsmy deviaty desiaty jedenásty dvanásty trinásty štrnásty pätnásty šestnásty sedemnásty osemnásty devätnásty".split(' ')
        val TENTHS = "- - dvadsiaty tridsiaty štyridsiaty päťdesiaty šesťdesiaty sedemdesiaty osemdesiaty deväťdesiaty".split(' ')
        val ONES = "nula jeden dva tri štyri päť šesť sedem osem deväť desať jedenásť dvanásť trinásť štrnásť pätnásť šestnásť sedemnásť osemnásť devätnásť".split(' ')
        val TENS = "- - dvadsať tridsať štyridsať päťdesiat šesťdesiat sedemdesiat osemdesiat deväťdesiat".split(' ')
        val HUNDREDS = "- sto dvesto tristo štyristo päťsto šesťsto sedemsto osemsto deväťsto".split(' ')
    }
}
