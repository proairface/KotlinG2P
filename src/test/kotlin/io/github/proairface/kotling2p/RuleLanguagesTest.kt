package io.github.proairface.kotling2p

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Spanish, Italian and Ukrainian: the sentences a driver hears, and the spelling rules behind them. */
class RuleLanguagesTest {
    private val es = SpanishG2P()
    private val it = ItalianG2P()
    private val uk = UkrainianText()

    @Test
    fun spanishDirections() {
        assertEquals("xˈiɾe a la iθkjˈeɾða poɾ la kˈaʎe maʝˈoɾ.", es.toEspeakIpa("Gire a la izquierda por la Calle Mayor."))
        assertEquals("ˈas ʎeɣˈaðo.", es.toEspeakIpa("Has llegado."))
        assertEquals("tˈome la salˈiða pɾimˈeɾa aθja maðɾˈid.", es.toEspeakIpa("Tome la salida 1.º hacia Madrid."))
    }

    @Test
    fun spanishStressFollowsTheSpelling() {
        val words = mapOf("teléfono" to "telˈefono", "reloj" to "relˈox", "país" to "paˈis", "joven" to "xˈoben", "guerra" to "ɡˈera", "pingüino" to "piŋɡwˈino", "año" to "ˈaɲo", "chico" to "tʃˈiko")
        for ((w, ipa) in words) assertEquals(ipa.replace("xˈoben", "xˈoβen"), es.toEspeakIpa(w))
    }

    @Test
    fun italianDirections() {
        assertEquals("zvˈɔlta a sinˈistra in vˈia rˈɔma.", it.toEspeakIpa("Svolta a sinistra in Via Roma."))
        assertEquals("prˈɛndɪ la sekˈonda ʊʃˈita.", it.toEspeakIpa("Prendi la 2ª uscita."))
        assertEquals("dellaʊtostrˈada", it.toEspeakIpa("dell'autostrada"))
    }

    @Test
    fun italianStressBeforeTheLastSyllableButOne() {
        val words = mapOf("telefono" to "telˈɛfono", "chilometri" to "kilˈɔmetrɪ", "numero" to "nˈumero", "restano" to "rˈɛstano", "italiano" to "italjˈano",
            "farmacia" to "farmatʃˈia", "famiglia" to "famˈiʎa", "bagno" to "bˈaɲɲo", "ghiaccio" to "ɡjˈatʃːo", "città" to "tʃitːˈa", "perché" to "perkˈe")
        for ((w, ipa) in words) assertEquals(ipa, it.toEspeakIpa(w))
    }

    @Test
    fun ukrainianSpellsOutWhatItsVoiceHasNoLetterFor() {
        assertEquals("через триста метрів поверніть ліворуч.", uk.toEspeakIpa("Через 300 метрів поверніть ліворуч."))
        assertEquals("другий з'їзд на ем нуль шість", uk.toEspeakIpa("2-й з'їзд на M06"))
        assertEquals("дві тисячі п'ятсот метрів", uk.toEspeakIpa("2500 м"))
        assertEquals("один кома п'ять", uk.toEspeakIpa("1.5"))
        assertEquals("маін стріт", uk.toEspeakIpa("Main Street"))
    }

    @Test
    fun numbersInEveryLanguage() {
        fun words(speak: (String) -> String, digits: String, spelled: String) = assertEquals(speak(spelled), speak(digits), digits)
        for ((d, w) in listOf("28" to "veintiocho", "42" to "cuarenta y dos", "100" to "cien", "101" to "ciento uno", "1.500" to "mil quinientos", "3,5" to "tres coma cinco", "21000" to "veintiún mil", "012" to "cero uno dos"))
            words(es::toEspeakIpa, d, w)
        for ((d, w) in listOf("28" to "ventòtto", "33" to "trentatré", "100" to "cènto", "500" to "cinquecènto", "2000" to "duemìla", "1.5" to "ùno vìrgola cinque"))
            words(it::toEspeakIpa, d, w)
        assertEquals("двадцять один", uk.toEspeakIpa("21"))
    }

    /** Whatever a map holds: no throw, no digit left over, and no symbol outside what the voices know. */
    @Test
    fun anyStreetNameIsSafe() {
        val names = listOf("세종대로", "شارع التحرير", "Łódzka 12", "Straße des 17. Juni", "Rue de l'Église", "O'Connell St.", "A-7", "SS16", "''", "’", "1ª", "99ª", "«»", "ŽŠČ", "123456789012", "1.2.3", "", " ", "Đường Lê Lợi", "%s {s}")
        val known = "abcdefhijklmnopqrstuvwxyzæçðøħŋœɐɑɒɔəɛɜɟɡɣɪɾʁʂʃʊʌʎʒʝˈˌːβθɲɹ .,:;!?".toSet()
        val cyrillic = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя' .,:;!?".toSet()
        for (n in names) {
            for (ipa in listOf(es.toEspeakIpa(n), it.toEspeakIpa(n))) assertTrue(ipa.all { c -> c in known }, "$n -> $ipa")
            assertTrue(uk.toEspeakIpa(n).all { c -> c in cyrillic }, "$n -> ${uk.toEspeakIpa(n)}")
        }
    }
}
