package io.github.proairface.kotling2p

import kotlin.test.Test
import kotlin.test.assertEquals

class TextNormalizerTest {

    @Test
    fun expandsStreetAbbreviations() {
        assertEquals(listOf("MAIN", "STREET"), TextNormalizer.tokenize("Main St"))
    }

    @Test
    fun expandsDirectionalAbbreviations() {
        assertEquals(listOf("NORTHEAST", "MAIN", "STREET"), TextNormalizer.tokenize("NE Main St"))
    }

    @Test
    fun spellsOutCardinalNumbers() {
        assertEquals(listOf("ONE", "HUNDRED", "TWENTY", "THREE"), TextNormalizer.tokenize("123"))
    }

    @Test
    fun spellsOutOrdinalNumbers() {
        assertEquals(listOf("TWENTY", "FIRST"), TextNormalizer.tokenize("21st"))
        assertEquals(listOf("THIRD"), TextNormalizer.tokenize("3rd"))
    }

    @Test
    fun expandsUnitNumberSigns() {
        assertEquals(listOf("APARTMENT", "NUMBER", "FOUR"), TextNormalizer.tokenize("Apt #4"))
    }

    @Test
    fun splitsNumberAndLetterSuffix() {
        assertEquals(listOf("TWO", "HUNDRED", "TWENTY", "ONE", "B"), TextNormalizer.tokenize("221B"))
    }

    @Test
    fun stripsSurroundingPunctuation() {
        assertEquals(listOf("MAIN", "STREET"), TextNormalizer.tokenize("Main St."))
    }

    @Test
    fun `reads road numbers and decimals whole`() {
        assertEquals(listOf("ONTO", "M", "TWENTY", "FIVE"), TextNormalizer.tokenize("onto M25"))
        assertEquals(listOf("I", "NINETY", "FIVE"), TextNormalizer.tokenize("I-95"))
        assertEquals(listOf("AY", "TWO"), TextNormalizer.tokenize("A2"))
        assertEquals(listOf("TWELVE", "AY"), TextNormalizer.tokenize("12A"))
        assertEquals(listOf("U", "S", "ONE", "OH", "ONE"), TextNormalizer.tokenize("US 101"))
        assertEquals(listOf("AY", "FIVE", "OH", "SIX", "THREE"), TextNormalizer.tokenize("A5063"))
        assertEquals(listOf("ONE", "POINT", "FIVE", "MILES"), TextNormalizer.tokenize("1.5 miles"))
        assertEquals(TextNormalizer.tokenize("1500 feet"), TextNormalizer.tokenize("1,500 feet"))
        assertEquals(listOf("TELL", "US"), TextNormalizer.tokenize("Tell us"))
    }
}
