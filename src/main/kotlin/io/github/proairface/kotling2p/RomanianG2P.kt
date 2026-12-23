package io.github.proairface.kotling2p

/**
 * Romanian text to the IPA a Piper voice expects, by rule. Romanian letters have steady sounds; what
 * takes rules is c and g before e and i, the gliding e, i, o and u beside another vowel ("seară",
 * "piață", "soare"), the last i that only softens the consonant before it ("pomi") and the stress,
 * which is never written: it follows from the word's ending, with a list for the exceptions.
 *
 * Written from the published rules of Romanian spelling. espeak-ng's output was used to compare
 * against, never copied from.
 */
class RomanianG2P {
    // The Romanian voice Mihai runs through a comma; at a colon it takes a breath (measured on twelve directions).
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] }.replace(", ", ": ")

    private fun prepare(text: String): String = text.replace('ş', 'ș').replace('ţ', 'ț').replace('Ş', 'Ș').replace('Ţ', 'Ț')
        .replace(BOULEVARD, "bulevardul ")
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1].lowercase()) + " " }
        .replace(ORDINAL) { m -> "a " + (ORDINALS.getOrNull(m.groupValues[1].toInt()) ?: m.groupValues[1]) }
        .replace(UNIT) { m ->
            val (digits, unit) = m.destructured
            val (one, many) = UNITS.getValue(unit)
            if (digits == "1") "un $one" else digits + of(digits) + many
        }
        .replace(WRITTEN_UNIT) { m -> m.groupValues[1] + of(m.groupValues[1]) + m.groupValues[2] }
        // "2 livrări" is "două livrări"; only the masculine nouns take "doi".
        .replace(ONE_TWO) { m -> if (m.groupValues[1] == "2") "două " else if (m.groupValues[2].last() in "ăe") "o " else "un " }
        // "Pentru a evita": the plain verb is stressed on its last vowel.
        .replace(INFINITIVE) { it.value + "'" }
        // Where a speaker takes a breath: after the turn, before the name of the road.
        .replace(BREATH) { m -> m.groupValues[1] + ", " + m.groupValues[2] }

    /** From twenty on a counted noun takes "de": "300 de metri", but "115 metri". */
    private fun of(digits: String): String {
        val n = digits.toIntOrNull() ?: return " "
        return if (n > 19 && (n % 100 == 0 || n % 100 > 19)) " de " else " "
    }

    private fun word(raw: String): String {
        val infinitive = raw.endsWith("'")
        val word = raw.replace("'", "").map { if (it in ACCENTED) it else RuleSpeech.foreignLetter(it) }.joinToString("")
            .filter { it in 'a'..'z' || it in ACCENTED }
        if (word.isEmpty()) return ""
        SOUNDS[word]?.let { return it }
        // Two vowels that are said apart: "căuta", "înainte", "traseul".
        val sounds = sounds(APART.replace(word) { it.value + SPLIT }, infinitive || word in FULL_I)
        val beats = sounds.indices.filter { sounds[it][0] in "aeiouəɨɔy" }
        if (beats.isEmpty() || word in UNSTRESSED) return sounds.joinToString("")
        val main = if (infinitive || word in FULL_I) beats.size - 1 else stressed(word, beats.size)
        val out = sounds.toMutableList()
        out[beats[main]] = "ˈ" + out[beats[main]]
        if (main >= 2) out[beats[0]] = "ˌ" + out[beats[0]]
        else if (beats.size - main > 2) out[beats[main + 2]] = "ˌ" + out[beats[main + 2]]
        return out.joinToString("")
    }

    /** One entry per sound; a diphthong is one entry that starts with its vowel. */
    private fun sounds(w: String, fullI: Boolean = false): List<String> {
        val out = ArrayList<String>()
        fun at(k: Int) = w.getOrElse(k) { ' ' }
        fun vowel(k: Int) = at(k) in VOWELS
        val end = w.lastIndex
        var i = 0
        while (i <= end) {
            val c = w[i]
            val next = at(i + 1)
            val before = at(i - 1)
            var used = 1
            when {
                c in "cg" && next == 'h' && at(i + 2) in "ei" -> { out += if (c == 'c') "k" else "ɡ"; used = 2 }
                c in "cg" && next in "ei" -> {
                    out += if (c == 'c') "tʃ" else "dʒ"
                    // "ciocan", "giuvaer": the i only shows how the c is said.
                    if (next == 'i' && at(i + 2) in "aou") used = 2
                    if (next == 'i' && i + 1 == end && w.take(i).any { it in VOWELS }) { out += "ʲ"; used = 2 }
                }
                c == SPLIT -> {}
                c in "cg" && next == c && at(i + 2) in "ei" -> out += if (c == 'c') "k" else "ɡ"
                c == 'x' -> if (i == 1 && at(0) == 'e' && vowel(2) && next !in "ei" || w.startsWith("exe") || w.startsWith("exi")) { out += "ɡ"; out += "z" } else { out += "k"; out += "s" }
                c == 'q' -> { out += "k"; if (next == 'u') used = 2 }
                c == 'r' -> out += if (vowel(i - 1) && vowel(i + 1) && !(next == 'i' && i + 1 == end)) "ɾ" else "r"
                c == 'n' && next == 'g' -> out += "ŋ"
                c !in VOWELS -> if (c != next) out += CONSONANTS[c] ?: c.toString()
                // The last i: soft after a consonant ("pomi"), a full vowel after a cluster with l or r ("metri").
                c == 'i' && i == end && i > 0 && !fullI && before !in VOWELS && w.take(i).any { it in VOWELS } ->
                    out += if (before in "lr" && at(i - 2) !in VOWELS + "lr") "i" else if (before in "rh") "ʲ" else "ʲʲ"
                c == 'i' && next == 'i' && at(i + 2) == 'i' -> { out += "i"; out += "j"; out += "i"; used = 3 }
                c == 'i' && next == 'i' -> { out += "iɪ"; used = 2 }
                c == 'i' && next == 'u' && i + 1 == end -> { out += "iʊ"; used = 2 }
                c == 'i' && vowel(i + 1) && !((i == end - 1 || i == end - 2 && next == 'e') && i > 0 && (HARD_IE.containsMatchIn(w) || w.take(i).none { it in VOWELS })) -> out += if (next == 'u' && i + 1 < end && i > 0 && before !in "sț") "i" else "j"
                c == 'o' && next == 'u' && at(i + 2) == 'ă' -> { out += "ou"; used = 2 }
                c == 'u' && next == 'i' && at(i + 2) == 't' -> out += "w"
                c == 'u' && next in "aăe" && i > 0 -> out += "w"
                c == 'e' && next == 'a' -> { out += "ea"; used = 2 }
                c == 'o' && next == 'a' -> { out += "ɔa"; used = 2 }
                next == 'i' && !vowel(i + 2) && c != 'i' && !(i + 2 <= end && at(i + 2) == 'n' && i + 3 > end) -> { out += (if (c == 'o') "oj" else if (c in "âî") "yɪ" else SAID.getValue(c) + "ɪ"); used = 2 }
                next == 'u' && !vowel(i + 2) && c in "aeoăâ" -> { out += SAID.getValue(c) + "ʊ"; used = 2 }
                c == 'e' && i == 0 && w in YOTED -> { out += "j"; out += "e" }
                else -> out += SAID.getValue(c)
            }
            i += used
        }
        return out
    }

    /** Which of the [n] vowels carries the stress. */
    private fun stressed(w: String, n: Int): Int {
        if (n == 1) return 0
        if (w in LAST) return n - 1
        if (w in EARLY && n > 2) return n - 3
        if (THIRD_VERB.containsMatchIn(w) && w !in SECOND_VERBS) return n - 2
        if (EARLY_END.containsMatchIn(w)) return maxOf(0, n - 3)
        if (HARD_IE.containsMatchIn(w) || LONG_PLURAL.containsMatchIn(w)) return n - 2
        if (w in FIRST || w.endsWith("sprezece")) return 0
        // The article and the case ending don't move the stress: "bulevard", "bulevardul", "bulevardului".
        for (e in ENDINGS) if (w.endsWith(e) && w != "vasile" && w != "ilie") {
            val stem = w.dropLast(e.length)
            val own = sounds(stem).count { it[0] in "aeiouəɨɔy" }
            if (own in 1 until n) return (if (own > 1 && (stem.endsWith("ic") && stem != "servic" || stem in EARLY_STEMS)) own - 2 else own - 1)
        }
        if (w.last() !in VOWELS || w.last() == 'i' && w[w.length - 2] !in VOWELS && !CLUSTER_I.containsMatchIn(w)) return if (w.endsWith("ic") && w != "nimic" || w.endsWith("bil") || w in EARLY_STEMS) maxOf(0, n - 2) else n - 1
        if (GLIDE_END.containsMatchIn(w)) return if (w.endsWith("iu") && w !in FULL_IU) n - 2 else n - 1
        if (n > 2 && (IC_VOWEL.containsMatchIn(w) && w !in PLAIN_IC || w.endsWith("ere") && !FULL_ERE.containsMatchIn(w))) return n - 3
        return n - 2
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "virgulă", ::below1000) {
        when { it == 1 -> listOf("o", "mie"); it == 2 -> listOf("două", "mii"); else -> below1000(it) + of("$it").trim().ifEmpty { "mii" }.let { d -> if (d == "de") listOf("de", "mii") else listOf(d) } }
    }

    private fun below1000(n: Int): List<String> = when {
        n < 20 -> listOf(ONES[n])
        n < 100 -> listOf(TENS[n / 10]) + if (n % 10 == 0) emptyList() else listOf("și", ONES[n % 10])
        else -> HUNDREDS[n / 100].split(' ') + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val VOWELS = "aeiouăâîy"
        const val ACCENTED = "ăâîșț"
        val SAID = mapOf('a' to "a", 'e' to "e", 'i' to "i", 'o' to "o", 'u' to "u", 'ă' to "ə", 'â' to "ɨ", 'î' to "ɨ", 'y' to "i")
        val CONSONANTS = mapOf('c' to "k", 'g' to "ɡ", 'j' to "ʒ", 'ș' to "ʃ", 'ț' to "ts", 'w' to "v")
        /** Said with a y in front, against the spelling. */
        val YOTED = "este ești ești el ea ei ele eu era eram erau".split(' ').toSet()
        val UNSTRESSED = "a de la pe în cu și o să se te al ale ai un din că ce prin spre".split(' ').toSet()
        val ENDINGS = "urilor urile uri ului ilor elor iei ile ele iile ul ii ia ie ei lor".split(' ').sortedByDescending(String::length)
        val EARLY_STEMS = "numer număr port oameni vineri mobil fabric punct centr metr sâmbăt margin linie unde depozit vehicul ultim folder singur sigur pericol obstacol ordin termin ștefan carol tudor profesor".split(' ').toSet()
        val EARLY = "pericole inimă elimină ordine ordinea".split(' ').toSet()
        val FIRST = "oameni oamenii vineri vinerea virgulă număr numărul numere numerele marți unde sâmbătă pagină pagina margine marginea inimă fabrică fabrica mobil totuși nimeni ultim ultima limită limita termină singură trebuie propriul propriu george".split(' ').toSet()
        val LAST = "apoi putea vedea avea acea lua cafea șosea aici atunci acum abia deja undeva cineva ceva altceva cumva vrea stea perdea orice".split(' ').toSet()
        val PLAIN_IC = "aplică ridică indică explică complică implică".split(' ').toSet()
        /** Verbs of the third group keep the stress on the stem: "mergeți", unlike "puteți". */
        val THIRD_VERB = Regex("(?:[^aeiou]|scri)eți$")
        val SECOND_VERBS = "vedeți puteți aveți vreți ședeți tăceți cădeți plăceți păreți dispăreți".split(' ').toSet()
        val EARLY_END = Regex("(?:[ai]bilă|[ai]bile|udine|udinea|ibuie)$")
        /** Verbs in a full, stressed i that the app also writes on their own. */
        val FULL_I = "folosi lipsi citi opri porni găsi primi".split(' ').toSet()
        val INFINITIVE = Regex("""(?<!\p{L})pentru a (?:o |le |îl |vă |se )?\p{L}+[aăi](?!\p{L})""")
        /** "Treceri" from "trecere", where most words in -eri are stressed at the end. */
        val LONG_PLURAL = Regex("(?:ec|id|eg)eri$")
        /** "Târziu", unlike "giratoriu", where the stress comes before the ending. */
        val FULL_IU = "târziu meniu auriu pustiu argintiu mijlociu".split(' ').toSet()
        const val SPLIT = '|'
        val APART = Regex("(?<=br)ă(?=il)|că(?=ut)|ca(?=ut$)|îna(?=in)|împre(?=un)|[ae](?=ul$|ului$)")
        /** The i of these endings is a vowel and carries the stress: "farmacie", "România". */
        val HARD_IE = Regex("(?:er|or|ac|af|og|om|ăr|ân|eg|on|az|ast|rt)i[ea]$|(?:ân|urg|og|af|ac)iei$|^ilie$")
        val IC_VOWEL = Regex("ic[ăae]$")
        val FULL_ERE = Regex("(?:i|ed|ut|ăc|ur|ăr|ăd|av)ere$")
        val CLUSTER_I = Regex("[^aeiouăâîlr][lr]i$")
        val GLIDE_END = Regex("(?:[aeoăâ][iu]|iu)$")
        val SOUNDS = mapOf("deh" to "dˈe", "peh" to "pˈe", "aici" to "aˈitʃʲ", "gps" to "dʒˌepeˈes", "wi" to "wˈaɪ", "fi" to "fˈaɪ", "sms" to "ˌesemˈes", "backup" to "bˈekap", "google" to "ɡˈuɡəl", "android" to "ˌandroˈid")
        val BOULEVARD = Regex("""(?<!\p{L})(?:B-dul|Bd\.|B-dul\.|Bld\.|Blvd\.?) ?""", RegexOption.IGNORE_CASE)
        val SHORT_FORMS = mapOf("str" to "strada", "șos" to "șoseaua", "nr" to "numărul", "sf" to "sfântul", "gen" to "general", "dr" to "doctor", "al" to "aleea", "cpt" to "căpitan", "col" to "colonel", "ing" to "inginer", "int" to "intrarea", "mr" to "maior", "prof" to "profesor", "min" to "minute")
        val SHORTENED = Regex("""(?<!\p{L})(str|șos|nr|sf|gen|dr|al|cpt|col|ing|int|mr|prof|min)\. ?(?=[\p{L}\d]|$)""", RegexOption.IGNORE_CASE)
        val ORDINAL = Regex("""(?<!\p{L})a (\d{1,2})-a(?!\p{L})""", RegexOption.IGNORE_CASE)
        val ORDINALS = "- prima doua treia patra cincea șasea șaptea opta noua zecea unsprezecea doisprezecea".split(' ')
        val UNITS = mapOf("km" to ("kilometru" to "kilometri"), "m" to ("metru" to "metri"), "km/h" to ("kilometru pe oră" to "kilometri pe oră"))
        val UNIT = Regex("""(?<![\d.,])(\d[\d.,]*) ?(km/h|km|m)(?![\p{L}/])""")
        val WRITTEN_UNIT = Regex("""(?<![\d.,])(\d+) (metri|kilometri|minute|livrări|opriri)(?!\p{L})""")
        val ONE_TWO = Regex("""(?<![\d.,])([12]) (?=(?!metri|kilometri|euro|lei|litri)(\p{Ll}{3,}))""")
        val BREATH = Regex("""(stânga|dreapta|înainte|nord|sud|est|vest|ieșire|ieșirea|metri|kilometri|giratoriu) (pe \p{L}|pentru|spre \p{L}|către|virează|virați|ia-o|ține|intră|și (?:ia|ține|continuă))""")
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "a", 'b' to "be", 'c' to "ce", 'd' to "deh", 'e' to "e", 'f' to "ef", 'g' to "ghe", 'h' to "haș", 'i' to "i", 'j' to "je", 'k' to "ca", 'l' to "el", 'm' to "em", 'n' to "en", 'o' to "o",
            'p' to "peh", 'q' to "chiu", 'r' to "er", 's' to "es", 't' to "te", 'u' to "u", 'v' to "ve", 'w' to "dublu", 'x' to "ics", 'y' to "igrec", 'z' to "zet",
        )
        val ONES = "zero unu doi trei patru cinci șase șapte opt nouă zece unsprezece doisprezece treisprezece paisprezece cincisprezece șaisprezece șaptesprezece optsprezece nouăsprezece".split(' ')
        val TENS = "- - douăzeci treizeci patruzeci cincizeci șaizeci șaptezeci optzeci nouăzeci".split(' ')
        val HUNDREDS = "-,o sută,două sute,trei sute,patru sute,cinci sute,șase sute,șapte sute,opt sute,nouă sute".split(',')
    }
}
