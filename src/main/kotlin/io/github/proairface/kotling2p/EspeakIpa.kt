package io.github.proairface.kotling2p

/**
 * Assembles a full espeak-ng-style IPA transcription from G2P output — the format a
 * Piper-trained voice model actually expects. Two placement rules, both confirmed by
 * running espeak-ng directly and comparing output (see EspeakIpaTest), not assumed from
 * textbook IPA:
 *
 * - Primary/secondary stress markers (ˈ, ˌ) go immediately before the stressed vowel's own
 *   symbol, not before the syllable's onset consonants ("street" -> "stɹˈiːt", mark after
 *   the "str" cluster).
 * - American-English flapping: an intervocalic T followed by an unstressed vowel becomes a
 *   tap (ɾ) — confirmed via "letter" -> "lˈɛɾɚ", not "lˈɛtɚ". D does NOT flap the same way in
 *   espeak-ng's output — "murder" stays "mˈɜːdɚ", not "mˈɜːɾɚ" — confirmed by testing it
 *   directly rather than assuming T and D behave alike.
 *
 * Words are joined with a literal space, matching Piper's phoneme_id_map, which has an
 * explicit space entry as a first-class token — Piper's own tokenizer treats the whole
 * transcription as a flat sequence of individual characters, this one included, not a
 * sequence of linguistic phoneme units.
 *
 * [UNSTRESSED_FUNCTION_WORDS] destresses closed-class words the same way [DutchG2P] already
 * does for Dutch — CMUdict gives each word a single citation-form stress digit (e.g. "at" is
 * "AE1 T", "on" is "AA1 N"), but real espeak-ng contextually destresses these in connected
 * speech; confirmed directly against the real `piper_phonemize` Python package (the same
 * clause-phonemization path Piper's own training data went through, not the plain `espeak-ng`
 * CLI, which turned out to *not* match: its default `--ipa` mode drops punctuation entirely,
 * while `piper_phonemize.phonemize_espeak` emits it as a literal character) — e.g. "arrived at
 * your destination" -> "...æt..." with no stress mark, "sat on the mat" -> "...ɔnðə..." with
 * none either, both of which this class used to mark `ˈ`. This is a fixed set, not a full
 * prosody model — real espeak-ng is context-sensitive (`ˌɔn` sometimes DOES carry stress, e.g.
 * "it is on your left"), so this is a directional improvement, same acknowledged imperfection
 * as [DutchG2P]'s own destress list, not a claim of perfect accuracy.
 */
object EspeakIpa {
    private val flappableVowels = setOf(
        "AA", "AE", "AH", "AO", "AW", "AY", "EH", "ER", "EY", "IH", "IY", "OW", "OY", "UH", "UW",
    )

    /** See the class doc comment. Checked individually against real `piper_phonemize` output —
     * each entry here was confirmed to actually lose its stress mark in a real sentence, not
     * just assumed from closed-class part of speech. */
    private val UNSTRESSED_FUNCTION_WORDS = setOf(
        "A", "AN", "THE",
        "AND", "OR", "BUT",
        "OF", "TO", "IN", "ON", "AT", "FOR", "WITH", "BY", "FROM", "AS",
        "IS", "IT",
    )

    /**
     * [accent] chooses American (the default, what CMUdict records) or British symbols, see
     * [Accent]. [nextClauseStartsWithVowel] is for the British linking r across a clause's last
     * word; within a clause the next word is known.
     */
    fun transcribe(
        pronunciations: List<WordPronunciation>,
        accent: Accent = Accent.AMERICAN,
        nextClauseStartsWithVowel: Boolean = false,
    ): String =
        pronunciations.mapIndexed { index, pronunciation ->
            val nextFirst = pronunciations.getOrNull(index + 1)?.phonemes?.firstOrNull()
            val nextStartsWithVowel = if (nextFirst != null) BritishEnglish.isVowel(nextFirst) else nextClauseStartsWithVowel
            WEAK_FORMS[pronunciation.word]?.let { return@mapIndexed it.form(accent, nextStartsWithVowel) }
            transcribeWord(
                pronunciation.word,
                pronunciation.phonemes,
                destress = pronunciation.word in UNSTRESSED_FUNCTION_WORDS,
                accent = accent,
                nextWordStartsWithVowel = nextStartsWithVowel,
            )
        }.joinToString(" ")

    private fun transcribeWord(
        word: String,
        phonemes: List<Phoneme>,
        destress: Boolean,
        accent: Accent = Accent.AMERICAN,
        nextWordStartsWithVowel: Boolean = false,
    ): String {
        if (accent == Accent.BRITISH) {
            // No flapped t in RP ("water" `wˈɔːtɐ`), so the flapping below does not apply.
            val symbols = BritishEnglish.symbols(word, phonemes, nextWordStartsWithVowel).toMutableList()
            reduceI(word, phonemes, symbols, "ɪ")
            return phonemes.indices.joinToString("") { index ->
                if (symbols[index].isEmpty()) return@joinToString ""
                stressMark(phonemes[index], destress) + symbols[index]
            }
        }
        val symbols = phonemes.mapIndexed { index, phoneme ->
            ArpabetToIpa.toIpa(phoneme, isWordInitial = index == 0)
        }.toMutableList()

        for (i in phonemes.indices) {
            val base = phonemes[i].base
            if (base != "T") continue
            val prevIsVowel = phonemes.getOrNull(i - 1)?.base in flappableVowels
            val next = phonemes.getOrNull(i + 1)
            val nextIsUnstressedVowel = next != null &&
                next.base in flappableVowels &&
                (next.stress ?: 0) == 0
            if (prevIsVowel && nextIsUnstressedVowel) symbols[i] = "ɾ"
        }
        // ER before a vowel keeps its r in American too: "arrived" `ɚɹˈaɪvd`, "around" `ɚɹˈaʊnd`
        // (espeak). CMUdict writes no separate R after the ER there.
        for (i in phonemes.indices) {
            if (phonemes[i].base == "ER" && phonemes.getOrNull(i + 1)?.base in flappableVowels) symbols[i] += "ɹ"
        }
        reduceI(word, phonemes, symbols, "ᵻ")

        return phonemes.indices.joinToString("") { index -> stressMark(phonemes[index], destress) + symbols[index] }
    }

    /**
     * The reduced vowel espeak writes in an inflection or a weak prefix: American `ᵻ`, British
     * `ɪ` ("reaches" `ɹˈiːtʃᵻz`/`ɹˈiːtʃɪz`, "recorded" `ɹᵻkˈɔːɹdᵻd`, "deliver" `dᵻlˈɪvɚ`). The
     * American voices were trained on `ᵻ` 140 times over the Detour sentences, and this library
     * never wrote it.
     */
    private fun reduceI(word: String, phonemes: List<Phoneme>, symbols: MutableList<String>, reduced: String) {
        val last = phonemes.lastIndex
        // "-es" after a sibilant, "-ed" after t or d.
        if (last >= 2) {
            val vowel = phonemes[last - 1]
            val unstressed = (vowel.stress ?: 0) == 0 && vowel.base in setOf("AH", "IH")
            val before = phonemes[last - 2].base
            val es = phonemes[last].base == "Z" && before in setOf("S", "Z", "SH", "ZH", "CH", "JH")
            val ed = phonemes[last].base == "D" && before in setOf("T", "D")
            if (unstressed && (es || ed)) symbols[last - 1] = reduced
        }
        // "de-", "re-", "be-" before the stress.
        if (phonemes.size >= 3 && Regex("^(DE|RE|BE)").containsMatchIn(word) &&
            phonemes[0].base in setOf("D", "R", "B")
        ) {
            val vowel = phonemes[1]
            if ((vowel.stress ?: 0) == 0 && vowel.base in setOf("AH", "IH", "IY")) symbols[1] = reduced
        }
    }

    /**
     * espeak's weak forms for the commonest small words, which is what every Piper voice heard
     * for them in running speech ("go to the car" `ɡˌoʊ tə ðə kˈɑːɹ`, "go to an end"
     * `ɡˌoʊ tʊ ɐn ˈɛnd`, "this is your car" `ðɪs ɪz jʊɹ`, British `jɔː`). CMUdict only has their
     * citation forms, so "your" came out `jˈɔːɹ` and "and" `ɐnd`. Read off espeak-ng's own output
     * for both accents (comparison only).
     */
    private class WeakForm(
        val american: String,
        val british: String,
        val americanBeforeVowel: String = american,
        val britishBeforeVowel: String = british,
    ) {
        fun form(accent: Accent, nextStartsWithVowel: Boolean): String = when (accent) {
            Accent.AMERICAN -> if (nextStartsWithVowel) americanBeforeVowel else american
            Accent.BRITISH -> if (nextStartsWithVowel) britishBeforeVowel else british
        }
    }

    private val WEAK_FORMS: Map<String, WeakForm> = mapOf(
        "A" to WeakForm("ɐ", "ɐ"),
        "AN" to WeakForm("ɐn", "ɐn"),
        "THE" to WeakForm("ðə", "ðə", "ðɪ", "ðɪ"),
        "AND" to WeakForm("ænd", "ænd"),
        "TO" to WeakForm("tə", "tə", "tʊ", "tʊ"),
        "OF" to WeakForm("ʌv", "ɒv"),
        "FROM" to WeakForm("fɹʌm", "fɹɒm"),
        "FOR" to WeakForm("fɔːɹ", "fɔː", britishBeforeVowel = "fɔːɹ"),
        "OR" to WeakForm("ɔːɹ", "ɔː", britishBeforeVowel = "ɔːɹ"),
        "ON" to WeakForm("ɔn", "ɒn"),
        "AT" to WeakForm("æt", "æt"),
        "IS" to WeakForm("ɪz", "ɪz"),
        "IT" to WeakForm("ɪt", "ɪt"),
        "THIS" to WeakForm("ðɪs", "ðɪs"),
        "YOU" to WeakForm("juː", "juː"),
        "YOUR" to WeakForm("jʊɹ", "jɔː", britishBeforeVowel = "jɔːɹ"),
        "ARE" to WeakForm("ɑːɹ", "ɑː", britishBeforeVowel = "ɑːɹ"),
        "WAS" to WeakForm("wʌz", "wɒz"),
        "WILL" to WeakForm("wɪl", "wɪl"),
        "BE" to WeakForm("biː", "biː"),
        "HAVE" to WeakForm("hɐv", "hɐv"),
        "BEEN" to WeakForm("bɪn", "bɪn"),
    )

    private fun stressMark(phoneme: Phoneme, destress: Boolean): String =
        if (destress) "" else when (phoneme.stress) {
            1 -> "ˈ"
            2 -> "ˌ"
            else -> ""
        }
}
