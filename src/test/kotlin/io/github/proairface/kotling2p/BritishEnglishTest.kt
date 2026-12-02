package io.github.proairface.kotling2p

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The British (RP) symbols a British Piper voice was trained on, each expectation read off
 * espeak-ng's `en-gb-x-rp` output for the same word (comparison only).
 */
class BritishEnglishTest {
    private val british = G2P(accent = Accent.BRITISH)
    private val american = G2P()

    @Test
    fun `an r after a vowel is silent unless a vowel follows`() {
        assertEquals("kˈɑː", british.toEspeakIpa("car"))
        assertEquals("ðə kˈɑːɹ ɪz hˈiə", british.toEspeakIpa("the car is here"))
        assertEquals("wˈɔːtɐ", british.toEspeakIpa("water"))
    }

    @Test
    fun `no linking r across a comma`() {
        assertTrue(british.toEspeakIpa("here, near").startsWith("hˈiə,"))
    }

    @Test
    fun `goat, lot and bath vowels`() {
        assertEquals("ɡˈəʊ", british.toEspeakIpa("go"))
        assertEquals("stˈɒp", british.toEspeakIpa("stop"))
        assertEquals("lˈɒŋ", british.toEspeakIpa("long"))
        assertEquals("ˈɑːftɐ", british.toEspeakIpa("after"))
        assertEquals("lˈɑːst", british.toEspeakIpa("last"))
        assertEquals("ɡˈæs", british.toEspeakIpa("gas"))
        assertEquals("fˈɑːðɐ", british.toEspeakIpa("father"))
        assertEquals("kˈɔːt", british.toEspeakIpa("caught"))
    }

    @Test
    fun `centring diphthongs before a lost r`() {
        assertEquals("ðˈeə", british.toEspeakIpa("there"))
        assertEquals("ʃˈɔː", british.toEspeakIpa("sure"))
        assertEquals("ˈeəɹiə", british.toEspeakIpa("area"))
        assertEquals("vˈɛɹɪ", british.toEspeakIpa("very"))
    }

    @Test
    fun `no flapped t and no American r-coloured vowel`() {
        val ipa = british.toEspeakIpa("the water is better here")
        assertFalse('ɾ' in ipa || 'ɚ' in ipa, ipa)
        assertTrue('ɾ' in american.toEspeakIpa("water"))
    }

    @Test
    fun `accent follows the voice's own espeak voice`() {
        assertEquals(Accent.BRITISH, Accent.forEspeakVoice("en-gb-x-rp"))
        assertEquals(Accent.AMERICAN, Accent.forEspeakVoice("en-us"))
        assertEquals(Accent.AMERICAN, Accent.forEspeakVoice(null))
    }

    @Test
    fun `the r after ER is said before a vowel`() {
        // "arrived" is ER0 AY1 V D in CMUdict, with no separate R. The British voices heard
        // "uh-aived" and said "hived" until the r was written, as espeak writes it.
        assertEquals("ɐɹˈaɪvd", british.toEspeakIpa("arrived"))
        assertEquals("ɐɹˈaʊnd", british.toEspeakIpa("around"))
        assertEquals("ɚɹˈaɪvd", american.toEspeakIpa("arrived"))
        assertEquals("wˈɔːtɐ", british.toEspeakIpa("water"))
    }
}
