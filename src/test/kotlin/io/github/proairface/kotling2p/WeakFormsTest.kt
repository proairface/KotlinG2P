package io.github.proairface.kotling2p

import kotlin.test.Test
import kotlin.test.assertEquals

/** espeak-ng's weak forms and reduced vowels, read off its own output (comparison only). */
class WeakFormsTest {
    private val american = G2P()
    private val british = G2P(accent = Accent.BRITISH)

    @Test
    fun `to and the change before a vowel`() {
        assertEquals("ɡˈoʊ tə ðə kˈɑːɹ", american.toEspeakIpa("go to the car"))
        assertEquals("tʊ ɐn ˈɛnd", american.toEspeakIpa("to an end"))
    }

    @Test
    fun `your is weak and differs by accent`() {
        assertEquals("ðɪs ɪz jʊɹ kˈɑːɹ", american.toEspeakIpa("this is your car"))
        assertEquals("ðɪs ɪz jɔː kˈɑː", british.toEspeakIpa("this is your car"))
    }

    @Test
    fun `reduced i in inflections and weak prefixes`() {
        assertEquals("ɹˈiːtʃᵻz", american.toEspeakIpa("reaches"))
        assertEquals("ɹˈiːtʃɪz", british.toEspeakIpa("reaches"))
        assertEquals("dᵻlˈɪvɚ", american.toEspeakIpa("deliver"))
    }
}
