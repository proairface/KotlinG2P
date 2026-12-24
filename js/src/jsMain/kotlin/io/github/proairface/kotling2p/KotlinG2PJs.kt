@file:OptIn(ExperimentalJsExport::class)

package io.github.proairface.kotling2p

import org.khronos.webgl.Int8Array

/*
 * The JavaScript entry points. Same phonemizers as on the JVM, same output: the build compiles
 * the library's own sources unchanged (see build.gradle.kts).
 */

/** The data files [EnglishPhonemizer] needs, relative to the library's resources folder. */
@JsExport
fun englishResources(): Array<String> = arrayOf("cmudict/cmudict.dict", "lts/model.bin")

/** The data files [DutchPhonemizer] needs. */
@JsExport
fun dutchResources(): Array<String> = arrayOf("lts/dutch-model.bin", "lts/dutch-phoneme-map.tsv", "lts/dutch-wordlist.txt")

/** Hands one data file's bytes to the library; call for every path above before phonemizing. */
@JsExport
fun provideResource(path: String, bytes: Int8Array) {
    // A Kotlin/JS ByteArray *is* an Int8Array at run time, so this is no copy.
    BundledResources.provide(path, bytes.unsafeCast<ByteArray>())
}

/** [G2P.toEspeakIpa]: English text to the espeak-style IPA a Piper voice was trained on. */
@JsExport
class EnglishPhonemizer(british: Boolean = false) {
    // A plain flag rather than the Accent enum: an exported constructor takes JS primitives.
    private val g2p = G2P(accent = if (british) Accent.BRITISH else Accent.AMERICAN)
    fun toEspeakIpa(text: String): String = g2p.toEspeakIpa(text)
}

/** [DutchG2P.toEspeakIpa]. */
@JsExport
class DutchPhonemizer {
    private val g2p = DutchG2P()
    fun toEspeakIpa(text: String): String = g2p.toEspeakIpa(text)
}

/** The languages read by rule ("es", "it", "de", "fr", "cs", "pt", "ro", "bg", "sv", "sk", "fi", "el", "pl", "hu", "uk"), which need no data files. */
@JsExport
class RulePhonemizer(language: String) {
    private val speak: (String) -> String = when (language) {
        "es" -> SpanishG2P()::toEspeakIpa
        "it" -> ItalianG2P()::toEspeakIpa
        "pl" -> PolishG2P()::toEspeakIpa
        "ro" -> RomanianG2P()::toEspeakIpa
        "bg" -> BulgarianG2P()::toEspeakIpa
        "sv" -> SwedishG2P()::toEspeakIpa
        "cs" -> CzechG2P()::toEspeakIpa
        "el" -> GreekG2P()::toEspeakIpa
        "sk" -> SlovakG2P()::toEspeakIpa
        "fi" -> FinnishG2P()::toEspeakIpa
        "pt" -> PortugueseG2P()::toEspeakIpa
        "de" -> GermanG2P()::toEspeakIpa
        "fr" -> FrenchG2P()::toEspeakIpa
        "hu" -> HungarianG2P()::toEspeakIpa
        "uk" -> UkrainianText()::toEspeakIpa
        else -> error("No rules for $language")
    }
    fun toEspeakIpa(text: String): String = speak(text)
}
