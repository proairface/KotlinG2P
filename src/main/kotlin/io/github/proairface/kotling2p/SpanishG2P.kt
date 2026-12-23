package io.github.proairface.kotling2p

/**
 * Spanish text to the espeak-style IPA a Piper voice reads, by rule: Spanish spelling gives both the
 * sounds and the stress (penultimate, or last when the word ends in a consonant other than n or s, or
 * wherever the accent is written). Castilian, as the `es_ES` voices speak: c/z is θ.
 */
class SpanishG2P {
    fun toEspeakIpa(text: String): String = allophones(
        RuleSpeech.transcribe(RuleSpeech.ordinals(text, FIRST_TEN, FIRST_TEN.map { it.dropLast(1) + "a" }), ::number, ::word) { LETTERS[it] },
    )

    private fun word(raw: String): String {
        val word = raw.replace("'", "").map { if (it == 'ç') 's' else RuleSpeech.foreignLetter(it) }.joinToString("")
            .replace('à', 'a').replace('è', 'e').replace('ì', 'i').replace('ò', 'o').replace('ù', 'u')
        ABBREVIATIONS[word]?.let { return word(it) }
        if (word == "y") return "i"
        // An adverb in -mente keeps the stress of the word it is made of.
        if (word.length > 7 && word.endsWith("mente") && word != "vehemente") return sounds(word.dropLast(5), true) + "mˈente"
        return sounds(word, word !in UNSTRESSED)
    }

    private fun sounds(word: String, stressed: Boolean): String {
        val out = ArrayList<String>()
        val nuclei = ArrayList<Int>()
        var accent = -1
        var i = 0
        fun at(k: Int) = word.getOrElse(k) { ' ' }
        while (i < word.length) {
            val c = word[i]
            val next = at(i + 1)
            when {
                c in "aeoáéóíú" || c == 'i' || c == 'u' || c == 'ü' -> {
                    val weak = c in "iuü"
                    val glide = weak && next in VOWELS && !(c == 'i' && next == 'i')
                    when {
                        glide && i == 0 -> out += if (c == 'i') "ʝ" else "w"
                        // After a cluster such as pr or cl there is no room for a glide: "prueba", "cliente".
                        glide && at(i - 1) in "rl" && i > 1 && at(i - 2) !in VOWELS -> out += if (c == 'i') "i" else "u"
                        glide && next == 'i' && at(i - 1) in "rl" -> out += "u"
                        glide -> out += if (c == 'i') "j" else "w"
                        weak && i > 0 && nuclei.isNotEmpty() && nuclei.last() == out.lastIndex && at(i - 1) in "aeoáéó" ->
                            out += if (c == 'i') "ɪ" else "ʊ"
                        else -> {
                            if (c in "áéíóú") accent = nuclei.size
                            nuclei += out.size
                            out += PLAIN[c] ?: c.toString()
                        }
                    }
                }
                c == 'y' -> if (next in VOWELS) out += "ʝ" else if (i > 0 && at(i - 1) in "aeo") out += "ɪ" else {
                    nuclei += out.size; out += "i"
                }
                c == 'c' && next == 'h' -> { out += "tʃ"; i++ }
                c == 'c' -> out += if (next in "eiéí") "θ" else "k"
                c == 'z' -> out += "θ"
                c == 'q' -> { out += "k"; if (next == 'u') i++ }
                c == 'g' -> if (next in "eiéí") out += "x" else {
                    out += "ɡ"
                    if (next == 'u' && at(i + 2) in "eiéí") i++
                }
                c == 'j' -> out += "x"
                c == 'h' -> if (at(i + 1) == 'i' && at(i + 2) in "eé") { out += "ʝ"; i++ }
                c == 'l' && next == 'l' -> { out += if (at(i + 2) in VOWELS) "ʎ" else "l"; i++ }
                c == 'ñ' -> out += "ɲ"
                c == 'r' && next == 'r' -> { out += "r"; i++ }
                c == 'r' -> out += if (i == 0 || at(i - 1) in "nls") "r" else "ɾ"
                c == 'v' || c == 'b' -> out += "b"
                c == 'x' -> out += if (i == 0 || next !in VOWELS + "h") "s".let { if (i == 0) it else "ks" } else "ks"
                c == 'p' && i == 0 && next in "st" -> Unit
                c == next && c in "pbtdkfsmgw" -> Unit
                c in 'a'..'z' -> out += c.toString()
            }
            i++
        }
        if (nuclei.isEmpty()) return out.joinToString("")
        if (stressed) {
            val primary = when {
                accent >= 0 -> accent
                word.last() in "aeiouns" && nuclei.size > 1 -> nuclei.size - 2
                else -> nuclei.lastIndex
            }
            val at = nuclei[primary]
            if (out[at] == "e" && out.getOrNull(at + 1) == "n" && (out.getOrNull(at + 2) ?: "a") !in SOUND_VOWELS) out[at] = "ɛ"
            out[at] = "ˈ" + out[at]
            if (primary >= 2) out[nuclei[0]] = "ˌ" + out[nuclei[0]]
        }
        return out.joinToString("")
    }

    /**
     * What happens at the seams, across word boundaries too: b, d and g soften to β, ð and ɣ except
     * after a pause or a nasal (d also after l) and before most consonants; n closes to the lips or the
     * throat before a sound made there.
     */
    private fun allophones(ipa: String): String {
        val s = StringBuilder(ipa)
        for (i in s.indices) {
            var p = i - 1
            while (p >= 0 && s[p] in " ˈˌ") p--
            var n = i + 1
            val wordEnd = n >= s.length || s[n] == ' ' || s[n] in ",:;.!?"
            while (n < s.length && s[n] in " ˈˌ") n++
            val before = if (p >= 0) s[p] else '.'
            val after = if (n < s.length) s[n] else '.'
            val soft = before !in ",:;.!?nmŋɲ" && !wordEnd && after in "aeiouɛjwɾlβðɣrs"
            when (s[i]) {
                'b' -> if (soft) s[i] = 'β'
                'd' -> if (soft && before != 'l') s[i] = 'ð'
                'ɡ' -> if (soft) s[i] = 'ɣ'
                'n' -> if (after in "bpmf") s[i] = 'm' else if (after in "ɡx") s[i] = 'ŋ'
            }
        }
        return s.toString()
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "coma", ::below1000) {
        if (it == 1) listOf("mil") else below1000(it).map { w -> if (w == "uno") "un" else if (w == "veintiuno") "veintiún" else w } + "mil"
    }

    private fun below1000(n: Int): List<String> = when {
        n < 30 -> listOf(SMALL[n])
        n < 100 -> if (n % 10 == 0) listOf(TENS[n / 10]) else listOf(TENS[n / 10], "y", SMALL[n % 10])
        n == 100 -> listOf("cien")
        else -> listOf(HUNDREDS[n / 100]) + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val VOWELS = "aeiouáéíóúü"
        val SOUND_VOWELS = setOf("a", "e", "i", "o", "u", "j", "w")
        val PLAIN = mapOf('á' to "a", 'é' to "e", 'í' to "i", 'ó' to "o", 'ú' to "u", 'ü' to "u")

        val FIRST_TEN = "primero segundo tercero cuarto quinto sexto séptimo octavo noveno décimo".split(' ')
        val SMALL = ("cero uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciséis diecisiete " +
            "dieciocho diecinueve veinte veintiuno veintidós veintitrés veinticuatro veinticinco veintiséis veintisiete veintiocho veintinueve").split(' ')
        val TENS = "- - - treinta cuarenta cincuenta sesenta setenta ochenta noventa".split(' ')
        val HUNDREDS = "- ciento doscientos trescientos cuatrocientos quinientos seiscientos setecientos ochocientos novecientos".split(' ')

        val LETTERS = mapOf(
            'a' to "á", 'b' to "be", 'c' to "ce", 'd' to "dé", 'e' to "é", 'f' to "efe", 'g' to "ge", 'h' to "hache", 'i' to "í",
            'j' to "jota", 'k' to "ka", 'l' to "ele", 'm' to "eme", 'n' to "ene", 'ñ' to "eñe", 'o' to "ó", 'p' to "pe", 'q' to "cu",
            'r' to "erre", 's' to "ese", 't' to "té", 'u' to "ú", 'v' to "uve", 'w' to "uvedoble", 'x' to "equis", 'y' to "ye", 'z' to "zeta",
        )
        val ABBREVIATIONS = mapOf("km" to "kilómetros", "avda" to "avenida", "av" to "avenida", "ctra" to "carretera", "pza" to "plaza", "dr" to "doctor", "dra" to "doctora", "sta" to "santa", "sto" to "santo", "méxico" to "méjico", "mexico" to "méjico", "oaxaca" to "oajaca", "texas" to "tejas")

        /** Words that lean on the next one in a fluent sentence. */
        val UNSTRESSED = ("a al ante con de del desde e el en entre hacia hasta la las le les lo los me mi mis ni nos o os para pero por que " +
            "se si sin sobre su sus te tu tus u y").split(' ').toSet()
    }
}
