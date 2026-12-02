package io.github.proairface.kotling2p


/**
 * EXPERIMENTAL. Espeak-free Dutch grapheme-to-phoneme, built the same way [G2P] was for
 * English — a letter-to-sound model trained on a real pronunciation dictionary, zero espeak-ng
 * anywhere in the training data or the runtime path — but far less mature. Read this whole doc
 * comment before using it; it is not a drop-in Dutch equivalent of [G2P] yet.
 *
 * ### What this is built from
 *
 * The dictionary is [WikiPron](https://github.com/CUNY-CL/wikipron)'s Dutch export (mined from
 * Wiktionary, CC-BY-SA/GFDL like Wiktionary itself), not CMUdict-equivalent CELEX data (not
 * freely licensed) and not espeak-ng's own output. WikiPron carries no stress marks at all and,
 * for a full quarter of its Dutch entries, lists the SAME word with conflicting pronunciations
 * (mostly the well-known "-en" verb-ending alternation, e.g. "aanbakken" scraped as both
 * `aːnbɑkə` and `aːnbɑkən`) — both cleaned up in `trainer/dutch/prepare_corpus.py`, along with a
 * hand-verified override list for a small number of extremely common words the model doesn't
 * reliably get right on its own (see [KNOWN_WORDS] below). See that script's own comments for
 * the full account of what was found and fixed, including several instances of WikiPron simply
 * having picked the wrong regional/spurious variant for common words (e.g. Dutch numbers).
 *
 * ### The one real, unsolved problem: compound stress
 *
 * Primary stress defaults to a word's first non-schwa vowel — fine for simple words, wrong for
 * genuine compounds, where stress depends on where the word's meaningful parts begin, not on
 * syllable position. Confirmed directly: "kerkstraat" and "aangekomen" have the same vowel
 * count but completely different real stress patterns, and even the same name stresses
 * differently depending on what follows it ("Julianastraat" stresses the middle, "Julianaplein"
 * stresses the front — checked against espeak-ng's own output, for verification only, never as
 * training data). A rule that tried "stress every non-schwa vowel as secondary" was tried and
 * rejected by ear: it fixed short words like "aangekomen" but badly over-stressed longer ones.
 * (What does work, and is in now, is the narrower pattern espeak itself uses: one secondary
 * stress on a compound's later part, and inside a word only where [DutchStressRules.secondary]
 * says so. The owner heard the version without it as lifeless.)
 * There is no reliable rule-based fix for this without real compound-boundary knowledge, which
 * this class does not have. [KNOWN_WORDS] patches specific words that were checked by ear; it is
 * not a general solution. **Any address or place name this class hasn't seen before is a
 * plausible source of a wrong stress placement.**
 *
 * ### What IS solid, and checked by ear across a real, growing test set
 *
 * - Word-final "-en" cleaned up (schwa vs. full form no longer arbitrary).
 * - A handful of homograph-like function words ("een" the article vs. "een" the number,
 *   "het"/"er" reduced vs. citation forms) fixed with exact overrides — see [KNOWN_WORDS].
 * - Sentence assembly destresses closed-class function words ([UNSTRESSED_FUNCTION_WORDS]) and
 *   preserves sentence-ending punctuation as a real pause cue — without both of these, a
 *   multi-word sentence reads as a flat, evenly-paused list of words instead of a fluent
 *   sentence, which is not obvious from single-word testing alone.
 * - Numbers ("263", "123a", "2e", "12,5") are spelled out by [DutchNumbers] in the shape
 *   espeak-ng gives them, and a comma, colon or semicolon inside a sentence is kept as a pause
 *   cue like a sentence end. Before this, digits vanished from the spoken sentence and every
 *   clause ran into the next; confirmed by Whisper transcribing synthesized audio before and
 *   after ("Over meter links af" became "Over 300 meter linksaf").
 * - The function-word list was measured against espeak-ng over 269 real Detour sentences
 *   (comparison only): auxiliaries, pronouns and a few adverbs ("is", "wordt", "die", "niet")
 *   lose their stress inside a clause, "niet" and a few prepositions keep it right before a
 *   pause, and "over", "af" and "langs" keep theirs. Word-level stress placement went from 85%
 *   to 99% agreement with espeak on a separate set of 18 sentences. Also fixed on the way: the
 *   model sometimes predicted no stress at all ("vertrekken"), now caught by [ensureStress].
 * - The offglide symbols in the WikiPron-derived phoneme inventory (`i̯`, `u̯`, `y̯`) use a
 *   different Unicode encoding (a combining diacritic) than what actual espeak-trained Piper
 *   voices expect (plain `ɪ`, `ʊ`, `y`) — this was silently corrupting diphthongs in words like
 *   "nieuwendijk" (dropped final consonants, an extra glide-like sound) until the phoneme map
 *   was corrected; see `dutch-phoneme-map.tsv`.
 * - **Compound primary-stress boundaries**, for the specific case that matters most for a
 *   routing app: street/place-name compounds ("Kerkstraat", "Julianalaan"). [DutchCompoundSegmenter]
 *   finds the real-word split (dictionary-backed, against a bundled OpenTaal wordlist) and gives
 *   ONLY one constituent its primary stress; every other constituent gets a secondary stress on
 *   its first full vowel, as espeak writes it ("Kerkstraat" `kˈɛrkstrˌaːt`). Which
 *   constituent is normally the first (the regular rule), but the segmenter knows one real,
 *   sourced exception: place names ending in -dam/-meer/-veen/-waard are stressed on the LAST
 *   constituent instead (Amsterdám, Rotterdám, Heerenvéén — confirmed against ANS 1.6.5.1 "De
 *   klemtoon in nominale samenstellingen" §11a, revised by Geert Booij, and cross-checked against
 *   real Wiktionary IPA for Amsterdam/Rotterdam), while -dorp/-drecht place names take the regular
 *   first-constituent stress (§11b). A small, individually hand-verified [NAME_STRESS_OVERRIDES]
 *   table covers opaque proper names whose internal stress the default heuristic gets wrong —
 *   three entries so far (juliana, beatrix, wilhelmina), added only after confirming each
 *   actually needs it. Cross-checked against real Wiktionary IPA where available, which caught a
 *   real mistake: the "beatrix" entry was first verified against espeak-ng's own output alone,
 *   which turned out to itself be wrong for this specific name (see that entry's own comment) —
 *   espeak-ng is a rule-based G2P system too, not a ground-truth pronunciation dictionary, and
 *   apparently gets proper names wrong sometimes just like this project's own model does. None of
 *   this generalizes beyond what it's specifically been checked against; any address outside
 *   these curated lists remains a plausible source of wrong stress, same caveat as above, just
 *   narrower in scope now.
 *
 * None of this has been tried on-device, only through a desktop `onnxruntime` harness against
 * the real `nl_NL-pim-medium` Piper voice (CC0) — same caveat [G2P]'s own English pipeline had
 * before its on-device verification. No dictionary lookup exists for Dutch (unlike [CmuDict] for
 * English) — every word goes through the letter-to-sound model or [KNOWN_WORDS].
 *
 * @see G2P for the mature, dictionary-backed English equivalent this is modeled on.
 */
class DutchG2P(
    private val model: LtsModel = loadBundledModel(),
    private val tokenToIpa: Map<String, String> = loadBundledPhonemeMap(),
    private val compoundDictionary: Set<String> = loadBundledWordlist(),
) {

    /**
     * Espeak-style IPA transcription for [text], ready for a Piper-trained Dutch voice's phoneme
     * vocabulary — same convention as [G2P.toEspeakIpa]. Punctuation that marks a pause
     * (`,:;.!?`) is preserved as a literal character attached to the word before it, the way
     * `piper_phonemize` emits it: the target voice's vocabulary has those symbols, and dropping
     * them makes a sentence read as one breathless run with no pause at a comma or a boundary.
     * Numbers are spelled out by [DutchNumbers] ("Keizersgracht 123a" used to lose its number
     * entirely). A hyphen separates words ("Noord-Holland"); any other character is dropped.
     */
    fun toEspeakIpa(text: String): String {
        val out = StringBuilder()
        val tokens = TOKEN.findAll(text.lowercase()).toList()
        tokens.forEachIndexed { index, token ->
            val (number, suffix, word, punctuation) = token.destructured
            when {
                punctuation.isNotEmpty() -> if (out.isNotEmpty()) out.append(punctuation)
                number.isNotEmpty() -> DutchNumbers.spell(number, suffix).forEach { appendWord(out, DutchNumbers.render(it)) }
                else -> word.trim('\'', '’').takeIf { it.isNotEmpty() }?.let {
                    // A few function words keep their stress as the last word before a pause:
                    // espeak says "werkt nu nˈit." and "stel je in Android ˈɪn.", but "bij u." and
                    // "zodra het kan." stay unstressed.
                    val clauseFinal = tokens.getOrNull(index + 1)?.groupValues?.get(4)?.isNotEmpty() ?: true
                    appendWord(out, transcribeWord(it, clauseFinal))
                }
            }
        }
        return fixDiphthongNucleus(out.toString())
    }

    private fun appendWord(out: StringBuilder, ipa: String) {
        if (ipa.isEmpty()) return
        if (out.isNotEmpty()) out.append(' ')
        out.append(ipa)
    }

    private fun transcribeWord(word: String, clauseFinal: Boolean = false): String {
        val destress = word in UNSTRESSED_FUNCTION_WORDS && !(clauseFinal && word in STRESSED_BEFORE_PAUSE)
        val symbols = KNOWN_WORDS[word] ?: DutchStressRules.secondary(transcribeCompoundAware(word))
        return DutchStressRules.espeakSounds(word, render(if (destress) symbols.map { (ipa, _) -> ipa to 0 } else symbols))
    }

    private fun render(symbols: List<Pair<String, Int>>): String =
        symbols.joinToString("") { (ipa, stress) ->
            when (stress) {
                1 -> "ˈ"
                2 -> "ˌ"
                else -> ""
            } + ipa
        }

    /**
     * Splits [word] into real-word constituents via [DutchCompoundSegmenter] when it's not a
     * [KNOWN_WORDS] entry. A genuine split (2+ constituents) keeps only ONE constituent's own
     * stress as the word's primary stress, after [DutchStressRules.apply] has run on each part on
     * its own, and gives every other constituent a secondary stress. Which constituent that is
     * comes from the segmenter: the
     * FIRST one by default (Booij: main stress falls on the first constituent in most cases), but
     * the LAST one for the small class of place names the segmenter knows takes reversed stress
     * (ANS 1.6.5.1's -dam/-meer/-veen/-waard rule — see [DutchCompoundSegmenter]). No split found
     * (the segmenter returns the word unchanged) falls back to the existing single-word behavior.
     */
    private fun transcribeCompoundAware(word: String): List<Pair<String, Int>> {
        // A word with its own stress rule ("rechtdoor", "magazijn") is taken whole: splitting it
        // would hand the stress to its first part.
        if (DutchStressRules.hasOwnStress(word)) return DutchStressRules.apply(word, predictOrOverride(word))
        val segmentation = DutchCompoundSegmenter.segment(word, compoundDictionary)
        if (segmentation.constituents.size < 2) return DutchStressRules.apply(word, predictOrOverride(word))

        // The stress rules run per part, so "telefoon" in "telefoonnummer" and "distributie" in
        // "distributiecentrum" get their own suffix stress (teleFOONnummer, distriBUtiecentrum).
        val parts = segmentation.constituents.map { DutchStressRules.apply(it, predictOrOverride(it)) }
        // A constituent with nothing to stress ("ver", "ge", "be": only a schwa) can't carry the
        // word's stress, so it passes to the next one. Without this, "vertrekken" split as
        // ver+trekken came out with no stressed syllable at all.
        val primary = (segmentation.primaryStressIndex until parts.size)
            .firstOrNull { i -> parts[i].any { (_, stress) -> stress == 1 } }
            ?: segmentation.primaryStressIndex
        val stressed = parts.mapIndexed { index, symbols ->
            if (index == primary) symbols else DutchStressRules.secondaryOnFirstFullVowel(symbols)
        }
        // The same consonant on both sides of a join is said once: "handtekening" `hˈɑntˌeːkənɪŋ`,
        // "telefoonnummer" `...fˈoːnɵmər`, as espeak and every speaker do.
        val out = stressed.first().toMutableList()
        for (next in stressed.drop(1)) {
            val joined = out.lastOrNull()?.first
            if (joined != null && joined == next.firstOrNull()?.first && joined.none { it in FULL_VOWELS || it == 'ə' }) {
                out.removeAt(out.lastIndex)
            }
            out += next
        }
        return out
    }

    private fun predictOrOverride(constituent: String): List<Pair<String, Int>> =
        // Inside a compound "een" is the number ("eenrichtingsweg" `ˈeːnrɪxtɪŋsʋɛx`), never the article.
        (if (constituent == "een") listOf("eː" to 1, "n" to 0) else null)
            ?: NAME_STRESS_OVERRIDES[constituent] ?: ensureStress(model.predict(constituent).map { phoneme ->
            val ipa = tokenToIpa[phoneme.base]
                ?: error("unknown token '${phoneme.base}' for constituent '$constituent' — the model and phoneme map are out of sync")
            ipa to (phoneme.stress ?: 0)
        })

    /**
     * The model now and then predicts no stress anywhere in a word: "vertrekken", "verschijnt",
     * "gesproken" all came out flat, which espeak (and any Dutch speaker) never does. Such a word
     * gets the same rule its training labels were made with (`prepare_corpus.py`, point 4):
     * primary stress on the first vowel that isn't a schwa. A word with only schwas ("ver",
     * "ge") stays unstressed, which is what lets a compound pass its stress on.
     */
    private fun ensureStress(symbols: List<Pair<String, Int>>): List<Pair<String, Int>> {
        if (symbols.any { (_, stress) -> stress == 1 }) return symbols
        val first = symbols.indexOfFirst { (ipa, _) -> ipa.any { it in FULL_VOWELS } }
        if (first < 0) return symbols
        return symbols.mapIndexed { i, (ipa, stress) -> ipa to if (i == first) 1 else stress }
    }

    // WikiPron's "ɑu̯" diphthong (koud, rauw, nou...) uses a different NUCLEUS vowel than what
    // espeak/Piper actually use for the same sound (ʌʊ, confirmed against real espeak output for
    // verification only) -- not just an offglide notation difference like the other three, so it
    // needs its own substring fix rather than a phoneme-map remap (ɑ is correct on its own
    // everywhere else, e.g. "kat").
    private fun fixDiphthongNucleus(ipa: String): String = ipa.replace("ɑʊ", "ʌʊ")
        // "nieuwe", "uw", "waarschuwen": espeak (what the voices were trained on) writes the w
        // after i or y as a plain w, never as ʋ or the ʊ offglide WikiPron uses.
        .replace(Regex("([iy]ː?)[ʋʊ]"), "$1w")

    companion object {
        /**
         * One token: a number with any letters written straight after it ("123a", "2e"), a word
         * (letters and apostrophes, so "auto's" stays one word), or one pause mark. The number
         * alternative comes first so "1.234" and "12,5" are not cut at their separator.
         */
        private val TOKEN = Regex("""(${DutchNumbers.TOKEN.pattern})(\p{L}*)|([\p{L}'’]+)|([,:;.!?])""")

        private const val FULL_VOWELS = "aeiouyɛɪɔʏɵœɑøʌ"

        private const val MODEL_RESOURCE_PATH = "lts/dutch-model.bin"
        private const val PHONEME_MAP_RESOURCE_PATH = "lts/dutch-phoneme-map.tsv"
        private const val WORDLIST_RESOURCE_PATH = "lts/dutch-wordlist.txt"

        private fun loadBundledModel(): LtsModel {
            return LtsModel.read(BundledResources.bytes(MODEL_RESOURCE_PATH))
        }

        /** Plain newline-separated text, not a serialized set — see [loadBundledPhonemeMap]'s
         * own note on why this library avoids a real parser dependency for flat data. Backs
         * [DutchCompoundSegmenter]; see that class's doc comment for the data source and license
         * (OpenTaal, dual Revised-BSD/CC-BY-3.0) and `trainer/dutch/prepare_wordlist.py` for how
         * it was filtered down from OpenTaal's raw ~414k-entry list. */
        private fun loadBundledWordlist(): Set<String> {
            return BundledResources.bytes(WORDLIST_RESOURCE_PATH).decodeToString()
                .lineSequence().filter { it.isNotBlank() }.toHashSet()
        }

        /** Plain "token\tipa" lines, not JSON — this library has no runtime dependencies and a
         * flat map needs no real parser to earn one. Tokens are short ASCII placeholders (not
         * single characters) interned during training — see `trainer/dutch/prepare_corpus.py`. */
        private fun loadBundledPhonemeMap(): Map<String, String> {
            return BundledResources.bytes(PHONEME_MAP_RESOURCE_PATH).decodeToString()
                .lineSequence().filter { it.isNotBlank() }.associate { line ->
                    val (token, ipa) = line.split('\t', limit = 2)
                    token to ipa
                }
        }

        /**
         * A handful of extremely common Dutch words where the trained model either mispredicts
         * outright or doesn't reliably reproduce its own training label at decode time (beam
         * search across a tree ensemble can drift from a single ground-truth example, especially
         * for short high-frequency words). Bypassing prediction entirely for these guarantees the
         * fix holds. Each entry is (IPA symbol, stress digit: 0 none, 1 primary, 2 secondary).
         * Checked against real espeak-ng output for verification only, never used as training
         * data or bundled anywhere.
         */
        internal val KNOWN_WORDS: Map<String, List<Pair<String, Int>>> = mapOf(
            "een" to listOf("ə" to 0, "n" to 0),                     // the article, not the number (/eːn/)
            "en" to listOf("ɛ" to 0, "n" to 0),                      // espeak's weak form; the model gave `ən`
            "het" to listOf("h" to 0, "ə" to 0, "t" to 0),           // the normal weak form
            "er" to listOf("ə" to 0, "r" to 0),                      // the normal weak form
            "twaalf" to listOf("t" to 0, "ʋ" to 0, "aː" to 1, "l" to 0, "f" to 0),
            "elf" to listOf("ɛ" to 1, "l" to 0, "f" to 0),
            "zeven" to listOf("z" to 0, "eː" to 1, "v" to 0, "ə" to 0, "n" to 0),
            "dertig" to listOf("d" to 0, "ɛ" to 1, "r" to 0, "t" to 0, "ə" to 0, "x" to 0),
            "veertig" to listOf("v" to 0, "eː" to 1, "r" to 0, "t" to 0, "ə" to 0, "x" to 0),
            "vijftig" to listOf("v" to 0, "ɛ" to 1, "ɪ" to 0, "f" to 0, "t" to 0, "ə" to 0, "x" to 0),
            "zestig" to listOf("z" to 0, "ɛ" to 1, "s" to 0, "t" to 0, "ə" to 0, "x" to 0),
            "zeventig" to listOf("z" to 0, "eː" to 1, "v" to 0, "ə" to 0, "n" to 0, "t" to 0, "ə" to 0, "x" to 0),
            // Real Dutch stresses both syllables here (confirmed against espeak, verification
            // only); the model's single-primary-stress-only default can't produce the secondary.
            "aangekomen" to listOf(
                "aː" to 1, "n" to 0, "ɣ" to 0, "ə" to 0, "k" to 0, "oː" to 2, "m" to 0, "ə" to 0, "n" to 0,
            ),
        )

        /**
         * Hand-verified overrides for opaque proper names whose internal stress
         * [DutchCompoundSegmenter]'s default per-constituent heuristic (first non-schwa vowel)
         * gets wrong. Checked individually — each entry here was confirmed to actually need one;
         * several other candidate names (Maxima, Willem, Alexander, Emma) were checked and found
         * to already stress correctly under the default heuristic, so they're deliberately
         * absent. Reusable across every compound using that name (e.g. "julianalaan",
         * "julianaplein", "julianastraat" all reuse this "juliana" entry) — a real generalization
         * over patching each compound individually the way [KNOWN_WORDS] does.
         *
         * Cross-checked against real Wiktionary IPA (not just espeak-ng — see the "beatrix" entry
         * below for why that mattered) where an entry exists: "juliana" (`/ˌjy.liˈaː.naː/`) and
         * "wilhelmina" (`/ˌʋɪl.ɦɛlˈmi.naː/`, its "ɦ" canonicalized to "h" like everywhere else in
         * this pipeline — see `prepare_corpus.py`) both matched exactly.
         */
        internal val NAME_STRESS_OVERRIDES: Map<String, List<Pair<String, Int>>> = mapOf(
            "juliana" to listOf("j" to 0, "y" to 2, "l" to 0, "i" to 0, "aː" to 1, "n" to 0, "aː" to 0),
            // Originally verified against espeak-ng's output alone (bəˈɑtrɪks — schwa-reduced
            // first syllable, stress on the second). Real Wiktionary IPA disagrees on both counts:
            // /ˈbeː.aː.trɪks/ — full, unreduced vowels in both of the first two syllables (a
            // formal/Latinate name resisting the ordinary schwa-reduction a rule-based G2P
            // system like espeak-ng would default to), with primary stress on the FIRST syllable,
            // not the second. espeak-ng's own Dutch letter-to-sound rules got this specific name
            // wrong; this override now follows Wiktionary instead.
            "beatrix" to listOf("b" to 0, "eː" to 1, "aː" to 0, "t" to 0, "r" to 0, "ɪ" to 0, "k" to 0, "s" to 0),
            "wilhelmina" to listOf(
                "ʋ" to 0, "ɪ" to 2, "l" to 0, "h" to 0, "ɛ" to 0, "l" to 0, "m" to 0, "i" to 1, "n" to 0, "aː" to 0,
            ),
        )

        /**
         * Closed-class Dutch function words — articles, common prepositions, conjunctions, and
         * already-reduced weak-form pronouns — normally unstressed in a fluent sentence. Every
         * word getting its own stress makes a short phrase sound fine but a longer sentence sound
         * like a word-by-word list; this is the connected-speech phenomenon English has for
         * "a/the/and/of/to".
         */
        internal val UNSTRESSED_FUNCTION_WORDS: Set<String> = setOf(
            "een", "het", "de",
            "aan", "bij", "in", "op", "om", "naar", "van", "voor", "met", "door", "uit", "tot", "na",
            "en", "of", "maar", "want", "dat", "als",
            "je", "ze", "we", "me", "u", "uw", "ik", "hij", "zich",
            "te",
            // Measured against espeak-ng over Detour's own Dutch sentences (269 of them, for
            // comparison only): espeak never stresses these mid-sentence, and stressing every one
            // is what made a long instruction sound like a list of separate words.
            "die", "deze", "dit", "wat",
            "is", "zijn", "ben", "bent", "wordt", "worden", "heeft", "hebt", "hebben", "kan", "kunt", "kon",
            "niet", "niets", "ook", "zo", "dus",
        )

        /** The [UNSTRESSED_FUNCTION_WORDS] that espeak does stress as the last word of a clause. */
        private val STRESSED_BEFORE_PAUSE: Set<String> = setOf("niet", "in", "op", "aan", "uit", "door", "om", "bij")
    }
}
