package io.github.proairface.kotling2p

/**
 * Polish text to the espeak-style IPA a Piper voice reads, by rule. Polish spelling gives the sounds;
 * stress is on the last syllable but one. What the spelling leaves to the ear is voicing: b, d, w and
 * the like go voiceless at the end of a word and next to a voiceless sound, also across words.
 */
class PolishG2P {
    fun toEspeakIpa(text: String): String = voicing(RuleSpeech.transcribe(units(text), ::number, ::word) { LETTERS[it] })

    /** "300 m" and "2 km" with the form the number asks for, and "2 paczki", a feminine two. */
    private fun units(text: String): String = FEMININE_TWO.replace(
        UNIT.replace(text) { m ->
            val (number, unit) = m.destructured
            val whole = number.toIntOrNull()
            val stem = if (unit == "km") "kilometr" else "metr"
            number + " " + stem + when {
                whole == null -> "a"
                whole == 1 -> ""
                whole % 10 in 2..4 && whole % 100 !in 12..14 -> "y"
                else -> "ów"
            }
        },
        "dwie",
    )

    private fun word(raw: String): String {
        val word = raw.replace("'", "").map { if (it in POLISH) it else RuleSpeech.foreignLetter(it) }.joinToString("")
        ABBREVIATIONS[word]?.let { return word(it) }
        EXCEPTIONS[word]?.let { return it }
        return sounds(word, word !in UNSTRESSED) + if (word in PREPOSITIONS) JOIN else ""
    }

    private fun sounds(word: String, stressed: Boolean): String {
        val out = ArrayList<String>()
        val nuclei = ArrayList<Int>()
        fun at(k: Int) = word.getOrElse(k) { ' ' }
        var i = 0
        while (i < word.length) {
            val c = word[i]
            val next = at(i + 1)
            val vowelAfterI = next == 'i' && at(i + 2) in VOWELS
            // An i before a vowel only softens what stands before it; otherwise it is also the vowel.
            fun soft(sound: String) { out += sound; if (vowelAfterI) i++ }
            when {
                c == 'ą' || c == 'ę' -> {
                    nuclei += out.size
                    val open = if (c == 'ą') "ɔ" else "ɛ"
                    out += open
                    when {
                        i == word.lastIndex -> if (c == 'ą') out[out.lastIndex] = "ɔ̃"
                        next in "lł" -> Unit
                        next in "pb" -> out += "m"
                        next in "kg" -> out += "ŋ"
                        next in "ćń" || next == 'c' && at(i + 2) == 'i' || next == 'd' && (at(i + 2) == 'ź' || at(i + 2) == 'z' && at(i + 3) == 'i') || next == 'ś' || next == 's' && at(i + 2) == 'i' || next == 'ź' -> out += "ɲ"
                        next in "tdc" -> out += "n"
                        else -> out[out.lastIndex] = "$opeñ"
                    }
                }
                // "au" and "eu" are one syllable in borrowed words ("auto", "Europa"), not in "nauka".
                c == 'u' && i > 0 && (at(i - 1) == 'a' && !word.startsWith("nau") && !word.startsWith("zau") || at(i - 1) == 'e' && i == 1) -> out += "w"
                c == 'i' && i > 0 && next in VOWELS -> out += "j"
                c in VOWELS -> { nuclei += out.size; out += VOWEL_SOUNDS.getValue(c) }
                c == 'c' && next == 'h' -> { out += "x"; i++ }
                c == 'c' && next == 'z' -> { out += "tʃ"; i++ }
                c == 'c' && next == 'i' -> soft("tɕ")
                c == 'c' -> out += "ts"
                c == 'ć' -> out += "tɕ"
                c == 'd' && next == 'ź' -> { out += "dʑ"; i++ }
                c == 'd' && next == 'ż' -> { out += "dʒ"; i++ }
                // "podziemny", "odznaka" keep the prefix apart.
                c == 'd' && next == 'z' && !(PREFIXED_DZ.any(word::startsWith) && i < 3) -> {
                    i++
                    if (at(i + 1) == 'i') { out += "dʑ"; if (at(i + 2) in VOWELS) i++ } else out += "dz"
                }
                c == 's' && next == 'z' -> { out += "ʃ"; i++ }
                c == 's' && next == 'i' -> soft("ɕ")
                c == 'ś' -> out += "ɕ"
                c == 'z' && next == 'i' -> soft("ʑ")
                c == 'ź' -> out += "ʑ"
                c == 'ż' -> out += "ʒ"
                c == 'r' && next == 'z' && !word.startsWith("marzn") && !word.startsWith("zamarz") -> { out += RZ; i++ }
                c == 'n' && next == 'i' -> soft(if (vowelAfterI) "ɲʲ" else "ɲ")
                c == 'ń' -> out += "ɲ"
                // Soft before a soft consonant: "rondzie", "koncie".
                c == 'n' && (next == 'c' && at(i + 2) == 'i' || next == 'd' && (at(i + 2) == 'ź' || at(i + 2) == 'z' && at(i + 3) == 'i')) -> out += "ɲ"
                c == 'n' && next in "kg" -> out += "ŋ"
                c == 'ł' -> out += "w"
                c == 'w' || c == 'v' -> out += "v"
                c == 'q' -> { out += "k"; if (next == 'u') { out += "v"; i++ } }
                c == 'x' -> out += "ks"
                c == 'g' -> out += if (next == 'i') "ɡʲ" else "ɡ"
                c == 'k' && vowelAfterI -> out += "kʲ"
                c in "pm" && vowelAfterI -> { out += "${c}ʲ"; i++ }
                c in "bf" && vowelAfterI -> { out += "${c}j"; i++ }
                c == 'b' && next == 'i' -> out += "bʲ"
                c == 'h' -> out += "x"
                c in 'a'..'z' -> out += c.toString()
            }
            // "w" before a softening i, and "g"/"k" before i and a vowel ("wiatr", "kierunek", "giełda").
            if (c in "wkg" && vowelAfterI) { if (c == 'w') out[out.lastIndex] = "vʲ"; i++ }
            i++
        }
        if (stressed && nuclei.isNotEmpty()) {
            // The endings of the conditional and of "-śmy" do not count ("zrobiłbym", "byliśmy").
            val extra = if (nuclei.size > 2 && ENCLITIC.any(word::endsWith)) 1 else 0
            val at = nuclei[maxOf(0, nuclei.size - 2 - extra)]
            out[at] = "ˈ" + out[at]
            if (nuclei.size - 2 - extra >= 2) out[nuclei[0]] = "ˌ" + out[nuclei[0]]
        }
        return out.joinToString("")
    }

    /**
     * Voicing, over the whole sentence: a run of consonants takes the voicing of its last obstruent, a
     * word's last ones are voiceless unless the next word starts with a voiced one, and w and rz give
     * in to a voiceless sound before them ("twarz", "przez").
     */
    private fun voicing(ipa: String): String {
        val sounds = SOUND.findAll(ipa).map { it.value }.toMutableList()
        for (k in sounds.indices) {
            if (sounds[k] != RZ && sounds[k] != "v" && sounds[k] != "vʲ") continue
            // An r in between changes nothing: "trwa", "krwi".
            val before = sounds.getOrNull(if (sounds.getOrNull(k - 1) == "r") k - 2 else k - 1)
            if (before != null && (before in VOICED.values || before == "x")) sounds[k] = if (sounds[k] == RZ) "ʃ" else VOICED.getValue(sounds[k])
            else if (sounds[k] == RZ) sounds[k] = "ʒ"
        }
        var voice: Boolean? = false
        for (k in sounds.indices.reversed()) {
            val s = sounds[k]
            when {
                s == " " -> if (voice == null && sounds.getOrNull(k - 1) != JOIN) voice = false
                s == JOIN -> Unit
                s == "ˈ" || s == "ˌ" -> Unit
                s in ",:;.!?" -> voice = false
                s in VOICED -> if (voice == false) sounds[k] = VOICED.getValue(s) else if (s != "v" && s != "vʲ") voice = true
                s in VOICELESS -> if (voice == true) sounds[k] = VOICELESS.getValue(s) else voice = false
                s == "x" -> voice = false
                else -> voice = null
            }
        }
        return sounds.joinToString("").replace(JOIN, "").replace("dʑdʑ", "dʑ").replace("tɕtɕ", "tɕ")
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "przecinek", ::below1000) { n ->
        when {
            n == 1 -> listOf("tysiąc")
            n % 10 in 2..4 && n % 100 !in 12..14 -> below1000(n) + "tysiące"
            else -> below1000(n) + "tysięcy"
        }
    }

    private fun below1000(n: Int): List<String> = when {
        n < 20 -> listOf(SMALL[n])
        n < 100 -> listOf(TENS[n / 10]) + if (n % 10 == 0) emptyList() else listOf(SMALL[n % 10])
        else -> listOf(HUNDREDS[n / 100]) + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val VOWELS = "aeiouyóąę"
        const val POLISH = "ąćęłńóśźż"

        /** rz until its neighbours are known: voiceless after a voiceless sound, else ż. */
        const val RZ = "R"

        /** After a preposition, which is said as one word with the next: "w aleję" keeps its v. */
        const val JOIN = "‿"
        val PREPOSITIONS = setOf("w", "z", "bez", "nad", "od", "pod", "przed", "przez")
        val VOWEL_SOUNDS = mapOf('a' to "a", 'e' to "ɛ", 'i' to "i", 'o' to "ɔ", 'u' to "u", 'y' to "ɨ", 'ó' to "u")
        val SOUND = Regex("""(?:dʑ|dʒ|dz|tɕ|tʃ|ts|[\s\S])[ʲ̃]?""")
        val VOICED = mapOf(
            "b" to "p", "bʲ" to "pʲ", "d" to "t", "ɡ" to "k", "ɡʲ" to "kʲ", "v" to "f", "vʲ" to "fʲ", "z" to "s", "ʒ" to "ʃ", "ʑ" to "ɕ",
            "dz" to "ts", "dʒ" to "tʃ", "dʑ" to "tɕ",
        )
        val VOICELESS = VOICED.entries.associate { (voiced, voiceless) -> voiceless to voiced }

        val UNIT = Regex("""(?<![\d.,])(\d+(?:[.,]\d+)?) ?(km|m)(?![\p{L}/])""")
        val FEMININE_TWO = Regex("""(?<![\d.,])2(?= (?:paczki|przesyłki|dostawy|minuty|godziny|ulice|osoby)\b)""")
        val PREFIXED_DZ = listOf("podzi", "podzamcz", "odzna", "odzysk", "nadz")
        val ENCLITIC = listOf("łbym", "łbyś", "łby", "liśmy", "liście", "łyśmy", "łyście")
        /** Words that lean on the next one in a fluent sentence. */
        val UNSTRESSED = "a bez dla do i lub na nad nie o od po pod przed przy się u w we z za ze że".split(' ').toSet()

        val SMALL = ("zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście dwanaście trzynaście czternaście " +
            "piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście").split(' ')
        val TENS = "- - dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt osiemdziesiąt dziewięćdziesiąt".split(' ')
        val HUNDREDS = "- sto dwieście trzysta czterysta pięćset sześćset siedemset osiemset dziewięćset".split(' ')

        val LETTERS = mapOf(
            'a' to "a", 'b' to "be", 'c' to "ce", 'd' to "de", 'e' to "e", 'f' to "ef", 'g' to "gie", 'h' to "ha", 'i' to "i", 'j' to "jot",
            'k' to "ka", 'l' to "el", 'ł' to "eł", 'm' to "em", 'n' to "en", 'o' to "o", 'p' to "pe", 'q' to "ku", 'r' to "er", 's' to "es",
            't' to "te", 'u' to "u", 'v' to "fał", 'w' to "wu", 'x' to "iks", 'y' to "igrek", 'z' to "zet",
        )
        val ABBREVIATIONS = mapOf("ul" to "ulica", "al" to "aleja", "pl" to "plac", "os" to "osiedle", "św" to "świętego", "gen" to "generała", "ks" to "księdza", "nr" to "numer", "dr" to "doktor", "min" to "minut", "godz" to "godzina")
        val EXCEPTIONS = mapOf("pięćset" to "pʲˈɛɲtsɛt", "sześćset" to "ʃˈɛjsɛt", "dziewięćset" to "dʑˈɛvʲɛɲtsɛt")
    }
}
