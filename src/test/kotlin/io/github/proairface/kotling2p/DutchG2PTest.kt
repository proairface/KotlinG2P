package io.github.proairface.kotling2p

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * EXPERIMENTAL — see [DutchG2P]'s own doc comment. These are not the same kind of golden-output
 * tests [io.github.proairface.kotling2p] has for English (verified against real espeak-ng
 * output systematically); they cover only the specific regressions and fixes found and checked
 * by ear during development of this Dutch path. [DutchCompoundSegmenter] gives street/place-name
 * compounds first-constituent primary stress (see the tests below), but this covers only that
 * specific case — an arbitrary compound or proper name not in [DutchG2P.KNOWN_WORDS] or
 * [DutchG2P.NAME_STRESS_OVERRIDES] is still not expected to be reliably correct, and secondary
 * stress on trailing constituents is deliberately not attempted at all — see the class doc
 * comment.
 */
class DutchG2PTest {

    private val g2p = DutchG2P()

    @Test
    fun `een defaults to the article, not the number`() {
        // "een" the article is /ən/ (reduced); "een" the number one is /eːn/. Both are real
        // WikiPron entries for the same spelling, and this is the article -- the far more
        // common reading in ordinary sentences, and what a canonicalization rule that prefers
        // the fuller variant would otherwise get backwards.
        assertEquals("ən", g2p.toEspeakIpa("een"))
    }

    @Test
    fun `common function words are destressed in a sentence`() {
        // Every word getting its own stress mark makes a short phrase sound fine but a longer
        // sentence sound like a word-by-word list. "een" and "af" should carry no stress marker
        // here; "wachten" (the content word) should.
        val ipa = g2p.toEspeakIpa("we moeten nog even wachten")
        assertFalse(ipa.contains("ˈʋə")) // "we" un-stressed
    }

    @Test
    fun `sentence-ending punctuation is preserved as a pause cue`() {
        val ipa = g2p.toEspeakIpa("je bent aangekomen.")
        assertTrue(ipa.endsWith("."))
    }

    @Test
    fun `aangekomen carries its real primary and secondary stress`() {
        // Confirmed against real espeak-ng output (verification only): aːnɣəkˌoːmən.
        assertEquals("ˈaːnɣəkˌoːmən", g2p.toEspeakIpa("aangekomen"))
    }

    @Test
    fun `numbers use the standard voicing, not WikiPron's devoiced scrape variant`() {
        assertEquals("zˈɛstəx", g2p.toEspeakIpa("zestig"))
        assertEquals("tʋˈaːlf", g2p.toEspeakIpa("twaalf"))
    }

    @Test
    fun `diphthong offglides use the plain espeak-compatible symbols`() {
        // Not the combining-diacritic WikiPron notation (i̯) -- see the class doc comment's
        // "offglide symbol encoding" point. This word has no dictionary/known-word entry, so it
        // exercises the letter-to-sound model's own phoneme-map lookup.
        val ipa = g2p.toEspeakIpa("tijd")
        assertFalse(ipa.contains("i̯"))
    }

    @Test
    fun `a plain street-name compound stresses only its first constituent`() {
        // "kerkstraat" = kerk + straat: primary stress belongs on "kerk", and "straat" should
        // carry none -- without the segmenter, the old default (first non-schwa vowel of the
        // whole unsplit word) got this right by accident; this exercises the real split.
        assertEquals("kˈɛrkstrˌaːt", g2p.toEspeakIpa("kerkstraat"))
    }

    @Test
    fun `an opaque proper name keeps its own internal stress across every compound using it`() {
        // "juliana" needs a hand-verified override ([DutchG2P.NAME_STRESS_OVERRIDES]) since the
        // default heuristic gets its internal stress wrong; the same override must apply no
        // matter which street/place suffix follows it, and the suffix itself stays unstressed.
        assertEquals("jˌyliˈaːnaːlˌaːn", g2p.toEspeakIpa("julianalaan"))
        assertEquals("jˌyliˈaːnaːplˌɛɪn", g2p.toEspeakIpa("julianaplein"))
    }

    @Test
    fun `beatrix stresses its first syllable with full, unreduced vowels`() {
        // Regression test for a real bug: this override was originally verified against
        // espeak-ng's own output alone (bəˈɑtrɪks -- schwa-reduced first syllable, stress on the
        // second), which turned out to itself be wrong. Real Wiktionary IPA is
        // /ˈbeː.aː.trɪks/ -- stress on the FIRST syllable, with two full vowels, not one reduced
        // to schwa. espeak-ng's rule-based Dutch G2P mishandled this specific (Latinate) name.
        assertEquals("bˈeːaːtrɪks", g2p.toEspeakIpa("beatrix"))
        assertEquals("bˈeːaːtrɪksplˌɛɪn", g2p.toEspeakIpa("beatrixplein"))
    }

    @Test
    fun `a compound whose suffix could itself be mistaken for a dictionary word still splits`() {
        // "amstelveen" = amstel + veen: exercises the FINAL_STRESS_PLACE_SUFFIXES pre-pass, since
        // "amstelveen" is itself individually listed in the bundled wordlist (it's a real town),
        // which would otherwise make the general fewest-real-pieces segmenter treat it as one
        // atomic piece instead of finding the boundary. Stress lands on "veen", not "amstel" --
        // per ANS 1.6.5.1 (11a), place names ending in -veen (like -dam/-meer/-waard) are always
        // stressed on the second part, confirmed against real Wiktionary IPA for Amsterdam/
        // Rotterdam.
        assertEquals("ˌɑmstɛlvˈeːn", g2p.toEspeakIpa("amstelveen"))
    }

    @Test
    fun `-dam place names are stressed on the second part, not the first`() {
        // ANS 1.6.5.1 (11a), cross-checked against real Wiktionary IPA: Amsterdam
        // /ˌɑm.stərˈdɑm/, Rotterdam /ˌrɔ.tərˈdɑm/ -- both stress the final syllable. "amster" and
        // "rotter" aren't real standalone Dutch words, but the suffix match alone drives the
        // split (same as any other PLACE_SUFFIXES case), so that's not required.
        assertEquals("ˌɑmstərdˈɑm", g2p.toEspeakIpa("amsterdam"))
        assertEquals("rˌɔtərdˈɑm", g2p.toEspeakIpa("rotterdam"))
    }

    @Test
    fun `an ordinary non-compound word is not spuriously split`() {
        // "centrum" contains two real Dutch words ("cent", "rum"), which is exactly the kind of
        // wrong split the segmenter's dictionary approach has to avoid.
        val ipa = g2p.toEspeakIpa("centrum")
        assertEquals(1, ipa.count { it == 'ˈ' })
    }

    @Test
    fun `numbers are spelled out instead of vanishing`() {
        // Shapes checked against piper_phonemize output for the same digits (verification
        // only): units before tens, primary stress on the first number word, secondary after.
        assertEquals("tʋˈeːhˌɔndər drˌiɛnzˌɛstəx", g2p.toEspeakIpa("263"))
        assertEquals("ˈeːnɛntʋˌɪntəx", g2p.toEspeakIpa("21"))
        assertEquals("nˈeːɣənɛnnˌeːɣəntəx", g2p.toEspeakIpa("99"))
    }

    @Test
    fun `honderd keeps its final t only before a vowel`() {
        assertEquals("hˈɔndərt ˌeːn", g2p.toEspeakIpa("101"))
        assertEquals("hˈɔndər drˌiɛntʋˌɪntəx", g2p.toEspeakIpa("123"))
        assertEquals("hˈɔndərt", g2p.toEspeakIpa("100"))
    }

    @Test
    fun `thousands and grouped thousands`() {
        assertEquals("tʋˈeːdˌœyzən drˌihˌɔndər vˌeːrtəx", g2p.toEspeakIpa("2340"))
        assertEquals(g2p.toEspeakIpa("2340"), g2p.toEspeakIpa("2.340"))
        assertEquals("dˈœyzənt", g2p.toEspeakIpa("1000"))
    }

    @Test
    fun `the number one is never the reduced article`() {
        assertEquals("ˈeːn", g2p.toEspeakIpa("1"))
    }

    @Test
    fun `a house number letter is said by name`() {
        assertEquals("hˈɔndər drˌiɛntʋˌɪntəx ˈaː", g2p.toEspeakIpa("123a"))
    }

    @Test
    fun `ordinals`() {
        assertEquals("tʋˈeːdə", g2p.toEspeakIpa("2e"))
        assertEquals("dˈɛrdə", g2p.toEspeakIpa("3de"))
        assertEquals("ˈɑxtstə", g2p.toEspeakIpa("8ste"))
        assertEquals("tʋˈɪntəxstə", g2p.toEspeakIpa("20ste"))
    }

    @Test
    fun `decimal comma and phone-style leading zeros`() {
        assertEquals("tʋˈaːlf kˌɔmaː vˌɛɪf", g2p.toEspeakIpa("12,5"))
        assertEquals("nˈɵl zˌɛs", g2p.toEspeakIpa("06"))
    }

    @Test
    fun `a comma inside a sentence is kept as a pause`() {
        val ipa = g2p.toEspeakIpa("ga rechtdoor, dan links")
        assertTrue(Regex("""\S, \S""").containsMatchIn(ipa), ipa)
    }

    @Test
    fun `a hyphen separates words and a stray quote is dropped`() {
        assertEquals(g2p.toEspeakIpa("noord holland"), g2p.toEspeakIpa("Noord-Holland"))
        assertEquals(g2p.toEspeakIpa("links"), g2p.toEspeakIpa("'links'"))
    }

    @Test
    fun `auxiliaries and pronouns lose their stress mid-sentence`() {
        // Measured against espeak-ng over Detour's Dutch sentences: espeak never stresses these
        // inside a clause, and stressing each one made a long instruction sound like a list.
        val ipa = g2p.toEspeakIpa("dit is de laatste stop die je hebt")
        listOf("dˈɪt", "ˈɪs", "dˈi ", "hˈɛpt").forEach { assertFalse(it in ipa, "$it in $ipa") }
    }

    @Test
    fun `niet keeps its stress right before a pause`() {
        assertTrue("nˈit." in g2p.toEspeakIpa("dat werkt nu niet."))
        assertFalse("nˈit" in g2p.toEspeakIpa("dat werkt niet goed"))
    }

    @Test
    fun `every content word gets a stressed syllable even when the model predicts none`() {
        // The model returned these with no stress anywhere; espeak stresses the root vowel.
        assertEquals("vərsxˈɛɪnt", g2p.toEspeakIpa("verschijnt"))
        assertEquals("ɣəsprˈoːkən", g2p.toEspeakIpa("gesproken"))
        assertEquals("vərtrˈɛkən", g2p.toEspeakIpa("vertrekken"))
    }

    @Test
    fun `short u is the vowel the voices were trained on`() {
        // espeak-ng writes the u of "punt", "dus", "bus" as ɵ and never uses ʏ, so a Piper voice
        // has hardly seen ʏ and all but swallows it: the owner heard "afhaalpunt" lose its u.
        assertEquals("pˈɵnt", g2p.toEspeakIpa("punt"))
        assertFalse('ʏ' in g2p.toEspeakIpa("het eindpunt van de route is dus de bus"))
    }

    @Test
    fun `w after i or y is a plain w`() {
        assertEquals("nˈiwə", g2p.toEspeakIpa("nieuwe"))
        assertTrue("yw" in g2p.toEspeakIpa("waarschuwen"))
    }

    @Test
    fun `borrowed words stress their suffix`() {
        // Each read off espeak-ng's output, what the Dutch Piper voices were trained on.
        assertTrue("ˈaːl" in g2p.toEspeakIpa("kanaal"))
        assertTrue("ˈoːn" in g2p.toEspeakIpa("telefoon"))
        assertTrue("ˈɛt" in g2p.toEspeakIpa("pakket"))
        assertTrue("ˈaːtsi" in g2p.toEspeakIpa("locatie"))
        assertTrue("ˈif" in g2p.toEspeakIpa("actief"))
    }

    @Test
    fun `adverbs stressed on their last syllable`() {
        assertTrue(g2p.toEspeakIpa("zodat").endsWith("ˈɑt"))
        assertTrue(g2p.toEspeakIpa("vanaf").endsWith("ˈɑf"))
    }

    @Test
    fun `espeak's sound patterns at the joins`() {
        // Not copied from espeak: its "-sgracht" `sxr` and "-engracht" `əŋr` made Whisper hear
        // "keizesgacht" and "herenracht" in synthesized audio.
        assertTrue("sɣr" in g2p.toEspeakIpa("keizersgracht"))
        assertTrue("ɪːr" in g2p.toEspeakIpa("keer"))
        assertEquals("ɛn", g2p.toEspeakIpa("en"))
        assertFalse("xə" in g2p.toEspeakIpa("gevonden"))
    }

    @Test
    fun `een inside a compound is the number`() {
        assertTrue(g2p.toEspeakIpa("eenrichtingsweg").startsWith("ˈeːn"))
    }

    @Test
    fun `a compound listed as one headword still gets its parts' own stress`() {
        // The owner heard all three with the stress on the wrong syllable: OpenTaal lists each
        // as one word, so they were never split, and the suffix rules never saw the first part.
        assertEquals("dˌɪstribˈytsisˌɛntrɵm", g2p.toEspeakIpa("distributiecentrum"))
        assertEquals("tˌeːləfˈoːnˌɵmər", g2p.toEspeakIpa("telefoonnummer"))
        assertEquals("hˈɑntˌeːkənɪŋ", g2p.toEspeakIpa("handtekening"))
    }

    @Test
    fun `a headword that is a stem plus a suffix is not split`() {
        // Each of these is two real OpenTaal words, but the second is a suffix here.
        assertFalse("ˌ" in g2p.toEspeakIpa("mogelijk"))
        assertFalse("ˌ" in g2p.toEspeakIpa("verschillende"))
        assertFalse("ˌ" in g2p.toEspeakIpa("snelheden"))
        assertTrue(g2p.toEspeakIpa("helemaal").endsWith("ˈaːl"))
        assertTrue(g2p.toEspeakIpa("parkeert").contains("ˈɪːrt"))
    }

    @Test
    fun `a compound gets secondary stress on its later part`() {
        assertEquals("ˈɑxtərkˌɑnt", g2p.toEspeakIpa("achterkant"))
        assertEquals("kˈɛrkstrˌaːt", g2p.toEspeakIpa("kerkstraat"))
    }

    @Test
    fun `a consonant on both sides of a join is said once`() {
        assertFalse("tt" in g2p.toEspeakIpa("handtekening"))
        assertFalse("nn" in g2p.toEspeakIpa("telefoonnummer"))
    }

    @Test
    fun `reads a decimal point as a comma, but not in thousands or a clock time`() {
        assertEquals(g2p.toEspeakIpa("1,5 kilometer"), g2p.toEspeakIpa("1.5 kilometer"))
        assertEquals(g2p.toEspeakIpa("0,8 kilometer."), g2p.toEspeakIpa("0.8 kilometer."))
        assertEquals(g2p.toEspeakIpa("1500 meter"), g2p.toEspeakIpa("1.500 meter"))
        assertTrue("kɔmaː" !in g2p.toEspeakIpa("10.30 uur"))
    }
}
