package io.github.proairface.kotling2p

/**
 * Greek text to the IPA a Piper voice expects, by rule. Greek writes its stress, so what is left is spelling:
 * several letters for one vowel (η, ι, υ, ει, οι are all i), αυ and ευ as av or af, κ, γ and χ said further
 * forward before e and i, an i that melts into the vowel after it ("χιλιόμετρα"), and small words whose
 * final ν changes the word after them ("τον κόμβο" as "ton gómvo").
 *
 * Written from the published rules of Greek spelling. espeak-ng's output was used to compare against,
 * never copied from.
 */
class GreekG2P {
    fun toEspeakIpa(text: String): String =
        link(RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] ?: LETTERS[LATIN_NAMES[it] ?: it] })

    private fun prepare(text: String): String = text
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1].lowercase()) + " " }
        .replace(NATIONAL_ROAD, "εθνική οδό ")
        // "2η έξοδο", and "2ηη" as Valhalla sometimes writes it.
        .replace(ORDINAL) { m -> ordinal(m.groupValues[1].toInt(), m.groupValues[2]) ?: m.value }
        .replace(UNIT) { m ->
            val (digits, unit) = m.destructured
            val name = if (unit[0] in "χk") "χιλιόμετρ" else "μέτρ"
            digits + " " + name + (if (digits == "1") "ο" else "α") + if (unit.endsWith("/h") || unit.endsWith("/ώρα")) " την ώρα" else ""
        }
        .replace(HALF) { m -> if (m.groupValues[1] == "1") "ενάμισι χιλιόμετρο" else "δυόμισι χιλιόμετρα" }
        .replace(FEMININE) { m -> (number(m.groupValues[1]).joinToString(" ") + " ").replace("ένα ", "μία ").replace("τρία ", "τρεις ").replace("τέσσερα ", "τέσσερις ") }
        // "Στη Κορίνθου" is "στην Κορίνθου": the ν stays before a vowel and before κ, π, τ, ξ and ψ.
        .replace(ARTICLE) { m -> m.groupValues[1] + "ν " }
        // Where a speaker takes a breath: after the turn, before the name of the road.
        .replace(BREATH) { m -> m.groupValues[1] + ", " + m.groupValues[2] }

    private fun word(raw: String): String {
        val w = raw.replace("'", "")
        SOUNDS[w]?.let { return it }
        val greek = w.map { LATIN[it] ?: it.toString() }.joinToString("").filter { it in 'α'..'ω' || it in ACCENTED || it in "ϊϋΐΰ" }
        if (greek.isEmpty()) return ""
        return stress(sounds(greek), greek in WEAK)
    }

    /** Each sound, a stressed vowel with [BEAT] before it. */
    private fun sounds(w: String): List<String> {
        val out = ArrayList<String>()
        fun at(k: Int) = w.getOrElse(k) { ' ' }
        var i = 0
        /** Whether the letters from [k] on sound like e or i. */
        fun front(k: Int) = at(k) in "εέηήιίυύϊΐϋΰ" || (at(k) == 'α' && at(k + 1) in "ιί") || (at(k) == 'ο' && at(k + 1) in "ιί")
        /** The unstressed i at [k], when a vowel follows that it melts into; its length in letters, or 0. */
        fun melts(k: Int): Int {
            val n = when { at(k) in "ιυ" -> 1; at(k) in "εο" && at(k + 1) == 'ι' -> 2; else -> return 0 }
            val next = at(k + n)
            if (next !in "αάεέοόωώ" && !(next == 'ο' && at(k + n + 1) in "υύ")) return 0
            if (at(k) == 'υ') return 0
            return if (n == 1 || next in "άέόώ" || at(k + n + 1) in "ύ" || w.startsWith("γεια")) n else 0
        }
        while (i < w.length) {
            val c = w[i]
            val next = at(i + 1)
            var used = 1
            when {
                c in "αε" && next in "υύ" -> {
                    out += (if (next == 'ύ') BEAT else "") + if (c == 'α') "a" else "e"
                    val after = at(i + 2)
                    // "Εύβοια": the v of ευ and the β after it are one.
                    if (after !in "βφ") out += if (after in "θκξπσςτχψ ") "f" else "v"
                    used = 2
                }
                c == 'ο' && next in "υύ" -> { out += (if (next == 'ύ') BEAT else "") + "u"; used = 2 }
                c == 'α' && next in "ιί" -> { out += (if (next == 'ί') BEAT else "") + "e"; used = 2 }
                c in "εου" && next in "ιί" -> { out += (if (next == 'ί') BEAT else "") + "i"; used = 2 }
                c in VOWELS -> out += VOWELS.getValue(c)
                c == 'μ' && next == 'π' -> { out += "b"; used = 2 }
                c == 'ν' && next == 'τ' -> { out += "d"; used = 2 }
                c == 'τ' && next == 'ζ' -> { out += "dz"; used = 2 }
                c == 'τ' && next == 'σ' -> { out += "ts"; used = 2 }
                c == 'γ' && next in "γκ" -> { if (i > 0) out += "ŋ"; out += "ɡ"; used = 2 }
                c == 'γ' && next in "χξ" -> out += "ŋ"
                c in "κγχλν" && melts(i + 1) > 0 -> { out += MELTED.getValue(c); used = 1 + melts(i + 1) }
                c in "κγχ" && front(i + 1) -> out += MELTED.getValue(c)
                c in "πφτθσβζρμ" && i > 0 && melts(i + 1) > 0 && c != 'ρ' || c == 'π' && melts(i + 1) > 0 -> {
                    out += CONSONANTS.getValue(c); out += if (c == 'μ') "ɲ" else if (c in "πφτθ") "ç" else "j"; used = 1 + melts(i + 1)
                }
                // "Παιδιά", but not "διάδρομος".
                c == 'δ' && i > 0 && melts(i + 1) > 0 && i + 1 + melts(i + 1) >= w.length - 2 && at(i + 1 + melts(i + 1)) in "άού" -> { out += "ð"; out += "j"; used = 1 + melts(i + 1) }
                c in "σς" -> if (next in "βγδμζ" || next == 'μ') out += "z" else out += "s"
                c == next && c in CONSONANTS -> {}
                else -> CONSONANTS[c]?.let { out += it }
            }
            i += used
        }
        return out
    }

    private fun stress(s: List<String>, weak: Boolean): String {
        val beats = s.indices.filter { s[it].last() in "aeiou" }
        val main = beats.indexOfFirst { s[it].startsWith(BEAT) }
        val out = s.map { it.removePrefix(BEAT) }.toMutableList()
        // A word of one syllable carries no written stress; the small ones have none to begin with.
        val strong = if (main >= 0) main else if (weak || beats.isEmpty()) return out.joinToString("") else beats.lastIndex
        out[beats[strong]] = "ˈ" + out[beats[strong]]
        for (k in beats.indices) if ((k < strong - 1 && k % 2 == 0) || (k > strong + 1 && k == strong + 2)) out[beats[k]] = "ˌ" + out[beats[k]]
        return out.joinToString("")
    }

    /** What the end of one word does to the start of the next, when no pause stands between them. */
    private fun link(ipa: String): String = ipa
        .replace(NASAL) { m -> m.groupValues[1] + NASALS.getValue(m.groupValues[2]) }
        .replace(VOICED) { "z " }

    private fun ordinal(n: Int, letters: String): String? {
        val said = when { n in 1..12 -> listOf(FIRSTS[n]); n in 13..19 -> listOf("δέκατ", FIRSTS[n - 10]); n % 10 == 0 -> listOf(TENTHS[n / 10]); else -> listOf(TENTHS[n / 10], FIRSTS[n % 10]) }
        val ending = when (letters.take(2)) { "ος" -> "ος"; "ου" -> "ου"; "ον" -> "ο"; else -> if (letters[0] == 'η') "η" else "ο" }
        return said.joinToString(" ") { it + ending }
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "κόμμα", ::below1000) { n ->
        if (n == 1) listOf("χίλια")
        else below1000(n).map { if (it.endsWith("κόσια")) it.dropLast(1) + "ες" else it }.let { w -> w.dropLast(1) + when (w.last()) { "ένα" -> "μία"; "τρία" -> "τρεις"; "τέσσερα" -> "τέσσερις"; else -> w.last() } } + "χιλιάδες"
    }

    private fun below1000(n: Int): List<String> = when {
        n < 13 -> listOf(ONES[n])
        n < 20 -> listOf("δεκα" + ONES[n - 10])
        n < 100 -> listOf(TENS[n / 10]) + if (n % 10 == 0) emptyList() else listOf(ONES[n % 10])
        n == 100 -> listOf("εκατό")
        else -> listOf(HUNDREDS[n / 100]) + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val BEAT = "\u0001"
        const val ACCENTED = "άέήίόύώ"
        val VOWELS = mapOf(
            'α' to "a", 'ε' to "e", 'η' to "i", 'ι' to "i", 'ο' to "o", 'υ' to "i", 'ω' to "o", 'ϊ' to "i", 'ϋ' to "i",
            'ά' to "${BEAT}a", 'έ' to "${BEAT}e", 'ή' to "${BEAT}i", 'ί' to "${BEAT}i", 'ό' to "${BEAT}o", 'ύ' to "${BEAT}i", 'ώ' to "${BEAT}o", 'ΐ' to "${BEAT}i", 'ΰ' to "${BEAT}i",
        )
        val CONSONANTS = mapOf(
            'β' to "v", 'γ' to "ɣ", 'δ' to "ð", 'ζ' to "z", 'θ' to "θ", 'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "ks", 'π' to "p", 'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'φ' to "f", 'χ' to "x", 'ψ' to "ps",
        )
        val MELTED = mapOf('κ' to "c", 'γ' to "j", 'χ' to "ç", 'λ' to "ʎ", 'ν' to "ɲ")
        val WEAK = "ο η το τον την τη του της τα οι τους των τις σε στο στη στην στον στα στους στις και κι να θα με ως αν δεν μην".split(' ').toSet()
        val SOUNDS = mapOf("gps" to "dzˌipiˈes")
        val NASAL = Regex("(?<![^ ])((?:s?t[oi]|ðe|mi)|a)n ([ptkc])(?![ç])")
        val NASALS = mapOf("p" to "m b", "t" to "n d", "k" to "ŋ ɡ", "c" to "ŋ ɟ")
        val VOICED = Regex("s (?=[vɣðzmnlrjʎɲbdɡ])")
        val ARTICLE = Regex("""(?<!\p{L})([Σσ]τη|[Ττ]η) (?=[ΑΕΗΙΟΥΩΆΈΉΊΌΎΏαεηιουωάέήίόύώΚΠΤΞΨκπτξψ]|[ΓγΜμ][κπ]|Ντ|ντ|\d*[02-9]?[1278]\d{0,2}\b)""")
        val BREATH = Regex("""(αριστερά|δεξιά|ευθεία|βόρεια|νότια|ανατολικά|δυτικά|έξοδο|κόμβο|μέτρα|χιλιόμετρα|χιλιόμετρο) (στην? \p{L}|στον? \p{L}|στην? \d|προς|για να|και \p{Ll}|συνεχίστε|στρίψτε|πάρτε|μπείτε|βγείτε|κρατηθείτε)""")
        val NATIONAL_ROAD = Regex("""(?<!\p{L})ΕΟ[ -]?(?=\d)""")
        val ORDINAL = Regex("""(?<![\d.,])([1-9]\d?)(ηη?|ος|ου|ον|ο)(?!\p{L})""")
        val UNIT = Regex("""(?<![\d.,])(\d[\d.,]*) ?(χλμ/ώρα|χλμ/h|km/h|χλμ|km|μ|m)\.?(?![\p{L}/])""")
        val HALF = Regex("""(?<![\d.,])([12])[.,]5 χιλιόμετρα""")
        val FEMININE = Regex("""(?<![\d.,])(\d{1,3}) (?=(?:στάσ|έξοδ|εξόδ|ώρ|παραδόσ|παράδοσ|διαδρομ)\p{L}*)""")
        val SHORT_FORMS = mapOf("λεωφ" to "λεωφόρος", "λ" to "λεωφόρος", "οδ" to "οδός", "πλ" to "πλατεία", "αγ" to "αγίου", "αρ" to "αριθμός", "ναυάρ" to "ναυάρχου", "στρ" to "στρατηγού", "δρ" to "δόκτωρ")
        val SHORTENED = Regex("""(?<!\p{L})(λεωφ|λ|οδ|πλ|αγ|αρ|ναυάρ|στρ|δρ)\. ?(?=[\p{L}\d])""", RegexOption.IGNORE_CASE)

        /** Street names in Latin letters, as the Greek letters nearest to them. */
        val LATIN = mapOf(
            'a' to "α", 'b' to "μπ", 'c' to "κ", 'd' to "ντ", 'e' to "ε", 'f' to "φ", 'g' to "γκ", 'h' to "χ", 'i' to "ι", 'j' to "τζ", 'k' to "κ", 'l' to "λ", 'm' to "μ", 'n' to "ν", 'o' to "ο", 'p' to "π", 'q' to "κ",
            'r' to "ρ", 's' to "σ", 't' to "τ", 'u' to "ου", 'v' to "β", 'w' to "ου", 'x' to "ξ", 'y' to "ι", 'z' to "ζ",
        )
        val LETTERS: Map<Char, String> = mapOf(
            'α' to "άλφα", 'β' to "βήτα", 'γ' to "γάμα", 'δ' to "δέλτα", 'ε' to "έψιλον", 'ζ' to "ζήτα", 'η' to "ήτα", 'θ' to "θήτα", 'ι' to "γιώτα", 'κ' to "κάπα", 'λ' to "λάμδα", 'μ' to "μι", 'ν' to "νι", 'ξ' to "ξι", 'ο' to "όμικρον",
            'π' to "πι", 'ρ' to "ρο", 'σ' to "σίγμα", 'τ' to "ταυ", 'υ' to "ύψιλον", 'φ' to "φι", 'χ' to "χι", 'ψ' to "ψι", 'ω' to "ωμέγα", 'c' to "σι", 'd' to "ντι", 'f' to "εφ", 'g' to "τζι", 'j' to "τζέι", 'l' to "ελ", 'q' to "κιου",
            'r' to "αρ", 's' to "ες", 'u' to "γιου", 'v' to "βι", 'w' to "ντάμπλγιου", 'y' to "γουάι",
        )
        val LATIN_NAMES = mapOf('a' to 'α', 'b' to 'β', 'e' to 'ε', 'h' to 'η', 'i' to 'ι', 'k' to 'κ', 'm' to 'μ', 'n' to 'ν', 'o' to 'ο', 'p' to 'π', 't' to 'τ', 'x' to 'χ', 'z' to 'ζ')
        val FIRSTS = "- πρώτ δεύτερ τρίτ τέταρτ πέμπτ έκτ έβδομ όγδο ένατ δέκατ ενδέκατ δωδέκατ".split(' ')
        val TENTHS = "- δέκατ εικοστ τριακοστ τεσσαρακοστ πεντηκοστ εξηκοστ εβδομηκοστ ογδοηκοστ ενενηκοστ".split(' ')
        val ONES = "μηδέν ένα δύο τρία τέσσερα πέντε έξι επτά οκτώ εννέα δέκα έντεκα δώδεκα".split(' ')
        val TENS = "- - είκοσι τριάντα σαράντα πενήντα εξήντα εβδομήντα ογδόντα ενενήντα".split(' ')
        val HUNDREDS = "- εκατόν διακόσια τριακόσια τετρακόσια πεντακόσια εξακόσια επτακόσια οκτακόσια εννιακόσια".split(' ')
    }
}
