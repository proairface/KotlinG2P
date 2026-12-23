package io.github.proairface.kotling2p

/**
 * Czech text to the IPA a Piper voice expects, by rule. Czech is written nearly as it is said: every
 * letter has one sound, the stress is on the first syllable, and what the spelling leaves out is that
 * neighbouring consonants agree on being voiced or not ("vpravo" starts with an f) and that r and l can
 * carry a syllable ("Brno").
 *
 * Written from the published rules of Czech spelling. espeak-ng's output was used to compare against,
 * never copied from.
 */
class CzechG2P {
    // The Czech voice Jirka takes a breath at a colon more often than at a comma (measured on twelve directions).
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] }.replace(", ", ": ")

    private fun prepare(text: String): String = text
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1].lowercase()) + " " }
        .replace(ORDINAL) { m ->
            val n = m.groupValues[1].toInt()
            val said = listOfNotNull(if (n >= 20) TENTHS[n / 10] else null, if (n < 20) FIRSTS[n] else if (n % 10 > 0) FIRSTS[n % 10] else null).joinToString(" ")
            // "Na 2. výjezdu", "2. ulice": the ending follows the word after it.
            when {
                LOCATIVE.containsMatchIn(m.groupValues[2]) -> said.split(' ').joinToString(" ") { if (it.endsWith("ý")) it.dropLast(1) + "ém" else it + "m" }
                FEMININE.containsMatchIn(m.groupValues[2]) -> said.replace("ý", "á")
                else -> said
            } + " " + m.groupValues[2]
        }
        .replace(UNIT) { m ->
            val (digits, unit) = m.destructured
            val (one, few, many) = UNITS.getValue(unit)
            digits + " " + when { ',' in digits || '.' in digits -> few.dropLast(1) + "u"; digits == "1" -> one; digits in listOf("2", "3", "4") -> few; else -> many }
        }
        .replace(ONE_TWO) { m -> (if (m.groupValues[1] == "1") "jedna " else "dvě ") }
        // Where a speaker takes a breath: after the turn, before the name of the road.
        .replace(BREATH) { m -> m.groupValues[1] + ", " + m.groupValues[2] }
        .replace(PREPOSITION) { m -> m.groupValues[1] + "'" }

    private fun word(raw: String): String {
        // "Na Brno", "v Brně": the preposition and its word are one word, stressed on the preposition.
        val cut = raw.indexOf('\'')
        val head = if (cut > 0) raw.substring(0, cut) else ""
        val word = raw.substring(cut + 1).replace("'", "").map { if (it in ACCENTED) it else RuleSpeech.foreignLetter(it) }.joinToString("")
            .filter { it in 'a'..'z' || it in ACCENTED }
        if (word.isEmpty()) return ""
        if (head.isEmpty()) SOUNDS[word]?.let { return it }
        val sounds = agree((sounds(head) + sounds(RESPELLED[word] ?: word)).toMutableList())
        return stress(sounds, word !in UNSTRESSED)
    }

    private fun sounds(w: String): MutableList<String> {
        val out = ArrayList<String>()
        fun at(k: Int) = w.getOrElse(k) { ' ' }
        val hard = LOAN.containsMatchIn(w)
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val next = at(i + 1)
            var used = 1
            when {
                c == 'c' && next == 'h' -> { out += "x"; used = 2 }
                c in "dtn" && (next in "ěí" || next == 'i' && !hard) -> out += SOFT.getValue(c)
                c == 'i' && next in "ieoau" && i > 0 -> { out += "i"; if (next in "ie") out += "j" }
                c in "bpvf" && next == 'ě' -> { out += c.toString(); out += "j" }
                c == 'm' && next == 'ě' -> { out += "m"; out += "ɲ" }
                c == 'o' && next == 'u' -> { out += "oʊ"; used = 2 }
                c == 'a' && next == 'u' -> { out += "aʊ"; used = 2 }
                c == 'e' && next == 'u' -> { out += "eʊ"; used = 2 }
                c == 'e' && next == 'j' && at(i + 2) !in VOWELS -> { out += "eɪ"; used = 2 }
                c == 'q' -> { out += "k"; out += "v"; if (next == 'u') used = 2 }
                c == 'x' -> if (i <= 1 && next in VOWELS && at(0) == 'e' && w != "exit") { out += "ɡ"; out += "z" } else { out += "k"; out += "s" }
                c == 'n' && next in "kgq" -> out += "ŋ"
                c in "rl" && at(i - 1) !in VOWELS + "rl" && next !in VOWELS && i > 0 && !(next == 'j') -> out += c + SYLLABIC
                c == next && c !in VOWELS -> {}
                else -> out += LETTER_SOUNDS[c] ?: c.toString()
            }
            i += used
        }
        return out
    }

    /** Voiced and voiceless: a cluster follows its last consonant, and a word ends voiceless. */
    private fun agree(s: MutableList<String>): List<String> {
        for (i in s.indices.reversed()) {
            val next = s.getOrNull(i + 1)
            when {
                next == null -> if (s[i] != "v" && s[i] != "r̝") TO_VOICELESS[s[i]]?.let { s[i] = it }
                next in VOICELESS -> TO_VOICELESS[s[i]]?.let { s[i] = it }
                next in TO_VOICELESS && next != "v" && next != "h" && next != "r̝" -> if (s[i] != "k") TO_VOICED[s[i]]?.let { s[i] = it }
            }
        }
        // Ř gives in to the consonant before it as well: "tři".
        for (i in 1 until s.size) if (s[i] == "r̝" && s[i - 1] in VOICELESS) s[i] = "r̝̊"
        return s
    }

    private fun stress(s: List<String>, stressed: Boolean): String {
        val beats = s.indices.filter { s[it][0] in "aeiou" || s[it].endsWith(SYLLABIC) }
        val out = s.toMutableList()
        if (stressed && beats.isNotEmpty()) {
            out[beats[0]] = "ˈ" + out[beats[0]]
            // A long word gets a lighter beat on its third syllable.
            if (beats.size >= 4) out[beats[2]] = "ˌ" + out[beats[2]]
        }
        return out.joinToString("")
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, if (digits.takeWhile(Char::isDigit) == "1") "celá" else if (digits.takeWhile(Char::isDigit) in listOf("2", "3", "4")) "celé" else "celých", ::below1000) {
        when { it == 1 -> listOf("tisíc"); it in 2..4 -> below1000(it) + "tisíce"; else -> below1000(it) + "tisíc" }
    }

    private fun below1000(n: Int): List<String> = when {
        n < 20 -> listOf(ONES[n])
        n < 100 -> listOf(TENS[n / 10]) + if (n % 10 == 0) emptyList() else listOf(ONES[n % 10])
        else -> HUNDREDS[n / 100].split(' ') + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val SYLLABIC = "\u0329"
        const val VOWELS = "aeiouyáéíóúůýě"
        const val ACCENTED = "áčďéěíňóřšťúůýž"
        val SOFT = mapOf('d' to "ɟ", 't' to "c", 'n' to "ɲ")
        val LETTER_SOUNDS = mapOf(
            'á' to "aː", 'é' to "eː", 'ě' to "e", 'í' to "iː", 'ý' to "iː", 'ó' to "oː", 'ú' to "uː", 'ů' to "uː", 'y' to "i", 'c' to "ts", 'č' to "tʃ", 'š' to "ʃ", 'ž' to "ʒ",
            'ř' to "r̝", 'ď' to "ɟ", 'ť' to "c", 'ň' to "ɲ", 'g' to "ɡ", 'w' to "v",
        )
        val TO_VOICELESS = mapOf("b" to "p", "d" to "t", "ɟ" to "c", "ɡ" to "k", "z" to "s", "ʒ" to "ʃ", "v" to "f", "h" to "x", "r̝" to "r̝̊")
        val TO_VOICED = mapOf("p" to "b", "t" to "d", "c" to "ɟ", "k" to "ɡ", "s" to "z", "ʃ" to "ʒ", "f" to "v")
        val VOICELESS = setOf("p", "t", "c", "k", "s", "ʃ", "f", "x", "ts", "tʃ", "r̝̊")
        /** Borrowed words, where d, t and n stay hard before i. */
        val LOAN = Regex("optim|aktiv|navig|unive|statist|techni|diesel|diagn|kritic|politi|auti|plastic|titul|martin|benzin|motiv|kantin|dispe|disp|medi|radi|studi|audi|stadi|androi|digit|ident|limit|multi|anti|artik|partiz|certif|notif|lati|tip|tick|admin|masar|tyrš|minut|kontin|lenin|palack|poziti|konti|monit|unit|defin|finiš|termin|milion|union|region|nivel|nikol")
        val UNSTRESSED = "a i se si je by že".split(' ').toSet()
        val SOUNDS = mapOf("v" to "v", "z" to "z", "s" to "s", "k" to "k", "gps" to "ɡˈeːpeːˈes", "wi" to "vˈi", "fi" to "fˈi", "sms" to "ˈesemˈes", "shopping" to "ʃˈopiŋk")
        val RESPELLED = mapOf("dceřin" to "ceřin", "srdce" to "srce", "washingtonova" to "vošinktnova", "george" to "džordž", "jeanne" to "žán", "wilsonova" to "vilsnova")
val PREPOSITION = Regex("""(?<![\p{L}\d'-])([kszvKSZV]|[Nn]a|[Dd]o|[Zz]a|[Pp]o|[Oo]d|[Zz]e|[Vv]e|[Kk]e|[Pp]ro) (?=\p{L}{3,})""")
        val BREATH = Regex("""(vlevo|vpravo|rovně|východ|západ|sever|jih|výjezdu|výjezd|objezdu|metrů|kilometrů|kilometry) (na \p{L}|po \p{L}|směrem|použijte|sjeďte|odbočte|držte|do \p{Lu}|z kruhového)""")
        val LOCATIVE = Regex("^(?:výjezdu|sjezdu|ulici|kruhovém|patře|odbočce)")
        val FEMININE = Regex("^(?:ulice|odbočka|zastávka|zásilka|brigády|pětiletky)")
        val ORDINAL = Regex("""(?<![\d.,])([1-9]\d?)\. (\p{Ll}+)""")
        val ONE_TWO = Regex("""(?<![\d.,])([12]) (?=(?:zásilk|zastávk|minut|hodin|ulic|zastáv|tun|zásil)\p{L}*)""")
        val UNITS = mapOf("km" to Triple("kilometr", "kilometry", "kilometrů"), "m" to Triple("metr", "metry", "metrů"), "km/h" to Triple("kilometr za hodinu", "kilometry za hodinu", "kilometrů za hodinu"))
        val UNIT = Regex("""(?<!\d)(\d[\d.,]*) ?(km/h|km|m)(?![\p{L}/])""")
        val SHORT_FORMS = mapOf("nám" to "náměstí", "ul" to "ulice", "tř" to "třída", "sv" to "svatého", "dr" to "doktora", "gen" to "generála", "č" to "číslo", "nábř" to "nábřeží", "kpt" to "kapitána", "arm" to "armády", "mil" to "milady", "stř" to "střední")
        val SHORTENED = Regex("""\b(nám|ul|tř|sv|dr|gen|č|nábř|kpt|arm|mil|stř)\. ?(?=[\p{L}\d]|$)""", RegexOption.IGNORE_CASE)
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "á", 'b' to "bé", 'c' to "cé", 'd' to "dé", 'e' to "é", 'f' to "ef", 'g' to "gé", 'h' to "há", 'i' to "í", 'j' to "jé", 'k' to "ká", 'l' to "el", 'm' to "em", 'n' to "en", 'o' to "ó",
            'p' to "pé", 'q' to "kvé", 'r' to "er", 's' to "es", 't' to "té", 'u' to "ú", 'v' to "vé", 'w' to "dvojité", 'x' to "iks", 'y' to "ypsilon", 'z' to "zet",
        )
        val FIRSTS = "- první druhý třetí čtvrtý pátý šestý sedmý osmý devátý desátý jedenáctý dvanáctý třináctý čtrnáctý patnáctý šestnáctý sedmnáctý osmnáctý devatenáctý".split(' ')
        val TENTHS = "- - dvacátý třicátý čtyřicátý padesátý šedesátý sedmdesátý osmdesátý devadesátý".split(' ')
        val ONES = "nula jedna dva tři čtyři pět šest sedm osm devět deset jedenáct dvanáct třináct čtrnáct patnáct šestnáct sedmnáct osmnáct devatenáct".split(' ')
        val TENS = "- - dvacet třicet čtyřicet padesát šedesát sedmdesát osmdesát devadesát".split(' ')
        val HUNDREDS = "-,sto,dvě stě,tři sta,čtyři sta,pět set,šest set,sedm set,osm set,devět set".split(',')
    }
}
