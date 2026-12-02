package io.github.proairface.kotling2p

/**
 * Word stress and sound rules for [DutchG2P] that the letter-to-sound model gets wrong, each read
 * off espeak-ng's own output (comparison only; no espeak data is used). espeak is what the Dutch
 * Piper voices were trained on: their recordings are real speech, labelled with espeak's
 * transcription, so matching espeak, even its quirks, is what makes them sound natural.
 *
 * The model puts the stress on the first full vowel by default, which is right for native words
 * and wrong for the large class of borrowed words with a stressed suffix ("kaNAAL", "teleFOON",
 * "noTItie", "pakKET", "contrOLEren") and for a handful of adverbs ("zoDAT", "vanAF").
 */
internal object DutchStressRules {
    private const val FULL_VOWELS = "aeiouyɛɪɔʏɵœɑøʌ"

    /** Suffixes whose own (last) full vowel carries the stress. */
    private val FINAL_STRESS = Regex("(aal|ale|eel|eem|ief|ieve|oon|ion|teit|eer|eren|eert|eerd|ette|et|etten)$")

    /** -tie/-tië: the vowel just before it is stressed ("locatie" `loːkˈaːtsi`). */
    private val TIE = Regex("(tie|ties|tië|tiën)$")

    /** Adverbs and a few words stressed on their last syllable, checked against espeak one by one. */
    private val LAST_SYLLABLE_WORDS = setOf(
        "zodat", "zolang", "zowel", "zoals", "zodra", "vanaf", "alleen", "meteen", "misschien",
        "rechtdoor", "adres", "vanwege", "apotheek", "magazijn", "bovendien",
    )

    /** True for a word stressed by a whole-word rule, which must not be split into parts first. */
    fun hasOwnStress(word: String): Boolean = word in LAST_SYLLABLE_WORDS

    /** Moves the primary stress in [symbols] where the rules above say it belongs. */
    fun apply(word: String, symbols: List<Pair<String, Int>>): List<Pair<String, Int>> {
        val vowels = symbols.indices.filter { i -> symbols[i].first.any { it in FULL_VOWELS } }
        if (vowels.size < 2) return symbols
        val target = when {
            word in LAST_SYLLABLE_WORDS -> vowels.last()
            TIE.containsMatchIn(word) -> vowels[vowels.size - 2]
            // -et only with a full vowel (pakket, ballet), not a schwa (the model's "-et" in
            // e.g. "vermindert" is rare in these words; a schwa never counts as a full vowel).
            FINAL_STRESS.containsMatchIn(word) -> vowels.last()
            else -> return symbols
        }
        return symbols.mapIndexed { i, (ipa, stress) ->
            ipa to when {
                i == target -> 1
                stress == 1 -> 0
                else -> stress
            }
        }
    }

    /**
     * The secondary stress (`ˌ`) espeak gives a compound's later part: "Keizersgracht"
     * `kˈɛɪzərsɣrˌɑxt`, "voordeur" `vˈɔːrdˌøːr`, "ingang" `ˈɪnɣˌɑŋ`. Without it the voice reads the
     * second part as flat as an unstressed syllable. Over Detour's sentences espeak wrote about
     * 500 of these and this library 16, which the owner heard as lifeless speech.
     */
    fun secondaryOnFirstFullVowel(symbols: List<Pair<String, Int>>): List<Pair<String, Int>> {
        val first = symbols.indexOfFirst { (ipa, _) -> ipa.any { it in FULL_VOWELS } }
        return symbols.mapIndexed { i, (ipa, _) -> ipa to if (i == first) 2 else 0 }
    }

    /**
     * Secondary stress inside a word, where espeak puts it:
     * - before a primary stress that is not on the first full vowel, on that first full vowel
     *   ("telefoon" `tˌeːləfˈoːn`, "reparatie" `rˌeːpaːrˈaːtsi`, "controleren");
     * - after the primary stress, on the first full vowel that follows a schwa syllable
     *   ("levering" `lˈeːvərˌɪŋ`, "handtekening" `hˈɑntəkˌeːnɪŋ`, "afgesloten" `ˈɑfɣəslˌoːtən`).
     * Never next to another stress, so two stressed syllables never touch.
     */
    fun secondary(symbols: List<Pair<String, Int>>): List<Pair<String, Int>> {
        val out = symbols.toMutableList()
        val vowels = out.indices.filter { i -> out[i].first.any { it in FULL_VOWELS || it == 'ə' } }
        val primary = vowels.firstOrNull { out[it].second == 1 } ?: return symbols
        val full = { i: Int -> out[i].first.any { it in FULL_VOWELS } }
        val pos = vowels.indexOf(primary)
        val firstFull = vowels.firstOrNull(full)
        if (firstFull != null && firstFull != primary && vowels.indexOf(firstFull) < pos - 1 && out[firstFull].second == 0) {
            out[firstFull] = out[firstFull].first to 2
        }
        for (k in pos + 2 until vowels.size) {
            val v = vowels[k]
            if (full(v) && !full(vowels[k - 1]) && out.subList(primary + 1, v).none { it.second != 0 }) {
                out[v] = out[v].first to 2
                break
            }
        }
        return out
    }

    /**
     * espeak's sound patterns at the joins inside a word, applied to the finished IPA:
     * "ee" before r is `ɪː` ("keer", "heren"); "voor" is `vɔːr`; the prefix "ge-" is `ɣə`,
     * also after a consonant ("opgenomen", "afgeleverd").
     *
     * ⚠️ Not copied: espeak's `sxr` in "Keizersgracht" and `əŋr` in "Herengracht". Tried, and
     * Whisper on synthesized audio heard both worse ("keizesgacht", "herenracht") with the old
     * Alex and with Ronnie, so matching espeak is not always better; the ear and the test decide.
     */
    fun espeakSounds(word: String, ipa: String): String {
        var out = ipa.replace(Regex("eː(ˈ|ˌ)?r"), "ɪː$1r").replace("eːr", "ɪːr")
        if (word.startsWith("voor")) out = out.replaceFirst(Regex("v([ˈˌ]?)oːr"), "v$1ɔːr")
        out = out.replace(Regex("(^|[^aeiouyɛɪɔʏɵœɑøʌəːˈˌ])([ˈˌ]?)xə"), "$1$2ɣə")
        return out
    }
}
