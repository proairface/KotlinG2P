package io.github.proairface.kotling2p

/**
 * Italian text to the espeak-style IPA a Piper voice reads, by rule. The sounds follow from the
 * spelling; the stress does not when it falls before the last syllable but one ("telefono"), so that
 * comes from word endings and a word list, both written here with the accent a dictionary would print.
 * An unlisted word gets the usual stress on the last syllable but one, which is wrong for some names.
 */
class ItalianG2P {
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(RuleSpeech.ordinals(saints(text), FIRST_TEN, FIRST_TEN.map { it.dropLast(1) + "a" }), ::number, ::word) { LETTERS[it] }

    /** "Via di S. Marco": San, Santa before a woman's name, Sant' before a vowel. */
    private fun saints(text: String): String = SAINT.replace(text) { m ->
        val name = m.groupValues[1]
        when {
            name[0].lowercaseChar() in "aeiouàèéìòù" -> "Sant'"
            name.endsWith("a") && name.lowercase() !in MEN_IN_A -> "Santa "
            else -> "San "
        } + name
    }

    private fun word(raw: String): String {
        val word = raw.map { if (it in "áíú") "aìù"["áíú".indexOf(it)] else RuleSpeech.foreignLetter(it) }.joinToString("")
        // "dell'autostrada" is said as one word, the stress in its last part.
        val cut = word.indexOf('\'')
        if (cut in 1 until word.length - 1) return sounds(word.substring(0, cut), false) + word(word.substring(cut + 1))
        val bare = word.replace("'", "")
        ABBREVIATIONS[bare]?.let { return word(it) }
        if (bare in UNSTRESSED) return sounds(bare, false)
        return sounds(accented(bare), true)
    }

    /** [word] with its accent written in where Italian spelling leaves it out. */
    private fun accented(word: String): String {
        if (word.any { it in ACCENTED }) return word
        WORDS[word]?.let { return it }
        for ((ending, marked) in ENDINGS) if (word.length > ending.length && word.endsWith(ending)) return word.dropLast(ending.length) + marked
        return word
    }

    private fun sounds(word: String, stressed: Boolean): String {
        val out = ArrayList<String>()
        val nuclei = ArrayList<Int>()
        var accent = -1
        var open: Boolean? = null
        var i = 0
        fun at(k: Int) = word.getOrElse(k) { ' ' }
        while (i < word.length) {
            val c = word[i]
            val next = at(i + 1)
            val double = c == next && c !in VOWELS
            val length = if (double) "ː" else ""
            when {
                c in VOWELS -> {
                    val previous = at(i - 1)
                    val plain = PLAIN[c] ?: c
                    when {
                        // A glide in "piazza"; still an i of its own after r, s and z ("stazione") and past the stress ("cambia").
                        c == 'i' && next in VOWELS && next != 'i' -> out += if (previous == 'z' || previous in "rst" && next in "oó") "i" else "j"
                        c == 'u' && next in VOWELS && (i == 0 || previous in "qg") -> out += "w"
                        c == 'u' && next in "oòó" -> out += "ʊ"
                        c == 'i' && previous in VOWELS && i > 0 && previous != 'i' && nuclei.lastOrNull() == out.lastIndex ->
                            out += if (i == word.lastIndex) "j" else "ɪ"
                        c == 'u' && previous in "aeoàèéòó" && i > 0 -> out += "ʊ"
                        else -> {
                            if (c in ACCENTED) {
                                accent = nuclei.size
                                open = c in "èò"
                            }
                            nuclei += out.size
                            out += plain.toString()
                        }
                    }
                }
                c == 'c' || c == 'g' -> {
                    val j = if (double) i + 1 else i
                    val then = at(j + 1)
                    val soft = if (c == 'c') "tʃ" else "dʒ"
                    val hard = if (c == 'c') "k" else "ɡ"
                    when {
                        c == 'g' && next == 'n' -> { out += "ɲ"; i++ }
                        c == 'g' && next == 'l' && at(i + 2) in "iì" -> { out += "ʎ"; i += if (at(i + 3) in VOWELS) 2 else 1 }
                        c == 'c' && next == 'q' -> { out += "kː"; i++ }
                        then in "eièéì" -> {
                            out += soft + length
                            // In "ciao" the i only softens the c; in "farmacìa" it is said.
                            i = if (then == 'i' && at(j + 2) in VOWELS) j + 1 else j
                        }
                        then == 'h' -> { out += hard + length; i = j + 1 }
                        else -> { out += hard + length; i = j }
                    }
                }
                c == 's' && next == 'c' && at(i + 2) in "eièéì" -> {
                    out += "ʃ"; i += if (at(i + 2) == 'i' && at(i + 3) in VOWELS) 2 else 1
                }
                c in "sv" && double -> { out += "$c$c"; i++ }
                c == 's' -> out += when {
                    i > 0 && at(i - 1) in VOWELS && next in VOWELS -> "z"
                    next in "bdglmnrv" -> "z"
                    else -> "s"
                }
                c == 'z' -> {
                    val voiced = word.startsWith("z") && i == 0 || VOICED_Z.any { word.startsWith(it) } || word.contains("izz") && !word.contains("irizz")
                    out += (if (voiced) "dz" else "ts") + length
                    if (double) i++
                }
                c == 'q' -> out += "k"
                c == 'h' -> Unit
                c == 'r' && double -> { out += "rɾ"; i++ }
                c in "lnm" && double -> { out += "$c$c"; i++ }
                c == 'f' && double -> { out += "ff"; i++ }
                c == 'j' -> out += "j"
                c == 'w' -> out += "w"
                c == 'x' -> out += "ks"
                c == 'y' -> if (next in VOWELS) out += "j" else { nuclei += out.size; out += "i" }
                c in 'a'..'z' -> { out += c + length; if (double) i++ }
            }
            i++
        }
        for (k in 0 until out.lastIndex) if (out[k] == "n" && out[k + 1].startsWith("ɡ")) out[k] = "ŋ"
        val primary = when {
            !stressed || nuclei.isEmpty() -> -1
            accent >= 0 -> accent
            // "restano", "vengono": a verb's plural keeps the stress of its singular.
            nuclei.size > 2 && (word.endsWith("ano") || word.endsWith("ono")) && PLURAL_LOOKALIKE.none { word.endsWith(it) } -> nuclei.size - 3
            nuclei.size > 1 && (word.last() in VOWELS) -> nuclei.size - 2
            nuclei.size > 1 && word.last() !in VOWELS -> nuclei.lastIndex
            else -> 0
        }
        nuclei.forEachIndexed { k, at ->
            val last = at == out.lastIndex
            if (k == primary) {
                val vowel = out[at]
                val isOpen = if (vowel == "e" || vowel == "o") open ?: defaultOpen(out, at) else false
                out[at] = "ˈ" + if (isOpen) (if (vowel == "e") "ɛ" else "ɔ") else vowel
                if (out.getOrNull(at + 1) == "ɲ") out[at + 1] = "ɲɲ"
                for (g in at + 1 until out.size) if (out[g] == "j" && g < out.lastIndex && out[g - 1] !in SPOKEN_VOWELS) out[g] = "i"
            } else if (out[at] == "i" && last) out[at] = "ɪ"
            else if (out[at] == "u") out[at] = "ʊ"
        }
        return out.joinToString("")
    }

    /**
     * Whether a stressed e or o with no accent written is the open one: usually, except before r or l
     * with another consonant ("percorso", "schermo"). Endings such as -mento and -one are in [ENDINGS].
     */
    private fun defaultOpen(out: List<String>, at: Int): Boolean {
        val after = out.getOrNull(at + 1).orEmpty()
        val then = out.getOrNull(at + 2).orEmpty()
        if (after == "ɲ" || after == "ʎ") return false
        return !(after in setOf("r", "l") && then.isNotEmpty() && then[0] !in "aeiou")
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "vìrgola", ::below1000) {
        if (it == 1) listOf("mille") else listOf(plain(below1000(it).single()) + "mìla")
    }

    private fun below1000(n: Int): List<String> = listOf(compose(n))

    private fun compose(n: Int): String = when {
        n < 20 -> SMALL[n]
        n < 100 -> {
            val tens = plain(TENS[n / 10])
            when (val unit = n % 10) {
                0 -> TENS[n / 10]
                1, 8 -> tens.dropLast(1) + if (unit == 1) "ùno" else "òtto"
                3 -> tens + "tré"
                else -> tens + SMALL[unit]
            }
        }
        else -> (if (n / 100 == 1) "" else plain(SMALL[n / 100])) + (if (n % 100 == 0) "cènto" else "cento" + compose(n % 100))
    }

    private fun plain(word: String) = word.map { PLAIN[it] ?: it }.joinToString("")

    private companion object {
        const val ACCENTED = "àèéìòóù"
        const val VOWELS = "aeiou$ACCENTED"
        val SPOKEN_VOWELS = setOf("a", "e", "i", "o", "u", "ʊ", "ɛ", "ɔ")
        val PLAIN = mapOf('à' to 'a', 'è' to 'e', 'é' to 'e', 'ì' to 'i', 'ò' to 'o', 'ó' to 'o', 'ù' to 'u')
        val FIRST_TEN = "primo secondo tèrzo quarto quinto sèsto sèttimo ottavo nòno dècimo".split(' ')
        val SMALL = ("zèro ùno dùe tré quàttro cìnque sèi sètte òtto nòve dièci ùndici dódici trédici quattórdici quìndici sédici " +
            "diciassètte diciòtto diciannòve").split(' ')
        val TENS = "- - vénti trénta quarànta cinquànta sessànta settànta ottànta novànta".split(' ')
        val LETTERS = mapOf(
            'a' to "à", 'b' to "bi", 'c' to "ci", 'd' to "dì", 'e' to "é", 'f' to "èffe", 'g' to "gi", 'h' to "acca", 'i' to "ì",
            'j' to "ilùnga", 'k' to "kàppa", 'l' to "èlle", 'm' to "èmme", 'n' to "ènne", 'o' to "ò", 'p' to "pì", 'q' to "cù", 'r' to "èrre",
            's' to "èsse", 't' to "tì", 'u' to "ù", 'v' to "vù", 'w' to "vudóppia", 'x' to "ìcs", 'y' to "ìpsilon", 'z' to "zèta",
        )
        val SAINT = Regex("""\bS\. ?(\p{Lu}\p{Ll}+)""")
        val MEN_IN_A = setOf("luca", "nicola", "mattia", "battista")
        val ABBREVIATIONS = mapOf("km" to "chilòmetri", "dott" to "dottór", "ing" to "ingegnér", "pza" to "piazza", "kg" to "chili")
        val VOICED_Z = listOf("mezz", "mezzogi", "azz", "magazz", "gazz", "azien", "ozon", "bronz", "romanz", "pranz", "garz", "manzon")

        val UNSTRESSED = ("a ad ai al alla alle allo agli che ci con da dai dal dalla dalle dallo dagli de degli dei del della delle dello di e ed fra gli i il in la " +
            "le li lo ma mi ne nei nel nella nelle nello negli non o per se si su sugli sui sul sulla sulle sullo ti tra un una uno vi dell all nell sull dall").split(' ').toSet()

        /** Nouns and adjectives in -ano and -ono, stressed like any other word. */
        val PLURAL_LOOKALIKE = ("iano lontano umano romano toscano vaticano americano africano messicano sovrano urbano veterano lanciano merano " +
            "murano verano orano fabriano altopiano deltaplano aeroplano abbandono perdono frastuono buono suono").split(' ')

        /** Endings that move the stress, longest first. */
        val ENDINGS: List<Pair<String, String>> = (
            "òmetro òmetri òlogo òlogi ògrafo ògrafi grafìa grafìe logìa logìe nomìa nomìe crazìa metrìa erìa erìe òfono òfoni " +
                "ìssimo ìssima ìssimi ìssime évole évoli àbile àbili ìbile ìbili ùbile ùbili ìstico ìstica ìstici ìstiche àtico àtica àtici àtiche ètico ètica ètici ètiche " +
                "òrico òrica òrici òriche ònico ònica ònici òniche ìfico ìfica ìfici ìfiche òlico òlica òlici òliche àlico àlica èrico èrica èrici ìrico ìrica àfico àfica àfici àfiche " +
                "ùdine ùdini àggine èsimo èsima èsimi àcolo àcoli ìcolo ìcoli ìcola ìcole ùcolo ùcoli àngolo àngoli àvola " +
                "éndere èndere èggere ìggere ùngere ìngere ìdere ùdere òndere ìvere ùcere ìstere èttere òrrere èrdere òlgere " +
                "érebbe ébbero ìssero àrono ìrono érono àvano évano ìvano" +
                " isìa atìa opìa agìa ovìa" +
                " ménto ménti énto énti ézza ézze ézzo étto étta étti étte óne óni óna óre óri óso ósa ósi óse ése ési óndo óndi évo éva évi éte ére éro"
            ).split(' ').distinct().map { marked -> marked.map { PLAIN[it] ?: it }.joinToString("") to marked }.sortedByDescending { it.first.length }

        /** Words and street names whose stress or vowel the rules would get wrong. */
        val WORDS: Map<String, String> = (
            "vìa vìe zìo zìa   trattorìa farmacìa farmacìe polizìa periferìa compagnìa energìa categorìa categorìe garanzìa economìa allergìa bugìa " +
                "telèfono telèfoni màcchina màcchine nùmero nùmeri sùbito càmera càmere pàgina pàgine pòrtico èdito crèdito dèbito àbito " +
                "  trànsito pèrdita pèrdite vèndita vèndite véndere crédere prèndere rispòndere méttere sméttere èssere vìvere pèrdere " +
                "avére vedére potére dovére sapére volére tenére rimanére cadére godére sedére piacére mantenére ottenére contenére possedére " +
                "ùltimo ùltima ùltimi ùltime pròssimo pròssima pròssimi pròssime màssimo màssima mìnimo mìnima òttimo òttima " +
                "ùnico ùnica ùnici ùniche pùbblico pùbblica pùbblici pùbbliche tràffico càrico càrichi càrica scàrico scàrica scàrichi veìcolo veìcoli " +
                "àngolo pìccolo pìccola pìccoli pìccole vìcolo vìcoli sémplice sémplici còdice còdici lìmite lìmiti ìndice mèdico mèdici " +
                "sàbato doménica lunedì martedì mercoledì giovedì venerdì àttimo àutobus " +
                "òrdine òrdini èsito modìfica modìfiche modìfico àpplica   verìfica verìfiche càlcolo càlcoli càlcola " +
                "ìsola ìsole àlbero àlberi àquila tàvola tàvole régola   règole màntova rìmini nàpoli gènova pàdova mòdena bèrgamo cremóna " +
                "tàranto bríndisi brìndisi tàrvisio nòvara   ancóna pèsaro ùdine fèrmo ìmola cèsena càgliari sàssari trápani tràpani " +
                "milàno torìno bológna firènze venèzia trièste veróna lombàrdi mònaco crìstoforo stéfano   " +
                "giàcomo nicòla lucìa marìa andrèa cèsare filìppo michelàngelo leonàrdo màrtiri màrtire repùbblica " +
                "cavóur risorgiménto indipendènza vittòria emanuèle umbèrto mazzìni garibàldi giovànni galilèi petràrca dànte " +
                "  córso giórno giórni nòrd sud èst òvest   dópo cóme dóve quésto quésta quésti quéste quéllo quélla quélli quélle quéi " +
                "sólo sóno nòi vòi   lóro nóme nómi sópra sótto óra óre ancóra óltre secóndo secónda sóle còmodo   méntre sècolo " +
                "rotónda rampa svòlta svòlti vòlta vòlte pòrta pòrte nòrma fòrte pósto pósti pónte pónti mónte mónti fónte cónto cónti pronto " +
                "mèzzo mèzza tèmpo tèmpi cènto cèntro cèntri sèmpre bène zòna zòne stòp códa lètto pòi cioè però " +
                "strétto strétta vérde vérdi mése mési péso réte chièsa òpera òpere   inìzia inìzio inìzi èvita  " +
                "contìnua contìnui contìnuo contìnuano avvìa avvìo invìa invìo invìi ìndica ìndichi càrica " +
                "destinatàrio destinatàri oràrio oràri straordinàrio necessàrio necessària stòria memòria memòrie glòria pròprio pròpria àrea àree " +
                "lìnea lìnee òlio pàtria àuto àltro àltra pòssono dévono vògliono èrano fùrono hànno vànno dànno stànno fànno " +
                "servìzi servìzio càmion depòsito depòsiti sìntesi corsìa corsìe ferrovìa ferrovìe elìmina elìmini diffìcile diffìcili " +
                "fàcile fàcili ùtile ùtili vàlido vàlida vàlidi vàlide ricàrica ricàriche màrgine màrgini mòbile mòbili edifìcio edifìci " +
                "scòmodo scòmoda rìpido rìpida lìmita lìmito riepìlogo gratùito gratùita gratùiti anàlisi ànnuo ànnui   rinòmina " +
                "serbatóio copióne   còpia còpie clàssico clàssici mòrbido dìgita òspita òspite òspiti tèssere tèssera sotterràneo sotterrànei " +
                "tècnico tècnici mètrico ùsano elèttrico elèttrica elèttrici caràttere caràtteri diagnòstica notìzia notìzie nascóndi nascósto " +
                "vóce vóci cróce attésa   alméno méno móstra vèrso apèrto apèrta apèrti risèrva intèrno estèrno lavóro lavóri tócca riprìstina " +
                "impósta gestìsci attìva disattìva avvìsami consèrva consèrvala ricèvi precèdere ricévere invìano avvìano consègnalo " +
                "ràggio pàrroco sìndaco municìpio cìnema stàdio musèo ospedàle uffìcio uffìci " +
                "palàzzo cattedràle teàtro francésco agostìno bàrtolo tommàso stèlla còmo pavìa lódi " +
                "vicènza verbània   àsti cùneo savóna impèria alessàndria piacènza règgio forlì ravènna pistòia lùcca pìsa livórno siéna " +
                "arézzo grossèto perùgia tèrni   vitèrbo latìna frosinóne rìeti casèrta salèrno avellìno benevènto fòggia bàri " +
                "lécce potènza matèra cosènza catanzàro catània messìna siracùsa ragùsa agrigènto palèrmo òlbia nùoro bolzàno trénto trevìso bellùno rovìgo " +
                "tré autovèlox applicazióne disponìbile   gàrage èuro mètro mètri   chìlo chìli lìtro litri"
            ).split(' ').filter { w -> w.all { it in 'a'..'z' || it in ACCENTED } && w.any { it in ACCENTED } }
            .associateBy { w -> w.map { PLAIN[it] ?: it }.joinToString("") }
    }
}
