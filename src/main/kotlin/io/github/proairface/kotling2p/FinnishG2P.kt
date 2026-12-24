package io.github.proairface.kotling2p

/**
 * Finnish text to the IPA a Piper voice expects, by rule. Finnish writes one letter per sound and two for a
 * long one, with the stress on the first syllable. What the spelling leaves out: every part of a compound has
 * its own beat ("Mannerheimin|tie"), n gives in to the consonant after it, also in the next word, and some words
 * make the next one start longer ("kadulle" + "Koivutie"). Digits need the case of the word they count.
 *
 * Written from the published rules of Finnish. espeak-ng's output was used to compare against, never copied from.
 */
class FinnishG2P {
    fun toEspeakIpa(text: String): String =
        join(RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] })

    private fun prepare(text: String): String = text
        .replace(HIDDEN, "")
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1].lowercase()) + " " }
        .replace(ORDINAL) { m ->
            val genitive = m.groupValues[2].endsWith("n") && !m.groupValues[2].endsWith("nen")
            ordinal(m.groupValues[1].toInt(), genitive) + " " + m.groupValues[2]
        }
        .replace(UNIT) { m ->
            val (digits, unit) = m.destructured
            val name = if (unit.startsWith("k")) "kilometri" else "metri"
            digits + " " + name + (if (digits == "1") "" else "ä") + if (unit.endsWith("/h")) " tunnissa" else ""
        }
        // "300 metrin päästä": the number stands in the genitive with its word.
        .replace(GENITIVE) { m -> genitive(m.groupValues[1]) + " " + m.groupValues[2] }
        .replace(HALF) { m -> (if (m.groupValues[1] == "1") "puolitoista" else number(m.groupValues[1]).joinToString(" ") + " ja puoli") + " " }
        // Where a speaker takes a breath: after the turn, before the name of the road.
        .replace(BREATH) { m -> m.groupValues[1] + ", " + m.groupValues[2] }

    private fun word(raw: String): String {
        val word = raw.map { if (it in "äöåšž") it else RuleSpeech.foreignLetter(it) }.joinToString("").filter { it in 'a'..'z' || it in "äöåšž" || it == PART }.trim(PART)
        if (word.isEmpty()) return ""
        SOUNDS[word]?.let { return it }
        return parts(word).mapIndexed { i, p -> part(p, if (i == 0) "ˈ" else "ˌ") }.joinToString("").let { out ->
            // n gives in to the next part's first consonant as well: "Mannerheiminpolku".
            NASAL.replace(out) { m -> (if (m.groupValues[2][0] in "pbm") "m" else "ŋ") + m.groupValues[1] + m.groupValues[2] }
        }.let { HELD.replace(it, "$1ː") } + if (doublesNext(word)) DOUBLES else ""
        // A doubled stop is held; the other doubled consonants are written twice.
    }

    /** A compound's parts: where [number] marked them, or before the word a street or place name ends in. */
    private fun parts(word: String): List<String> {
        if (PART in word) return word.split(PART).filter { it.isNotEmpty() }
        if (word in WHOLE) return listOf(word)
        val head = HEADS.firstOrNull { word.endsWith(it) && word.length - it.length >= 3 && word.dropLast(it.length).any { c -> c in VOWELS } } ?: return listOf(word)
        val first = word.dropLast(head.length)
        // "Vaasantie" is Vaasan + tie; "politie" would leave a stump no Finnish word ends in.
        return if (first.last() in VOWELS + "nlrst") parts(first) + head else listOf(word)
    }

    private fun part(w: String, mark: String): String {
        val syllables = syllables(w)
        val out = StringBuilder()
        syllables.forEachIndexed { i, s ->
            val beat = when {
                i == 0 -> mark
                i >= 2 && beats(syllables, i) -> "ˌ"
                else -> ""
            }
            val at = s.indexOfFirst { it in VOWELS }
            if (at < 0) { out.append(consonants(s)); return@forEachIndexed }
            out.append(consonants(s.take(at))).append(beat).append(vowels(s.drop(at).takeWhile { it in VOWELS }, beat.isNotEmpty())).append(consonants(s.drop(at).dropWhile { it in VOWELS }))
        }
        return out.toString().replace("nk", "ŋk").replace("nɡ", "ŋŋ").replace("np", "mp")
    }

    /** The third syllable, or the fourth when the third is short and the fourth is not; every second one after that, never the last. */
    private fun beats(s: List<String>, i: Int): Boolean {
        var k = 2
        while (k < s.size - 1) {
            if (!heavy(s[k]) && k + 1 < s.size - 1 && heavy(s[k + 1])) k++
            if (k == i) return true
            k += 2
        }
        return false
    }

    private fun heavy(s: String) = s.last() !in VOWELS || s.count { it in VOWELS } > 1

    /** Cut before every consonant that has a vowel after it, and between vowels that make no diphthong. */
    private fun syllables(w: String): List<String> {
        val out = ArrayList<String>()
        var start = 0
        for (i in 1 until w.length) {
            val c = w[i]
            val before = w[i - 1]
            val cut = if (c in VOWELS) {
                before in VOWELS && (i - start >= 2 && w.substring(start, i).count { it in VOWELS } >= 2 || !together(before, c, start == 0))
            } else {
                i + 1 < w.length && w[i + 1] in VOWELS && w.substring(start, i).any { it in VOWELS }
            }
            if (cut) { out += w.substring(start, i); start = i }
        }
        return out + w.substring(start)
    }

    private fun together(a: Char, b: Char, first: Boolean) = a == b || b == 'i' || "$a$b" in setOf("au", "ou", "eu", "iu", "äy", "öy", "ey", "iy") || first && "$a$b" in setOf("ie", "uo", "yö")

    private fun vowels(v: String, stressed: Boolean): String = when {
        v.length == 2 && v[0] == v[1] -> sound(v[0]) + "ː"
        // A short i without a beat is a slack one.
        v == "i" && !stressed -> "ɪ"
        else -> v.map(::sound).joinToString("")
    }

    private fun consonants(c: String): String = buildString {
        var i = 0
        while (i < c.length) {
            when {
                c.startsWith("ch", i) -> { append("tʃ"); i++ }
                c.startsWith("sch", i) || c.startsWith("sh", i) -> { append("ʃ"); i += if (c[i + 1] == 'c') 2 else 1 }
                c.startsWith("ck", i) -> { append("kk"); i++ }
                else -> append(sound(c[i]))
            }
            i++
        }
    }

    private fun sound(c: Char): String = when (c) {
        'ä' -> "æ"; 'ö' -> "ø"; 'å' -> "o"; 'š' -> "ʃ"; 'ž' -> "ʒ"; 'g' -> "ɡ"; 'c', 'q' -> "k"; 'w' -> "v"; 'x' -> "ks"; 'z' -> "ts"
        else -> c.toString()
    }

    /** "Kadulle", "käänny", "aja": after these the next consonant is held longer. */
    private fun doublesNext(w: String) = w.length > 3 && w.endsWith("lle") || w in COMMANDS

    /** What one word does to the next: n before p and k, and the words that hold its first consonant. */
    private fun join(ipa: String): String = LINK.replace(ipa) { m ->
        val next = m.groupValues[2]
        if (next[0] in "ptk") " " + next[0] + "ː" else next[0] + " " + next[0]
    }.replace(DOUBLES, "").replace(N_BEFORE) { m -> (if (m.groupValues[1][0] in "pbm") "m " else "ŋ ") + m.groupValues[1] }

    private fun ordinal(n: Int, genitive: Boolean): String = when {
        n <= 10 -> if (genitive) FIRSTS_OF[n] else FIRSTS[n]
        n < 20 -> (if (genitive) TEENS_OF else TEENS)[n - 10] + PART + "toista"
        else -> number(n.toString()).joinToString(" ")
    }

    private fun genitive(digits: String): String {
        val parts = digits.replace(',', '.').split('.')
        if (parts.size == 2 && parts[1].length < 3) {
            return when {
                parts[1] != "5" -> number(digits).joinToString(" ")
                parts[0] == "1" -> "puolentoista"
                else -> genitive(parts[0]) + " ja puolen"
            }
        }
        val n = parts.joinToString("").toIntOrNull() ?: return digits
        return when {
            n >= 1000 -> (if (n / 1000 == 1) "" else below1000(n / 1000, OF) + PART) + "tuhannen" + if (n % 1000 == 0) "" else " " + below1000(n % 1000, OF)
            else -> below1000(n, OF)
        }
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "pilkku", { listOf(below1000(it, PLAIN)) }) {
        listOf(if (it == 1) "tuhat" else below1000(it, PLAIN) + PART + "tuhatta")
    }

    private class Words(val ones: List<String>, val teen: String, val ten: String, val tens: String, val hundred: String, val hundreds: String)

    private fun below1000(n: Int, w: Words): String = when {
        n < 10 -> w.ones[n]
        n == 10 -> w.ten
        n < 20 -> w.ones[n - 10] + PART + "toista"
        n < 100 -> w.ones[n / 10] + PART + w.tens + if (n % 10 == 0) "" else PART + w.ones[n % 10]
        else -> (if (n < 200) w.hundred else w.ones[n / 100] + PART + w.hundreds) + if (n % 100 == 0) "" else PART + below1000(n % 100, w)
    }

    private companion object {
        /** Between the parts of a number, which is one long word. */
        const val PART = '\''
        const val DOUBLES = "\u0001"
        const val VOWELS = "aeiouyäöå"
        val PLAIN = Words("nolla yksi kaksi kolme neljä viisi kuusi seitsemän kahdeksan yhdeksän".split(' '), "toista", "kymmenen", "kymmentä", "sata", "sataa")
        val OF = Words("nollan yhden kahden kolmen neljän viiden kuuden seitsemän kahdeksan yhdeksän".split(' '), "toista", "kymmenen", "kymmenen", "sadan", "sadan")
        val FIRSTS = "- ensimmäinen toinen kolmas neljäs viides kuudes seitsemäs kahdeksas yhdeksäs kymmenes".split(' ')
        val FIRSTS_OF = "- ensimmäisen toisen kolmannen neljännen viidennen kuudennen seitsemännen kahdeksannen yhdeksännen kymmenennen".split(' ')
        val TEENS = "- yhdestoista kahdestoista kolmastoista neljästoista viidestoista kuudestoista seitsemästoista kahdeksastoista yhdeksästoista".split(' ').map { it.removeSuffix("toista") }
        val TEENS_OF = "- yhdennen kahdennen kolmannen neljännen viidennen kuudennen seitsemännen kahdeksannen yhdeksännen".split(' ')

        /** What street and place names end in, longest first, with the cases a direction uses. */
        val HEADS = ("katu kadun kadulle kadulla katua tie tien tielle tiellä tietä kuja kujan kujalle kujalla polku polun polulle polulla väylä väylän väylälle väylällä tori torin torille aukio aukion aukiolle ranta rannan rantaan " +
            "kylä kylän mäki mäen niemi niemen järvi järven joki joen linna linnan asema aseman saari saaren silta sillan sillalle puisto puiston puistikko kaari kaaren rinne rinteen raitti raitin portti portin lahti lahden laituri laiturin " +
            "satama sataman kaupunki kaupungin keskus keskuksen liittymä liittymästä liittymään liittymässä liittymän risteys risteyksen risteyksessä koski kosken harju harjun pelto pellon metsä metsän vuori vuoren lampi lammen kenttä kentän kulma kulman " +
            "suora suoran penger penkereen esplanadi esplanadin matka matkan paikka paikan meno menosta tunneli tunnelin suunta suuntaan itään länteen").split(' ').distinct().sortedByDescending { it.length }

        /** Words that only look like a compound. */
        val WHOLE = "jatka jatkaa otettava alkutie kohti hyvästi osoite varasto sitten kilometri kilometriä kilometrin".split(' ').toSet()
        val COMMANDS = "aja käänny jatka ota valitse mene poistu pysy tee toimita kulje seuraa liity".split(' ').toSet()
        val HIDDEN = Regex("[\\u200E\\u200F\\u202A-\\u202E]")
        val NASAL = Regex("n([ˌˈ]?)([pbmkɡ])")
        val HELD = Regex("([ptk])\\1")
        val LINK = Regex("$DOUBLES( )([ptkbdɡhjlmnrsvf])")
        val N_BEFORE = Regex("n ([pbmkɡ])")
        val GENITIVE = Regex("""(?<![\d.,])(\d[\d.,]*) (metrin|kilometrin|minuutin|tunnin)(?!\p{L})""")
        val HALF = Regex("""(?<![\d.,])(\d+)[.,]5 (?=kilometriä)""")
        val UNIT = Regex("""(?<![\d.,])(\d[\d.,]*) ?(km/h|km|m)(?![\p{L}/])""")
        val ORDINAL = Regex("""(?<![\d.,])([1-9]\d?)\. (\p{Ll}+)""")
        val BREATH = Regex("""(vasemmalle|oikealle|vasemmalla|oikealla|suoraan|pohjoiseen|etelään|itään|länteen|koilliseen|kaakkoon|lounaaseen|luoteeseen|liittymään|liittymästä|ulosmeno|poistuminen) (kadulle|kadulla|tielle|tiellä|suuntana|kohti|pysyäksesi|siirtyäksesi|ja \p{L})""")
        val SHORT_FORMS = mapOf("k" to "katu", "pst" to "puistikko", "nro" to "numero", "vt" to "valtatie", "kt" to "kantatie")
        val SHORTENED = Regex("""(?<!\p{L})(nro|vt|kt|pst)\.? ?(?=\d)""", RegexOption.IGNORE_CASE)
        val SOUNDS = mapOf("ja" to "ja", "gps" to "ɡˈeːpeːˌæs")
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "aa", 'b' to "bee", 'c' to "see", 'd' to "dee", 'e' to "ee", 'f' to "äf", 'g' to "gee", 'h' to "hoo", 'i' to "ii", 'j' to "jii", 'k' to "koo", 'l' to "äl", 'm' to "äm", 'n' to "än", 'o' to "oo",
            'p' to "pee", 'q' to "kuu", 'r' to "är", 's' to "äs", 't' to "tee", 'u' to "uu", 'v' to "vee", 'w' to "vee", 'x' to "äks", 'y' to "yy", 'z' to "tset", 'ä' to "ää", 'ö' to "öö",
        )
    }
}
