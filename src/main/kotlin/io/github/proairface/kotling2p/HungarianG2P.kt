package io.github.proairface.kotling2p

/**
 * Hungarian text to the espeak-style IPA a Piper voice reads, by rule. Hungarian writes what it says:
 * one letter or letter group per sound, stress on the first syllable. What is left is how consonants
 * give in to the next one ("szabadság", "útja"), and family names in their old spelling ("Kossuth").
 */
class HungarianG2P {
    // The Hungarian voices often run through a comma; at a colon all three of them take a breath.
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(numbers(breaths(text)), ::number, ::word) { LETTERS[it] }.replace(", ", ": ")

    /**
     * A short pause where a phrase ends: "300 méter múlva, forduljon balra". Written Hungarian has no
     * comma there, and without one the voices say a whole direction in one breath, over three seconds.
     */
    private fun breaths(text: String): String = PHRASE_END.replace(text) { it.value + "," }

    /** What a number needs from the word after it: "3. kijárat", "2 csomag" (két, not kettő), "300 m-re". */
    private fun numbers(text: String): String {
        val units = UNIT.replace(text) { m -> (if (m.groupValues[1] == "km") "kilométer" else "méter") + m.groupValues[2] }
        val ordinals = ORDINAL.replace(units) { m -> ORDINALS.getOrNull(m.groupValues[1].toInt() - 1) ?: m.value }
        val counted = BEFORE_NOUN.replace(ordinals) { m -> number(m.value).joinToString(" ").removeSuffix("kettő") + "két" }
        // Valhalla writes the article as "a(z)": az before a vowel sound ("az M7", "az 5"), a otherwise.
        return ARTICLE.replace(counted) { m -> (if (VOWEL_START.containsMatchIn(m.groupValues[1])) "az " else "a ") + m.groupValues[1] }
    }

    private fun word(raw: String): String {
        val word = raw.replace("'", "").map { if (it in HUNGARIAN) it else RuleSpeech.foreignLetter(it) }.joinToString("")
        ABBREVIATIONS[word]?.let { return word(it) }
        val name = OLD_NAMES.entries.firstOrNull { word.startsWith(it.key) }
        val sounds = assimilate(sounds(if (name == null) word else name.value + word.removePrefix(name.key)))
        val out = StringBuilder()
        var stressed = word in UNSTRESSED
        sounds.forEachIndexed { i, s ->
            if (i > 0 && s == sounds[i - 1] && s !in VOWEL_SOUNDS.values) {
                // Long between vowels and at the end; next to another consonant it is said short ("jobbra").
                val alone = i < 2 || sounds[i - 2] in VOWEL_SOUNDS.values
                if (alone && (i == sounds.lastIndex || sounds[i + 1] in VOWEL_SOUNDS.values)) out.append(if (s in LONG_MARK) "ː" else s)
            } else {
                if (!stressed && s in VOWEL_SOUNDS.values) { out.append('ˈ'); stressed = true }
                out.append(s)
            }
        }
        return out.toString()
    }

    private fun sounds(word: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < word.length) {
            val c = word[i]
            // The ending -ság/-ség starts its own sound: "igazság", "község" have no zs.
            val ending = c == 'z' && (word.startsWith("ság", i + 1) || word.startsWith("ség", i + 1))
            val group = if (ending) null else GROUPS.firstOrNull { word.startsWith(it.first, i) }
            when {
                c in VOWEL_SOUNDS -> out += VOWEL_SOUNDS.getValue(c)
                group != null -> { repeat(group.third) { out += group.second }; i += group.first.length - 1 }
                // Silent at the end of a word: "méh".
                c == 'h' && i == word.lastIndex && i > 0 -> Unit
                else -> SINGLE[c]?.let { out += it }
            }
            i++
        }
        return out
    }

    /** From the end back, because each consonant gives in to the one after it. */
    private fun assimilate(input: List<String>): List<String> {
        val s = input.toMutableList()
        for (i in s.size - 2 downTo 0) {
            val next = s[i + 1]
            val joined = JOINED[s[i] to next]
            when {
                joined != null -> { s[i] = joined; s[i + 1] = joined }
                // v changes nothing before it ("ötven"); h makes it voiceless.
                next in VOICED && next != "v" -> VOICELESS[s[i]]?.let { s[i] = it }
                next in VOICELESS || next == "h" -> VOICED[s[i]]?.let { s[i] = it }
            }
            if (s[i] == "l" && next == "j") s[i] = "ʎ"
            // What just lost its voice may now melt together with the next ("szabadság": d, t, tʃ).
            JOINED[s[i] to s[i + 1]]?.let { s[i] = it; s[i + 1] = it }
        }
        return s
    }

    private fun number(digits: String): List<String> {
        val parts = digits.replace(',', '.').split('.')
        // "1.5": "one whole five tenths"; three digits after the point are thousands.
        if (parts.size == 2 && parts[1].length in 1..2) {
            return number(parts[0]) + "egész" + below1000(parts[1].toInt()) + if (parts[1].length == 1) "tized" else "század"
        }
        return RuleSpeech.spell(digits, "egész", ::below1000) { n ->
            when (n) {
                1 -> listOf("ezer")
                else -> below1000(n).let { w -> w.dropLast(1) + (w.last().replace("kettő", "két") + "ezer") }
            }
        }
    }

    private fun below1000(n: Int): List<String> = when {
        n < 10 -> listOf(SMALL[n])
        n % 10 == 0 && n < 100 -> listOf(TENS[n / 10])
        n < 100 -> listOf((if (n < 20) "tizen" else if (n < 30) "huszon" else TENS[n / 10]) + SMALL[n % 10])
        else -> listOf((if (n < 200) "" else if (n < 300) "két" else SMALL[n / 100]) + "száz") + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val HUNGARIAN = "áéíóöőúüű"
        val VOWEL_SOUNDS = mapOf(
            'a' to "ɑ", 'á' to "aː", 'e' to "ɛ", 'é' to "eː", 'i' to "i", 'í' to "iː", 'o' to "o", 'ó' to "oː",
            'ö' to "ø", 'ő' to "øː", 'u' to "u", 'ú' to "uː", 'ü' to "y", 'ű' to "yː",
        )

        /** Letters that make one sound together, longest first, and how many times the sound counts. */
        val GROUPS = listOf(
            Triple("ddzs", "dʒ", 2), Triple("dzs", "dʒ", 1), Triple("ccs", "tʃ", 2), Triple("ssz", "s", 2), Triple("zzs", "ʒ", 2),
            Triple("ggy", "ɟ", 2), Triple("nny", "ɲ", 2), Triple("tty", "c", 2), Triple("lly", "j", 2), Triple("dz", "dz", 1),
            Triple("cs", "tʃ", 1), Triple("sz", "s", 1), Triple("zs", "ʒ", 1), Triple("gy", "ɟ", 1), Triple("ny", "ɲ", 1),
            Triple("ty", "c", 1), Triple("ly", "j", 1), Triple("cz", "ts", 1), Triple("ch", "tʃ", 1),
        )
        val SINGLE = mapOf(
            'b' to "b", 'c' to "ts", 'd' to "d", 'f' to "f", 'g' to "ɡ", 'h' to "h", 'j' to "j", 'k' to "k", 'l' to "l", 'm' to "m",
            'n' to "n", 'p' to "p", 'q' to "k", 'r' to "r", 's' to "ʃ", 't' to "t", 'v' to "v", 'w' to "v", 'x' to "ks", 'y' to "i", 'z' to "z",
        )
        val VOICED = mapOf("b" to "p", "d" to "t", "ɡ" to "k", "v" to "f", "z" to "s", "ʒ" to "ʃ", "ɟ" to "c", "dʒ" to "tʃ", "dz" to "ts")
        val VOICELESS = VOICED.entries.associate { (voiced, voiceless) -> voiceless to voiced }

        /** Held sounds are lengthened with ː, the others written twice: that is how the voices learned them. */
        val LONG_MARK = setOf("p", "b", "t", "d", "k", "ɡ", "c", "ɟ", "ts", "tʃ", "dz", "dʒ")

        /** Two sounds that become one long one. */
        val JOINED = mapOf(
            ("t" to "ʃ") to "tʃ", ("c" to "ʃ") to "tʃ", ("t" to "s") to "ts", ("c" to "s") to "ts", ("t" to "ts") to "ts", ("t" to "tʃ") to "tʃ",
            ("t" to "j") to "c", ("c" to "j") to "c", ("d" to "j") to "ɟ", ("ɟ" to "j") to "ɟ", ("n" to "j") to "ɲ", ("ɲ" to "j") to "ɲ",
("s" to "ʃ") to "ʃ", ("d" to "ɟ") to "ɟ", ("t" to "c") to "c",
        )

        /** Names on street signs that keep an older spelling, as today's spelling of the same sounds. */
        val OLD_NAMES = mapOf(
            "kossuth" to "kosút", "batthyány" to "battyányi", "thököly" to "tököli", "vörösmarty" to "vörösmarti", "eötvös" to "ötvös",
            "széchenyi" to "szécsényi", "zichy" to "zicsi", "andrássy" to "andrási", "ady" to "adi", "weöres" to "vörös", "görgey" to "görgei", "baross" to "baros",
            "dessewffy" to "dezsőfi", "károlyi" to "káróji", "móricz" to "móric", "babits" to "babics", "madách" to "madács", "thaly" to "tali", "than" to "tan",
        )
        val UNSTRESSED = setOf("a", "az", "és", "is", "hogy", "ha")

        val PHRASE_END = Regex("""(?<!\p{L})(?:múlva|kijárat(?:on|ot|nál))(?= \p{L})""", RegexOption.IGNORE_CASE)
        val ARTICLE = Regex("""(?<!\p{L})[Aa]\(z\) ([\p{L}\d]+)""")
        val VOWEL_START = Regex("""^(?:[aáeéiíoóöőuúüű]|[flmnrsxy]\d|5|1$|1\d{3}$)""", RegexOption.IGNORE_CASE)
        val UNIT = Regex("""(?<=\d )(km|m)(?![\p{L}/])(?:-(\p{L}+))?""")
        val ORDINAL = Regex("""(?<![\d.,])(\d{1,2})\.(?= \p{Ll})""")
        val ORDINALS = "első második harmadik negyedik ötödik hatodik hetedik nyolcadik kilencedik tizedik tizenegyedik tizenkettedik".split(' ')
        val BEFORE_NOUN = Regex("""(?<![\d.,])\d{0,5}2(?= \p{Ll})""")

        val SMALL = "nulla egy kettő három négy öt hat hét nyolc kilenc".split(' ')
        val TENS = "- tíz húsz harminc negyven ötven hatvan hetven nyolcvan kilencven".split(' ')
        val LETTERS = mapOf(
            'a' to "á", 'b' to "bé", 'c' to "cé", 'd' to "dé", 'e' to "é", 'f' to "eff", 'g' to "gé", 'h' to "há", 'i' to "í", 'j' to "jé",
            'k' to "ká", 'l' to "ell", 'm' to "emm", 'n' to "enn", 'o' to "ó", 'p' to "pé", 'q' to "kú", 'r' to "err", 's' to "ess",
            't' to "té", 'u' to "ú", 'v' to "vé", 'w' to "duplavé", 'x' to "iksz", 'y' to "ipszilon", 'z' to "zé",
        )
        val ABBREVIATIONS = mapOf("u" to "utca", "krt" to "körút", "szt" to "szent", "dr" to "doktor", "ker" to "kerület", "pl" to "például", "stb" to "satöbbi")
    }
}
