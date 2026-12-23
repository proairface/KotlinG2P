package io.github.proairface.kotling2p

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class G2PTest {

    private val g2p = G2P()

    @Test
    fun usesTheDictionaryForKnownWords() {
        val result = g2p.toPhonemes("hello")
        assertEquals(1, result.size)
        assertEquals(PronunciationSource.DICTIONARY, result.single().source)
        assertTrue(result.single().phonemes.isNotEmpty())
    }

    @Test
    fun fallsBackToTheModelForUnknownWordsRatherThanFailing() {
        val result = g2p.toPhonemes("zjorvik")
        assertEquals(1, result.size)
        assertEquals(PronunciationSource.LETTER_TO_SOUND, result.single().source)
        assertTrue(result.single().phonemes.isNotEmpty())
    }

    @Test
    fun handlesAFullAddressLikeString() {
        val result = g2p.toPhonemes("221B Baker St")
        assertTrue(result.isNotEmpty())
        assertTrue(result.all { it.phonemes.isNotEmpty() })
    }

    @Test
    fun `a decimal is no sentence end and a road number is said`() {
        val g2p = G2P()
        assertEquals(g2p.toEspeakIpa("one point five kilometers."), g2p.toEspeakIpa("1.5 kilometers."))
        assertEquals(g2p.toEspeakIpa("onto M twenty five, B four."), g2p.toEspeakIpa("onto M25, B4."))
        assertTrue("ˈeɪ" in g2p.toEspeakIpa("the A2"), g2p.toEspeakIpa("the A2"))
    }
}
