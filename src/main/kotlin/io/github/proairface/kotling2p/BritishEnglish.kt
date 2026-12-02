package io.github.proairface.kotling2p

/**
 * Turns one word's American CMUdict pronunciation into the British (RP) symbols espeak-ng's
 * `en-gb-x-rp` voice writes, which is what a British Piper voice was trained on. Every rule here
 * was read off espeak-ng's own output for test words (comparison only; no espeak data is used),
 * for example "here" `hˈiə`, "sure" `ʃˈɔː`, "water" `wˈɔːtɐ`, "after" `ˈɑːftɐ`, "stop" `stˈɒp`,
 * "long" `lˈɒŋ`, "go" `ɡˈəʊ`, "car is" `kˈɑːɹ ɪz` (an r is kept when the next word starts with a
 * vowel, the "linking r").
 *
 * ⚠️ Rules, not a dictionary. Two vowel classes are lexical in British English and are
 * approximated from the spelling:
 * - LOT vs PALM (American `ɑː` for both): `ɒ` when the word is spelled with an o or a "wa"/"qua",
 *   else `ɑː` ("father", "calm").
 * - BATH (`ɑː` in "after", "last", "dance" but `æ` in "gas", "mass"): `ɑː` before f, th, s plus a
 *   consonant, or n plus s/ch/t. Gets most navigation words right; a word like "maths" or "pants"
 *   comes out wrong.
 */
internal object BritishEnglish {
    private val vowels = setOf(
        "AA", "AE", "AH", "AO", "AW", "AY", "EH", "ER", "EY", "IH", "IY", "OW", "OY", "UH", "UW",
    )

    /** Words whose stressed AH is `ɒ` in RP ("what" `wˌɒt`, "of" `ɒv`); CMUdict has AH for them. */
    private val lotFromAh = setOf("WHAT", "WHATEVER", "OF", "FROM", "BECAUSE")

    fun isVowel(phoneme: Phoneme): Boolean = phoneme.base in vowels

    /**
     * IPA for each of [phonemes] (same length; an empty string where a symbol disappears, like a
     * lost r). [word] is the upper-case spelling. [nextWordStartsWithVowel] keeps a word-final r.
     */
    fun symbols(word: String, phonemes: List<Phoneme>, nextWordStartsWithVowel: Boolean): List<String> {
        val out = MutableList(phonemes.size) { "" }
        val spelledO = 'O' in word || word.contains("WA") || word.contains("QUA")
        var i = 0
        while (i < phonemes.size) {
            val p = phonemes[i]
            val stressed = (p.stress ?: 0) >= 1
            val next = phonemes.getOrNull(i + 1)
            val nextIsR = next?.base == "R"
            // The vowel before an r that has no vowel after it in the word takes its RP "lost r"
            // form ("near" `nˈiə`), even when a linking r is still said before the next word
            // ("near a" `nˌiəɹ ɐ`).
            val rIsLost = nextIsR && phonemes.getOrNull(i + 2)?.let { !isVowel(it) } ?: true
            // "area" `ˈeəɹiə`, "parent": the SQUARE vowel before r plus a vowel, by its spelling;
            // "very" keeps `ɛ`.
            val squareBeforeR = nextIsR && !rIsLost && Regex("AR|AIR").containsMatchIn(word)
            out[i] = when (p.base) {
                "IH", "IY" -> if (rIsLost) "iə" else if (p.base == "IY") tense("iː", "i", stressed, finalUnstressedI = i == phonemes.lastIndex) else "ɪ"
                "EH", "EY" -> if (rIsLost || squareBeforeR) "eə" else if (p.base == "EY") "eɪ" else "ɛ"
                "UH", "UW" -> if (rIsLost) "ɔː" else if (p.base == "UW") (if (stressed) "uː" else "u") else "ʊ"
                "AO" -> when {
                    nextIsR -> "ɔː"
                    Regex("AW|AU|AL|OUGH|WA").containsMatchIn(word) -> if (stressed) "ɔː" else "ɔ"
                    else -> "ɒ"
                }
                "AA" -> when {
                    nextIsR -> "ɑː"
                    // "caught", "taught", "saw": American merges these with LOT, RP does not.
                    Regex("AU|AW").containsMatchIn(word) -> if (stressed) "ɔː" else "ɔ"
                    spelledO -> "ɒ"
                    else -> if (stressed) "ɑː" else "ɑ"
                }
                "AE" -> if (stressed && isBath(phonemes, i)) "ɑː" else "æ"
                "AH" -> when {
                    stressed && word in lotFromAh -> "ɒ"
                    stressed -> "ʌ"
                    i == 0 -> "ɐ"
                    else -> "ə"
                }
                // ER before a vowel keeps its r, as espeak writes it: "arrived" `ɐɹˈaɪvd`, "around"
                // `ɐɹˈaʊnd`. CMUdict has no separate R there ("arrived" is ER0 AY1 V D), and
                // without one the British voices heard "uh-aived" and said "hived".
                "ER" -> when {
                    next != null && isVowel(next) -> if (stressed) "ɜːɹ" else if (i == 0) "ɐɹ" else "əɹ"
                    stressed -> "ɜː"
                    i == phonemes.lastIndex || next?.let { !isVowel(it) } == true -> "ɐ"
                    else -> "ə"
                }
                "OW" -> "əʊ"
                "AY" -> if (next?.base == "ER") "aɪ" else "aɪ"
                "AW" -> "aʊ"
                "OY" -> "ɔɪ"
                "R" -> {
                    val prev = phonemes.getOrNull(i - 1)
                    val after = next
                    val keep = if (after != null) isVowel(after) else nextWordStartsWithVowel
                    if (prev == null || !isVowel(prev) || keep) "ɹ" else ""
                }
                else -> ArpabetToIpa.toIpa(p, isWordInitial = i == 0)
            }
            // "fire" `fˈaɪə`, "hour" `ˈaʊɐ`: the ER after these diphthongs is the schwa of the lost r.
            if (p.base == "ER" && i > 0 && phonemes[i - 1].base in setOf("AY", "AW") && !stressed) {
                out[i] = if (phonemes[i - 1].base == "AY") "ə" else "ɐ"
            }
            i++
        }
        return out
    }

    private fun tense(stressedForm: String, unstressed: String, stressed: Boolean, finalUnstressedI: Boolean): String =
        if (stressed) stressedForm else if (finalUnstressedI) "ɪ" else unstressed

    /** The common BATH words: stressed AE before f, th, s plus a consonant, or n plus s/ch/t. */
    private fun isBath(phonemes: List<Phoneme>, i: Int): Boolean {
        val a = phonemes.getOrNull(i + 1)?.base
        val b = phonemes.getOrNull(i + 2)?.base
        return when (a) {
            "F", "TH" -> true
            // "last", "ask"; and a final s after l, r or p ("class", "grass", "pass") but not
            // "gas", "mass".
            "S" -> if (b != null) b !in vowels else phonemes.getOrNull(i - 1)?.base in setOf("L", "R", "P")
            "N" -> b == "S" || b == "CH" || (b == "T" && i + 3 == phonemes.size)
            else -> false
        }
    }
}
