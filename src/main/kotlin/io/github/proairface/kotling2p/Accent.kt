package io.github.proairface.kotling2p

/**
 * Which English a voice was trained to speak, and so which pronunciation [G2P.toEspeakIpa]
 * writes for it. A Piper voice names this itself: its config's `espeak.voice` is `en-us` for an
 * American voice and `en-gb-x-rp` for a British one (see [forEspeakVoice]).
 *
 * This matters because a voice only knows the symbols and sound patterns it was trained on.
 * Measured over 256 sentences from the Detour app, 41% of words came out identical to what espeak
 * writes for a British voice when this library wrote American English for it, against 60% for an
 * American voice: the British voices heard an American r after vowels, a flapped t ("water"), and
 * `oʊ` where they were trained on `əʊ`.
 */
enum class Accent {
    /** General American, the pronunciation CMUdict itself records. */
    AMERICAN,

    /**
     * Received Pronunciation, as espeak-ng's `en-gb-x-rp` voice writes it: non-rhotic (an r is
     * only said before a vowel), `əʊ`, `ɒ` in LOT words, `ɑː` in the common BATH words, `iə`/`eə`
     * before a lost r, no flapped t. Derived from the American dictionary form by rules, see
     * [BritishEnglish]; not a separate dictionary.
     */
    BRITISH;

    companion object {
        /** The accent for a Piper voice config's `espeak.voice` value; American unless it is a British voice. */
        fun forEspeakVoice(voice: String?): Accent =
            if (voice != null && voice.lowercase().startsWith("en-gb")) BRITISH else AMERICAN
    }
}
