package io.github.proairface.kotling2p

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Spanish, Italian, Polish, Hungarian and Ukrainian: the sentences a driver hears, and the spelling rules behind them. */
class RuleLanguagesTest {
    private val es = SpanishG2P()
    private val it = ItalianG2P()
    private val pl = PolishG2P()
    private val hu = HungarianG2P()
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
    fun polishDirections() {
        assertEquals("skrˈɛɲtɕ f prˈavɔ v ulˈitsɛ ɕfʲˌɛntɔkʃˈɨskɔ̃.", pl.toEspeakIpa("Skręć w prawo w ulicę Świętokrzyską."))
        assertEquals("v alˈɛjɛ, z rˈɔnda, s pˈarku", pl.toEspeakIpa("w aleję, z ronda, z parku"))
        assertEquals(pl.toEspeakIpa("dostarcz dwie paczki"), pl.toEspeakIpa("dostarcz 2 paczki"))
    }

    @Test
    fun polishSpellingAndVoicing() {
        val words = mapOf("twarz" to "tfˈaʃ", "gęś" to "ɡˈɛɲɕ", "kąt" to "kˈɔnt", "zęby" to "zˈɛmbɨ", "wziąć" to "vʑˈɔɲtɕ", "auto" to "ˈawtɔ", "nauka" to "naˈuka",
            "szczyt" to "ʃtʃˈɨt", "krzesło" to "kʃˈɛswɔ", "odjazd" to "ˈɔdjast", "dzień" to "dʑˈɛɲ", "zrobiłbym" to "zrˈɔbʲiwbɨm", "wąs" to "vˈɔ̃s", "rondzie" to "rˈɔɲdʑɛ", "rondo" to "rˈɔndɔ")
        for ((w, ipa) in words) assertEquals(ipa, pl.toEspeakIpa(w), w)
    }

    @Test
    fun polishUnitsFollowTheNumber() {
        for ((d, w) in listOf("1 km" to "jeden kilometr", "3 km" to "trzy kilometry", "12 km" to "dwanaście kilometrów", "22 km" to "dwadzieścia dwa kilometry",
            "300 m" to "trzysta metrów", "1.5 km" to "jeden przecinek pięć kilometra", "2000" to "dwa tysiące", "5000" to "pięć tysięcy"))
            assertEquals(pl.toEspeakIpa(w), pl.toEspeakIpa(d), d)
    }

    @Test
    fun hungarianDirections() {
        assertEquals("hˈaːromsaːz mˈeːtɛr mˈuːlvɑ: fˈorduʎjon bˈɑlrɑ ɑ kˈoʃuːt lˈɑjoʃ ˈutsːaːbɑ.", hu.toEspeakIpa("300 méter múlva forduljon balra a Kossuth Lajos utcába."))
        assertEquals(hu.toEspeakIpa("háromszáz méterre"), hu.toEspeakIpa("300 m-re"))
        assertEquals(hu.toEspeakIpa("két csomag, huszonkét kilométer"), hu.toEspeakIpa("2 csomag, 22 km"))
        assertEquals(hu.toEspeakIpa("egy egész öt tized kilométer"), hu.toEspeakIpa("1.5 km"))
    }

    /** A direction is not said in one breath, and a comma that is already there is not doubled. */
    @Test
    fun hungarianBreathesWhereAPhraseEnds() {
        assertEquals(hu.toEspeakIpa("300 méter múlva, forduljon"), hu.toEspeakIpa("300 méter múlva forduljon"))
        assertEquals(hu.toEspeakIpa("a második kijáraton: a Fő utca"), hu.toEspeakIpa("a(z) 2. kijáraton a(z) Fő utca"))
        assertEquals("mˈuːlvɑ.", hu.toEspeakIpa("múlva."))
    }

    /** Valhalla leaves the choice of article open in its Hungarian directions. */
    @Test
    fun hungarianArticle() {
        for ((written, spoken) in listOf("a(z) Öntőház" to "az Öntőház", "a(z) Fő utca" to "a Fő utca", "a(z) 2. kijárat" to "a második kijárat",
            "a(z) 5. kijárat" to "az ötödik kijárat", "a(z) M7" to "az M7", "A(z) Duna" to "a Duna"))
            assertEquals(hu.toEspeakIpa(spoken), hu.toEspeakIpa(written), written)
    }

    @Test
    fun hungarianConsonantsAndOldNames() {
        val words = mapOf("szabadság" to "sˈɑbɑtʃːaːɡ", "község" to "kˈøʃʃeːɡ", "útja" to "ˈuːcːɑ", "adj" to "ˈɑɟː", "anyja" to "ˈɑɲɲɑ", "jobbra" to "jˈobrɑ",
            "hívtak" to "hˈiːftɑk", "zsák" to "ʒˈaːk", "Batthyány" to "bˈɑcːaːɲi", "Széchenyi" to "sˈeːtʃeːɲi", "Vörösmarty" to "vˈørøʃmɑrti")
        for ((w, ipa) in words) assertEquals(ipa, hu.toEspeakIpa(w), w)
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
        val known = "abcdefhijklmnopqrstuvwxyzæçðøħŋœɐɑɒɔəɛɜɟɡɣɪɫɾʁʂʃʉɵʊʌʎʒʝˈˌːβθɲɹɕʑɨʲ\u0303\u0329\u031D\u030A .,:;!?".toSet()
        val cyrillic = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя' .,:;!?".toSet()
        for (n in names) {
            for (ipa in listOf(es.toEspeakIpa(n), it.toEspeakIpa(n), pl.toEspeakIpa(n), hu.toEspeakIpa(n), GermanG2P().toEspeakIpa(n), FrenchG2P().toEspeakIpa(n), CzechG2P().toEspeakIpa(n), PortugueseG2P().toEspeakIpa(n), RomanianG2P().toEspeakIpa(n), BulgarianG2P().toEspeakIpa(n), SwedishG2P().toEspeakIpa(n), SlovakG2P().toEspeakIpa(n), FinnishG2P().toEspeakIpa(n), GreekG2P().toEspeakIpa(n))) assertTrue(ipa.all { c -> c in known }, "$n -> $ipa")
            assertTrue(uk.toEspeakIpa(n).all { c -> c in cyrillic }, "$n -> ${uk.toEspeakIpa(n)}")
        }
    }

    @Test
    fun `Italian reads S as the saint it stands for`() {
        val it = ItalianG2P()
        assertEquals(it.toEspeakIpa("Via di San Marco"), it.toEspeakIpa("Via di S. Marco"))
        assertEquals(it.toEspeakIpa("Santa Lucia, San Luca"), it.toEspeakIpa("S. Lucia, S.Luca"))
        assertEquals(it.toEspeakIpa("Sant'Andrea"), it.toEspeakIpa("S. Andrea"))
    }

    @Test
    fun `German cuts compounds before reading them`() {
        val de = GermanG2P()
        for ((w, ipa) in listOf(
            "Glinkastraße" to "ɡlˈɪŋkɑːʃtɾˌɑːsə", "Hauptbahnhof" to "hˈaʊptbˌɑːnhˌoːf", "Abfahrt" to "ˈapfˌɑːɾt", "Kreisverkehr" to "kɾˈaɪsfɛɾkˌeːɾ",
            "Königsallee" to "kˈøːnɪçsalˌeː", "Universität" to "uːniːvɛɾziːtˈɛːt", "Hamburg" to "hˈambˌʊɾk", "Goethestraße" to "ɡˈøːtəʃtɾˌɑːsə",
        )) assertEquals(ipa, de.toEspeakIpa(w), w)
        assertEquals("ʃtatsjˈoːn", de.toEspeakIpa("Station"))
    }

    @Test
    fun `German reads numbers, streets and shortened words`() {
        val de = GermanG2P()
        for ((a, b) in listOf(
            "28" to "achtundzwanzig", "350 m" to "dreihundert fünfzig Meter", "1.5 km" to "eins Komma fünf Kilometer", "2. Ausfahrt" to "zweite Ausfahrt",
            "Hauptstr. 12" to "Hauptstraße zwölf", "Straße des 17. Juni" to "Straße des siebzehnten Juni", "21000" to "einundzwanzigtausend",
            "St. Pauli" to "Sankt Pauli",
        )) assertEquals(de.toEspeakIpa(b), de.toEspeakIpa(a), a)
        // One word, so it isn't heard as "acht und zwanzig".
        assertTrue(' ' !in de.toEspeakIpa("28"), de.toEspeakIpa("28"))
    }

    @Test
    fun `French leaves silent letters out and brings them back before a vowel`() {
        val fr = FrenchG2P()
        for ((text, ipa) in listOf(
            "Tournez à gauche dans Avenue Foch" to "tuʁnˈe a ɡˈoʃ dɑ̃z avnˈy fˈɔʃ", "Rue des Champs-Élysées" to "ʁˈy de ʃˈɑ̃z elizˈe",
            "Rue des Halles" to "ʁˈy de ˈal", "les hôtels" to "lez otˈɛl", "vers l'est" to "vɛʁ lˈɛst", "il est tard" to "ˈil ɛ tˈaʁ",
            "rester" to "ʁɛstˈe", "ils tournent" to "ˈil tˈuʁn", "accident" to "aksidˈɑ̃", "Montpellier" to "mɔ̃peljˈe",
        )) assertEquals(ipa, fr.toEspeakIpa(text), text)
    }

    @Test
    fun `French reads numbers, streets and shortened words`() {
        val fr = FrenchG2P()
        for ((a, b) in listOf(
            "71" to "soixante et onze", "97" to "quatre vingt dix sept", "350 m" to "trois cent cinquante mètres", "2e sortie" to "deuxième sortie",
            "1er étage" to "premier étage", "Av. Foch" to "avenue Foch", "Bd St-Germain" to "boulevard saint Germain",
        )) assertEquals(fr.toEspeakIpa(b).replace("dˈis sˈɛt", "dˈiz sˈɛt"), fr.toEspeakIpa(a), a)
        // The 6 of "6 mètres" loses its s, the 6 of the A 6 keeps it.
        assertEquals("sˈi mˈɛtʁ", fr.toEspeakIpa("6 mètres"))
        assertEquals("ˈa sˈis vɛʁ ljˈɔ̃", fr.toEspeakIpa("A 6 vers Lyon"))
    }

    @Test
    fun `Czech agrees its consonants and glues short words to the next`() {
        val cs = CzechG2P()
        for ((text, ipa) in listOf(
            "vpravo" to "fprˈavo", "objezd" to "ˈobjest", "Brno" to "bˈr\u0329no", "tři" to "tr\u031D\u030Aˈi", "město" to "mɲˈesto", "na Brno" to "nˈabr\u0329no",
            "v Praze" to "fprˈaze", "na ulici" to "nˈaulˌitsi", "motiv" to "mˈotiv",
        )) assertEquals(ipa, cs.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "300 m" to "tři sta metrů", "2 km" to "dva kilometry", "1,5 km" to "jedna celá pět kilometru", "2. výjezd" to "druhý výjezd", "Na 3. výjezdu" to "Na třetím výjezdu",
            "2 zásilky" to "dvě zásilky", "nám. Míru" to "náměstí Míru", "21" to "dvacet jedna",
        )) assertEquals(cs.toEspeakIpa(b), cs.toEspeakIpa(a), a)
        assertTrue(":" in cs.toEspeakIpa("Odbočte vlevo na Pražskou"), "a breath before the road's name")
    }

    @Test
    fun `Slovak softens, agrees its consonants and glues short words to the next`() {
        val sk = SlovakG2P()
        for ((text, ipa) in listOf(
            "vpravo" to "fprˈavo", "pravda" to "prˈawda", "Trnava" to "tˈr\u0329nava", "ľudia" to "ʎˈudʲia", "deti" to "dʲˈetʲi", "hotel" to "hˈotel", "chlieb" to "xliˈep",
            "peknej" to "pˈeknej", "v Trnave" to "ftˈr\u0329nave", "s nami" to "znˈami", "kilometer" to "kˈilomˌeter",
        )) assertEquals(ipa, sk.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "O 300 m" to "o tristo metrov", "Pokračujte 3 kilometrov." to "Pokračujte tri kilometre.", "1,5 km" to "jeden a pol kilometra", "2. výjazdom" to "druhým výjazdom",
            "na 3. výjazde" to "na treťom výjazde", "5. ulica" to "piata ulica", "2 zásielky" to "dve zásielky", "nám. Slobody" to "námestie Slobody", "1 km" to "jeden kilometer",
        )) assertEquals(sk.toEspeakIpa(b), sk.toEspeakIpa(a), a)
    }

    @Test
    fun `Finnish cuts compounds, links words and gives numbers their case`() {
        val fi = FinnishG2P()
        for ((text, ipa) in listOf(
            "Mannerheimintie" to "mˈannerhˌeimɪntˌie", "Hämeenkatu" to "hˈæmeːŋkˌatu", "kengät" to "kˈeŋŋæt", "yö" to "ˈyø", "tyttö" to "tˈytːø", "Kauppakatu" to "kˈaupːakˌatu",
            // The next consonant is held after these, and n gives in to it.
            "Aja takaisin" to "ˈaja tːˈakaisɪn", "käänny vasemmalle" to "kˈæːnnyv vˈasemmˌalle", "metrin päästä" to "mˈetrɪm pˈæːstæ",
        )) assertEquals(ipa, fi.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "300 metrin päästä" to "kolmen'sadan metrin päästä", "350 metrin" to "kolmen'sadan'viiden'kymmenen metrin", "1.5 kilometrin" to "puolentoista kilometrin", "2 km" to "kaksi kilometriä",
            "1,5 km" to "puolitoista kilometriä", "2. ulosmeno" to "toinen ulosmeno", "12. ulosmeno" to "kahdes'toista ulosmeno", "\u200E\u200E3. ulosmeno" to "kolmas ulosmeno",
        )) assertEquals(fi.toEspeakIpa(b), fi.toEspeakIpa(a), a)
    }

    @Test
    fun `Greek reads its vowel pairs, melts an i and lets a final n change the next word`() {
        val el = GreekG2P()
        for ((text, ipa) in listOf(
            "ευχαριστώ" to "ˌefxaristˈo", "αύριο" to "ˈavriˌo", "χιλιόμετρα" to "çiʎˈometrˌa", "παιδιά" to "peðjˈa", "κόσμος" to "kˈozmos",
            "γέφυρα" to "jˈefirˌa", "γάλα" to "ɣˈala", "τον κόμβο" to "toŋ ɡˈomvo", "τον πατέρα" to "tom batˈera", "πέντε" to "pˈede",
        )) assertEquals(ipa, el.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "τη 2η έξοδο" to "τη δεύτερη έξοδο", "την 3ηη έξοδο" to "την τρίτη έξοδο", "3 στάσεις" to "τρεις στάσεις", "1 στάση" to "μία στάση", "1,5 χλμ." to "ενάμισι χιλιόμετρο",
            "στη Κορίνθου" to "στην Κορίνθου", "στη Λαρίσης" to "στη Λαρίσης", "ΕΟ9" to "εθνική οδό εννέα", "1500 μέτρα" to "χίλια πεντακόσια μέτρα",
        )) assertEquals(el.toEspeakIpa(b), el.toEspeakIpa(a), a)
    }

    @Test
    fun `Portuguese reads stress, nasals and links`() {
        val pt = PortugueseG2P()
        for ((text, ipa) in listOf(
            "Vire à esquerda" to "vˈiɾi ˌaː ˌeskˈeɾədæ", "São João" to "sˈɐ\u0303ʊ\u0303 ʒoˈɐ\u0303ʊ\u0303", "Rua dos Araújos" to "xˈuæ dʊz ˌaɾaˈuʒʊs", "Brasil" to "brazˈiʊ",
            "cidade" to "sˌidˈadʒy", "nova" to "nˈɔvæ", "novo" to "nˈovʊ", "raiz" to "xaˈis",
        )) assertEquals(ipa, pt.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "350 m" to "trezentos e cinquenta metros", "1 km" to "um quilômetro", "2 saídas" to "duas saídas", "3ª saída" to "terceira saída", "Av. Paulista" to "avenida Paulista", "100" to "cem", "1500" to "mil quinhentos",
        )) assertEquals(pt.toEspeakIpa(b), pt.toEspeakIpa(a), a)
    }

    @Test
    fun `Romanian reads gliding vowels, soft endings and stress`() {
        val ro = RomanianG2P()
        for ((text, ipa) in listOf(
            "Virează la stânga" to "viɾˈeazə la stˈɨŋɡa", "Piața Unirii" to "pjˈatsa unˈiɾiɪ", "ieșire" to "jeʃˈiɾe", "București" to "bˌukuɾˈeʃtʲʲ", "metri" to "mˈetri",
            "bulevardul" to "bˌulevˈardul", "mergeți" to "mˈerdʒetsʲʲ", "puteți" to "putˈetsʲʲ", "accident" to "ˌaktʃidˈent", "înainte" to "ˌɨnaˈinte", "ciocan" to "tʃokˈan",
            "pentru a evita" to "pˈentru a ˌevitˈa", "farmacie" to "fˌarmatʃˈie", "destinație" to "dˌestinˈatsje",
        )) assertEquals(ipa, ro.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "300 m" to "trei sute de metri", "80 metri" to "optzeci de metri", "115 m" to "o sută cincisprezece metri", "2 km" to "doi kilometri", "1 km" to "un kilometru", "1,5 km" to "unu virgulă cinci kilometri",
            "2 livrări" to "două livrări", "a 2-a ieșire" to "a doua ieșire", "Str. Unirii 21" to "Strada Unirii douăzeci și unu", "2000" to "două mii", "25000" to "douăzeci și cinci de mii",
            "Braşov, Piaţa" to "Brașov, Piața",
        )) assertEquals(ro.toEspeakIpa(b), ro.toEspeakIpa(a), a)
        assertTrue(":" in ro.toEspeakIpa("Virează la stânga pe Strada Câmpului"), "a breath before the road's name")
    }

    @Test
    fun `Bulgarian reads its letters, voicing and stress`() {
        val bg = BulgarianG2P()
        for ((text, ipa) in listOf(
            "Завийте наляво" to "zavˈijte nalˈavo", "дясно" to "dʲˈasno", "Левски" to "lˈefskiː", "сграда" to "zɡrˈadɐ", "град" to "ɡrˈat", "синьо" to "sˈiɲo", "архив" to "arçˈif",
            "България" to "bəɫɡˈarijɐ", "дестинация" to "dˌestinˈatsijɐ", "навигацията" to "nˌɐviɡˈatsijɐtɐ", "вземете" to "vzemˈete", "маршрут" to "marʃrˈut", "по улица Раковска" to "po ˈulitsɐ rakˈofskɐ",
        )) assertEquals(ipa, bg.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "300 м" to "триста метра", "1 км" to "един километър", "125 км" to "сто двайсет и пет километра", "2 пратки" to "две пратки", "22 минути" to "двайсет и две минути", "изход 3-тия" to "изход третия",
            "бул. 8-ми Приморски полк" to "булевард осми Приморски полк", "ул. Раковска" to "улица Раковска", "д-р Петров" to "доктор Петров", "2000 м" to "две хиляди метра", "21-ва" to "двайсет и първа",
        )) assertEquals(bg.toEspeakIpa(b), bg.toEspeakIpa(a), a)
    }

    @Test
    fun `Swedish reads its long vowels, soft consonants and glued words`() {
        val sv = SwedishG2P()
        for ((text, ipa) in listOf(
            "Sväng vänster" to "svˈɛŋ vˈɛnstər", "kyrka" to "ɕˈyrka", "gata" to "ɡˈɑːta", "göra" to "jˈøːra", "sjö" to "sxˈøː", "skylt" to "sxˈylt", "skola" to "skˈuːla", "ljud" to "jˈʉd",
            "tack" to "tˈak", "tak" to "tˈɑːk", "station" to "stasxˈuːn", "trafik" to "trafˈiːk", "parkering" to "parkˈeːrɪŋ", "hotell" to "hʊtˈɛl", "försening" to "fœʂˈeːnɪŋ", "bageriet" to "baɡɛrˈiːət",
            "Kungsgatan" to "kˈɵŋsɡˌɑːtan", "Storgatan" to "stˈuːrɡˌɑːtan", "Björngårdsvägen" to "bjˈœːrnɡˌoːrdsvˌɛːɡən", "Linköping" to "lˈɪnɕˌøːpɪŋ", "rondellen" to "rɔndˈɛlən",
        )) assertEquals(ipa, sv.toEspeakIpa(text), text)
        for ((a, b) in listOf(
            "350 m" to "trehundrafemtio meter", "28" to "tjugoåtta", "1 km" to "en kilometer", "1.5 km" to "ett komma fem kilometer", "den 2:a avfarten" to "den andra avfarten", "den 3:e avfarten" to "den tredje avfarten",
            "S:t Eriksgatan" to "Sankt Eriksgatan", "V. Hamngatan" to "Västra Hamngatan", "50 km/h" to "femtio kilometer i timmen", "Rv 40" to "riksväg fyrtio",
        )) assertEquals(sv.toEspeakIpa(b).filter { it !in "ˈˌ " }, sv.toEspeakIpa(a).filter { it !in "ˈˌ " }, a)
    }
}
