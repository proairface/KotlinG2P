package io.github.proairface.kotling2p

/**
 * German text to the IPA a Piper voice expects, by rule. German spelling says most of it, once a word
 * is cut into the parts it is glued from: "Einbahnstraße" is ein + bahn + straße, each with its own
 * vowels, and the "st" in the middle is only said "scht" because a part starts there. So a word is
 * first cut at known endings and beginnings ([compound]), then each part is read ([stem]).
 *
 * Written from the published rules of German spelling. espeak-ng's output was used to compare
 * against, never copied from.
 */
class GermanG2P {
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] }

    private fun prepare(text: String): String = text
        .replace(ORDINAL) { m -> ORDINALS.getOrNull(m.groupValues[1].toInt() - 1)?.let { it + if (m.groupValues[2] in MONTHS) "n" else "" } ?: m.groupValues[1] }
        .replace(STREET, "traße")
        .replace(SAINT, "Sankt ")
        .replace(UNIT) { m -> m.groupValues[1] + " " + UNITS.getValue(m.groupValues[2]) }
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1].lowercase()) + " " }

    private fun word(raw: String): String {
        val word = raw.replace("'", "").map { if (it in "äöüß") it else ACUTE[it] ?: RuleSpeech.foreignLetter(it) }.filter { it in 'a'..'z' || it in "äöüß" }.joinToString("")
        if (word.isEmpty()) return ""
        SOUNDS[word]?.let { return it }
        // "Achtundzwanzig" is one word: said apart it is heard as "acht und zwanzig".
        UND.find(word)?.let { m -> return (if (m.groupValues[1] == "ein") "ˈaɪn" else word(m.groupValues[1])) + "ʊnt" + word(m.groupValues[2]).replace('ˈ', 'ˌ') }
        val parts = compound(word)
        // "Übernehmen" and "Unterführung" have the stress after the prefix, "Übergang" on it.
        val light = parts.size > 1 && parts[0] in listOf("über", "unter") && VERB.containsMatchIn(word) && word.length > parts[0].length + 4
        // The first part that can carry it has the main stress, the others a lighter one.
        var main = false
        return parts.withIndex().joinToString("") { (n, part) ->
            val ipa = when (part) {
                in PARTS -> PARTS.getValue(part)
                in ATONIC -> ATONIC.getValue(part)
                in SUFFIXES -> SUFFIXES.getValue(part)
                else -> stem(RESPELLED[part] ?: part, !main && word in UNSTRESSED)
            }
            if (!main && 'ˈ' in ipa && !(light && n == 0)) { main = true; ipa } else ipa.replace('ˈ', 'ˌ')
        }.replace(SAME_TWICE, "$1")
    }

    /** [w] cut into the words it is glued from, prefixes and endings included. */
    private fun compound(w: String): List<String> {
        if (w in RESPELLED || w in WHOLE || w.length < 5 || ISCH.containsMatchIn(w)) return listOf(w)
        for (n in minOf(w.length - 2, 12) downTo 3) {
            val tail = w.takeLast(n)
            val head = w.dropLast(n)
            if (tail in SUFFIXES && head.length >= 3 && hasVowel(head)) return compound(head) + tail
            if (tail in HEADS && head.length >= 2 && hasVowel(head) && (head.length >= 3 || head in PREFIXES)) return compound(head) + compound(tail)
        }
        for (n in minOf(w.length - 3, 8) downTo 2) {
            val first = w.take(n)
            val rest = w.drop(n)
            if (!START.containsMatchIn(rest)) continue
            if ((first in PREFIXES && rest.length >= 3 || first in FIRSTS && rest.length >= 4 && (rest[0] !in VOWELS || rest.startsWith("ost"))) && hasFullStem(rest)) return listOf(first) + compound(rest)
            // "gefahren", "Bezirk" and "Verkehr", but not "geben", "Becken" and "erste".
            if (first in ATONIC && (hasFullStem(rest) || first == "ver" && rest.length > 3)) return listOf(first) + compound(rest)
        }
        return listOf(w)
    }

    private fun hasVowel(s: String) = s.any { it in VOWELS }

    /** Whether [rest] has a vowel that is more than an ending. */
    private fun hasFullStem(rest: String) = hasVowel(rest.replace(ENDING, ""))

    private class Unit(val text: String, val vowel: Boolean)

    private fun units(s: String): List<Unit> {
        val out = ArrayList<Unit>()
        var i = 0
        while (i < s.length) {
            val v = VOWEL_UNITS.firstOrNull { s.startsWith(it, i) }
            if (v != null) {
                i += v.length
                // A silent h after a vowel only makes it long.
                val silent = i < s.length && s[i] == 'h' && s.getOrNull(i + 1).let { it == null || it == 'e' || it !in VOWELS }
                out += Unit(if (silent) v + "h" else v, true)
                if (silent) i++
            } else {
                val c = CONSONANT_UNITS.firstOrNull { s.startsWith(it, i) } ?: s.substring(i, i + 1)
                out += Unit(c, false)
                i += c.length
            }
        }
        return out
    }

    /** One part of a word: where its stress falls, how long each vowel is, and the consonants around them. */
    private fun stem(spelling: String, unstressed: Boolean): String {
        val marked = spelling.indexOfFirst { it in "áéíóúűő" }
        // "Bülow" and "Pankow" end in a long o; the "Y" of "Yorck" is a j.
        val s = spelling.map { ACUTE[it] ?: it }.joinToString("").replace(OW, "oh").replace(YORCK, "j")
        val u = units(s)
        val vowels = u.indices.filter { u[it].vowel }
        if (vowels.isEmpty()) return s.map { LETTERS[it] ?: "" }.filter { it.isNotEmpty() }.joinToString(" ") { stem(it, false) }
        val at = IntArray(u.size).also { var p = 0; for (i in u.indices) { it[i] = p; p += u[i].text.length } }
        val stress = when {
            marked >= 0 -> vowels.last { at[it] <= marked }
            vowels.size > 1 -> (LATE_STRESS.find(s) ?: ISCH.find(s))?.takeIf { m -> s[m.range.first] !in VOWELS || vowels.any { at[it] == m.range.first } }
                ?.let { m -> vowels.firstOrNull { at[it] >= m.range.first + if (m.value.startsWith("ion")) 1 else 0 } }?.takeIf { it != vowels[0] } ?: vowels[0]
            else -> vowels[0]
        }
        val out = StringBuilder()
        var i = 0
        while (i < u.size) {
            val unit = u[i]
            val next = u.getOrNull(i + 1)
            if (!unit.vowel) { out.append(consonant(u, i)); i++; continue }
            val cluster = (i + 1 until u.size).takeWhile { !u[it].vowel }.joinToString("") { u[it].text }
            val last = i + 1 + (i + 1 until u.size).takeWhile { !u[it].vowel }.size == u.size
            val stressed = i == stress
            if (unit.text == "e" && !stressed && i > stress) {
                if (cluster.startsWith("r") && (cluster != "r" || last)) { out.append("ɜ"); i += 2; continue }
                out.append("ə"); i++; continue
            }
            if (unit.text == "ie" && !stressed && i > stress && Regex("^n?s?$").matches(cluster) && last) { out.append("ɪə"); i++; continue }
            if (stressed) out.append(if (unstressed) "" else "ˈ")
            // "Station": the i before -on is only a glide.
            if (unit.text == "i" && next?.text == "o" && u.getOrNull(i - 1)?.text in listOf("t", "s", "ss")) { out.append("j"); i++; continue }
            // "Richtig" ends like "ich", but "richtige" has its g back.
            if (unit.text == "i" && !stressed && i > stress && next?.text == "g") { out.append(if (last) "ɪç" else "ɪɡ"); i += 2; continue }
            out.append(vowel(unit.text, cluster, last, stressed, vowels.size == 1))
            i++
        }
        // The stress mark goes before the vowel; "ˈj" would put it on the glide.
        return out.toString().replace("ˈj", "jˈ")
    }

    private fun vowel(v: String, cluster: String, last: Boolean, stressed: Boolean, only: Boolean): String {
        DIPHTHONGS[v.removeSuffix("h")]?.let { return it }
        val base = when (v[0]) { 'y' -> 'ü'; else -> v[0] }
        val long = when {
            v.length > 1 -> true
            cluster.isEmpty() -> true
            cluster in listOf("ß") -> true
            cluster in listOf("ck", "tz", "sch", "ng", "ch", "x", "tsch", "pf", "nk") -> false
            cluster.length == 1 || cluster == "ph" || cluster == "th" -> !last && (stressed || base != 'a') || last && stressed
            !last && Regex("^[bdgkpt][lr]$").matches(cluster) && cluster[0] != 'c' -> true
            last && only && Regex("^[bdg](s|t|st)$|^[fr]s$").matches(cluster) -> true
            else -> false
        }
        if (!stressed && !long && base == 'e') return "ɛ"
        return (if (long) LONG else SHORT).getValue(base)
    }

    private fun consonant(u: List<Unit>, i: Int): String {
        val c = u[i].text
        val before = u.getOrNull(i - 1)
        val next = u.getOrNull(i + 1)
        if (next?.text == c && !next.vowel || c == "s" && next?.text == "st") return "" // a double letter is said once
        // "Station": ti before o is "tsj".
        if (c == "t" && next?.text == "i" && u.getOrNull(i + 2)?.text == "o") return "ts"
        val beforeVowel = next?.vowel == true
        // At the end of a part, or before another hard sound, b d g are said p t k.
        val soft = beforeVowel || next != null && next.text in listOf("l", "r", "n") && u.getOrNull(i + 2)?.vowel == true || next?.text == c
        return when (c) {
            "sch" -> "ʃ"
            "tsch" -> "tʃ"
            "chs" -> "ks"
            "ch" -> when {
                before == null -> if (next?.text in listOf("e", "i")) "ç" else "k"
                before.vowel && (before.text.last() in "aou" || before.text in listOf("au", "ah", "oh", "uh")) && before.text != "eu" && before.text != "äu" -> "x"
                else -> "ç"
            }
            "ng" -> if (next?.vowel == true && next.text !in listOf("e", "i", "u")) "ŋɡ" else "ŋ"
            "nk" -> "ŋk"
            "ck" -> "k"
            "tz", "z" -> "ts"
            "ph" -> "f"
            "th", "dt" -> "t"
            "qu" -> "kv"
            "x" -> "ks"
            "ß" -> "s"
            "st" -> if (before == null) "ʃt" else "st"
            "sp" -> if (before == null) "ʃp" else "sp"
            "s" -> if (beforeVowel && u.getOrNull(i - 1)?.text != "s" && (before == null || before.vowel || before.text in listOf("l", "m", "n", "r"))) "z" else "s"
            "b" -> if (soft) "b" else "p"
            "d" -> if (soft) "d" else "t"
            "g" -> if (soft) "ɡ" else "k"
            "v" -> if (beforeVowel && (before != null || next?.text in listOf("i", "a"))) "v" else "f"
            "w" -> if (beforeVowel || next?.text == "r") "v" else ""
            "c" -> if (next?.text in listOf("e", "i", "ä")) "ts" else "k"
            "r" -> if (beforeVowel && (before == null || before.vowel || before.text == "r")) "r" else "ɾ"
            else -> c
        }
    }

    private fun number(digits: String): List<String> =
        RuleSpeech.spell(digits, "komma", ::below1000) { if (it == 1) listOf("tausend") else below1000(it).let { w -> w.dropLast(1) + (w.last().replace(Regex("eins$"), "ein") + "tausend") } }

    private fun below1000(n: Int): List<String> = when {
        n < 20 -> listOf(ONES[n])
        n < 100 -> listOf((if (n % 10 == 0) "" else (if (n % 10 == 1) "ein" else ONES[n % 10]) + "und") + TENS[n / 10])
        else -> listOf((if (n < 200) "" else ONES[n / 100]) + "hundert") + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val VOWELS = "aeiouyäöü"
        val VOWEL_UNITS = listOf("äu", "au", "eu", "ei", "ai", "ey", "ay", "ie", "aa", "ee", "oo", "a", "e", "i", "o", "u", "y", "ä", "ö", "ü")
        val CONSONANT_UNITS = listOf("tsch", "sch", "chs", "ch", "ng", "nk", "ck", "tz", "ph", "th", "dt", "qu", "st", "sp")
        val DIPHTHONGS = mapOf("äu" to "ɔø", "eu" to "ɔø", "au" to "aʊ", "ei" to "aɪ", "ai" to "aɪ", "ey" to "aɪ", "ay" to "aɪ")
        val LONG = mapOf('a' to "ɑː", 'e' to "eː", 'i' to "iː", 'o' to "oː", 'u' to "uː", 'ä' to "ɛː", 'ö' to "øː", 'ü' to "yː")
        val SHORT = mapOf('a' to "a", 'e' to "ɛ", 'i' to "ɪ", 'o' to "ɔ", 'u' to "ʊ", 'ä' to "ɛ", 'ö' to "œ", 'ü' to "y")
        val ACUTE = mapOf('á' to 'a', 'é' to 'e', 'í' to 'i', 'ó' to 'o', 'ú' to 'u', 'ű' to 'ü', 'ő' to 'ö')

        /** What a German word can start with, so "neunzehn" is not cut into neu + nzehn. */
        val START = Regex("^(?:sch[lmnrw]?|st|str|sp|spr|spl|[bfgkp]l|[bdfgkpt]r|gn|kn|pf|pf[lr]|zw|qu|ch|ph|th|[bdfghjklmnprstvwz])?[aeiouyäöü]")
        val ENDING = Regex("(?:e[lr]?[nmrst]?|est|ern|eln|t|st)$")

        /** Borrowed endings pull the stress to them: "Station", "Polizei", "funktionieren". */
        val LATE_STRESS = Regex("(?:ion(?:en|s)?|tät(?:en)?|(?:al|ell|ekt|ent|ant|anz|enz|ist|ett|iv|ess)(?:e|en|er|es|s|n)?|ier(?:en|t|e|te|ten|ter|tes|ung|ungen|st)?|ei(?:en)?|[rgf]ie(?:n)?|ur|eur|age|it)$")

        val ISCH = Regex("(?:at|et|ist)isch(?:e|en|er|es)?$")
        val VERB = Regex("(?:en|t|ung|ungen)$")
        val OW = Regex("ow$")
        val YORCK = Regex("^y(?=[aeou])")
        val SAME_TWICE = Regex("([bdfkɡlmnprstʃ])(?=\\1)")

        /** Said with their own stress when they start a word: "Abfahrt", "Einbahn", "Umleitung". */
        val PREFIXES = ("ab an auf aus ein bei mit nach vor zu über unter um los weg her hin durch zurück wieder fest frei vorbei heraus herum herunter hinein hinzu hinüber " +
            "weiter statt zusammen fehl rück un dar").split(' ').toSet()
        val FIRSTS = "haupt auto fahr stadt kreis hoch nord süd ost west ober nieder neu alt groß klein bundes land landes wasser schloss schloß kirch markt park strom sprach straßen routen park tank raum voll halb gegen".split(' ').toSet()
        val ATONIC = mapOf("be" to "bə", "ge" to "ɡə", "er" to "ɛɾ", "ver" to "fɛɾ", "zer" to "tsɛɾ", "ent" to "ɛnt", "emp" to "ɛmp")
        val SUFFIXES = mapOf(
            "heit" to "haɪt", "heiten" to "haɪtən", "keit" to "kaɪt", "keiten" to "kaɪtən", "schaft" to "ʃaft", "schaften" to "ʃaftən", "lich" to "lɪç", "liche" to "lɪçə", "lichen" to "lɪçən", "licher" to "lɪçɜ", "liches" to "lɪçəs",
            "sam" to "zɑːm", "ling" to "lɪŋ", "bar" to "bɑːɾ", "dchen" to "tçən", "nis" to "nɪs", "nisse" to "nɪsə",
        )
        val HEADS = ("straße straßen strasse platz platzes plätze plätzen weg wege weges allee damm brücke brücken gasse ufer berg berge bergs burg dorf dorfer stadt städter feld felder felde markt haus häuser park garten wald see stein steiner heim heimer " +
            "kirche kirchen kirch kreis verkehr fahrt fahrten bahn bahnen hafen steig stieg chaussee promenade hof hofs höfe zentrum graben land lande landen tag tage zeit zeiten mann manns werk werke seite platte stelle stellen " +
            "karte karten daten dienst diensten liste listen preis preise zone zonen grenze limit nummer schirm buch fenster tunnel übergang gang gänge eingang ausgang ausfahrt einfahrt zufahrt auffahrt abfahrt einstellung einstellungen sprache größe " +
            "kosten stoff strich streifen verkehrs punkt punkte bau bäcker mühle mühlen brunnen blick hang rain born furt hausen kamp siedlung insel viertel winkel halle hallen name namen fest fall fläche flächen wort wörter farbe farben hinweis hinweise stand ort orte orten wache reuth hagen horst busch teich steg halde leite wiese wiesen acker tür zeug zeuge raum welt grad knecht spiel spiele fach hundert tausend mund burger bacher hausener kirchener thal tal schloss schloß messe post schule schul lager gebiet gebiete spur stau").split(' ').toSet()
        /** Looks like it has a prefix or a known ending in it, but doesn't. */
        val WHOLE = ("aber abend abends ander andere anderen anderer anderes anders ansicht einer eines einem einen eine einige einzeln unter unten unser beide beiden beides zuerst becken becker bergen berge betten beten bellen gegen gegend gestern gelbe " +
            "erste ersten erster erde erden ernst erlangen erfurt erker erbse enden ente enten engel herne herten herren herzen herder ostern union uniform unten uns unserer unsere unterwegs auge augen august hering bringt vorne vordere vorder erich besen besser beste besten anker " +
            "loser losen wegen wegs hinten hinter hinterm durchs zuge zugs auer auen auto autos bremen vera gerste gerber geber gebers").split(' ').toSet()
        /** Loans and names whose spelling hides the stress or the length; an accent marks the stress, a doubled letter the length. */
        val RESPELLED: Map<String, String> = (
            "berlin berlíhn, berliner berlíhner, hannover hannóhwer, münchen münnchen, münchner münnchner, münchener münnchener, " +
            "goethe göhte, marien maríhen, maria maríha, allee alléh, alleen allé, chaussee schoséh, " +
            "promenade promenáhde, kilometer kilométer, kilometern kilométern, zentrum zentrumm, zentral zentrál, museum muséumm, " +
            "theater teáhter, paket pakéht, pakete pakéhte, paketen pakéhten, adresse adrésse, adressen adréssen, april aprill, " +
            "november nowémmber, dezember dezémmber, september septémmber, oktober októhber, januar jannuahr, februar fehbruahr, " +
            "august augússt, universität uniwersität, universitäts uniwersitäts, ham hamm, helenen heléhnen, goerdeler görrdeler, total totáhl, digital digitáhl, hospital hosspitáhl, kapital kapitáhl, portal portáhl, brutal brutáhl, klinikum klihnikumm, alexander alexánnder, potsdamer pottsdammer, " +
            "potsdam pottsdamm, wilhelm willhelm, wilhelms willhelms, ludwig luhdwich, ludwigs luhdwichs, viktoria wiktóhria, " +
            "paris paríhs, pariser paríhser, autobahn auhtobahn, route ruhte, routen ruhten, tour tuhr, touren tuhren, " +
            "kontrolle kontrólle, status stahtuss, garage garáhsche, restaurant restorángg, hotel hotéll, büro büroh, café kaféh, " +
            "cafe kaféh, hoch hohch, " +
            "nach nahch, buch buhch, bucher buhcher, bücher bühcher, suche suhche, suchen suhchen, sucht suhcht, besuch besúhch, " +
            "kuchen kuhchen, sprache sprahche, sprach sprahch, tuch tuhch, stadt statt, städte stähte, bad bahd, mond mohnd, " +
            "erst ehrst, erste ehrste, ersten ehrsten, erster ehrster, zuerst zuéhrst, erde ehrde, pferd pfehrd, pferde pfehrde, " +
            "wert wehrt, werden wehrden, obst ohbst, vogt fohgt, art ahrt, arzt ahrzt, geburt gebuhrt, kloster klohster, " +
            "ostern ohstern, husten huhsten, bus buss, plus pluss, grad grahd, chef scheff, job tschobb, limit limmitt, tempolimit tempolimmitt, " +
            "vielleicht filléicht, warum warúmm, darum darúmm, wohin wohínn, daran daránn, hinein hinnéin, herum herrúmm, " +
            "heraus herráus, herunter herrúnnter, hinzu hinzúh, zurück zurűck, vorbei vorbéi, zusammen zusámmen, sofort sofórt, " +
            "sobald sobálld, überall überáll, entlang entláng, voraus foráus, bevor befóhr, kapelle kapélle, kaserne kasérne, " +
            "fabrik fabríck, industrie industríe, musik musíhk, republik republíhk, platane platáhne, zitadelle zitadélle, " +
            "helene heléhne, sophie sofíe, charlotte scharlótte, charlotten scharlótten, europa euróhpa, rathenau rahtenau, " +
            "elisabeth elíhsabet, elisabethen elíhsabeten, karolinen karolíhnen, dorotheen dorotéhen, invaliden inwalíhden, " +
            "kanal kanáhl, lokal lokáhl, total totáhl, signal signáhl, alarm alárm, telefon telefóhn, problem probléhm, " +
            "system süstéhm, symbol sümbóhl, minute minúhte, minuten minúhten, sekunde sekúnnde, sekunden sekúnnden, zone zohne, " +
            "position positión, geradeaus gerahdeáus, gerade geráhde, bahnhof bahnhohf, friedhof friehdhohf, vier fier, " +
            "vierzig firrzich, vierzehn firrzehn, viertel firrtel, siebzehn siehbzehn, siebzig siehbzich, moabit moabítt, " +
            "stuttgart schtuttgart, dresden drehsden, dresdner drehsdner, dresdener drehsdener, schwerin schweríhn, " +
            "stettin schtettíhn, stettiner schtettíhner, kurfürsten kuhrfürsten, kurfürst kuhrfürst, tegel tehgel, pankow pankoh, " +
            "treptow trehptoh, treptower trehptoher, bülow bühloh, quai käh, center ßennter, city ßitti, service ßörwis" +
            ", daraus daráus, darin darínn, darüber darűber, daher dahéhr, dafür dafűr, damit damítt, hinüber hinnűber, " +
            "herüber herrűber, privat priwáht, private priwáhte, privaten priwáhten, statistik statístick, diagnose diagnóhse, " +
            "notiz notíhz, notizen notíhzen, menü menűh, petrol petróhl, version wersión, variante wariánnte, lädt lähdt, " +
            "kontakt kontáckt, protokoll protokóll, protokolle protokólle, probleme probléhme, telefone telefóhne, " +
            "telefons telefóhns, lehrter lehrter, kanäle kanähle, sowie sowíe, ungefähr unngefähr, vater fahter, vaters fahters, " +
            "vati fahti, professor profésser, doktor docktohr, humboldt humbollt, beethoven behtohfen, mozart mohtzart, " +
            "luther lutter, lessing lessing, schiller schiller, bismarck bissmarck, " +
            "rosa rohsa, jakob jahkopp, jakobs jahkopps, johannes johánnes, johannis johánniss, matthäus mattéus, " +
            "michaelis michaéhliss, nikolai nihkolai, nikolaus nihkolaus, andreas andréhas, elisen elíhsen, luisen luíhsen, " +
            "amalien amáhlien, magdalenen magdaléhnen, katharinen kataríhnen, friederiken friederíhken, wilhelminen willhelmíhnen, " +
            "josef johsef, joseph johsef, philipp fihlipp, stephan steffan, lorenz lohrenz, augusta augússta, viktor wicktohr, " +
            "victoria wicktóhria, karree karéh, republik republíhk, akazien akáhzien, kastanien kasstáhnien, zypressen züprésen, " +
            "narzissen narzíssen, hyazinthen hüazínnten, geranien geráhnien, robinien robíhnien, flora flohra, orchideen orchidéhen, " +
            "kolonnaden kolonáhden, esplanade esplanáhde, arkaden arkáhden, terrassen terássen, terrasse terásse, " +
            "passage passáhsche, plantage plantáhsche, olympia olűmpia, olympiastadion olűmpiastahdion, stadion stahdion, " +
            "messe messe, kongress kongréss, technik technick, zoo zoh, orleans orleóng, marseille marsäj"
        ).split(", ").associate { it.substringBefore(' ') to it.substringAfter(' ') }
        /** Small words said without a stress of their own. */
        val UNSTRESSED = "auf der die das den dem des in im an am zu zum zur von vom und oder mit bei beim nach für ist sind sie es ich du er wir ihr ein eine einen einem einer eines wird bis als wie dass so".split(' ').toSet()
        /** Short words whose single last consonant does not make the vowel long. */
        val SOUNDS = mapOf(
            "nächste" to "nˈɛːçstə", "nächsten" to "nˈɛːçstən", "nächster" to "nˈɛːçstɜ", "nächstes" to "nˈɛːçstəs", "nächst" to "nˈɛːçst", "höchst" to "hˈøːçst", "höchste" to "hˈøːçstə", "höchstens" to "hˈøːçstəns", "detour" to "dˈeːtuːɾ", "einmal" to "ˈaɪnmɑːl", "manchmal" to "mˈançmɑːl",
            "der" to "dɛɾ", "die" to "diː", "das" to "das", "den" to "deːn", "dem" to "deːm", "des" to "dɛs", "in" to "ɪn", "im" to "ɪm", "an" to "an", "am" to "am", "ab" to "ˈap", "um" to "ʊm", "zum" to "tsʊm", "zur" to "tsuːɾ", "von" to "fɔn", "vom" to "fɔm",
            "mit" to "mɪt", "bis" to "bɪs", "hat" to "hat", "hast" to "hast", "bin" to "bɪn", "man" to "man", "was" to "vas", "es" to "ɛs", "ob" to "ɔp", "und" to "ʊnt", "er" to "ɛɾ", "hin" to "hˈɪn", "drin" to "dɾˈɪn", "nach" to "nɑːx", "wird" to "vɪɾt", "gibt" to "ɡˈiːpt", "weg" to "vˈeːk", "ein" to "aɪn", "eins" to "ˈaɪns", "app" to "ˈɛp", "lkw" to "ɛlkaːvˈeː", "pkw" to "peːkaːvˈeː", "ok" to "oːkˈeː", "gps" to "ɡeːpeːˈɛs", "beim" to "baɪm", "bei" to "baɪ", "zu" to "tsuː", "über" to "ˈyːbɜ", "links" to "lˈɪŋks",
            "straße" to "ʃtɾˈɑːsə", "strasse" to "ʃtɾˈɑːsə",
        )
        /** The same for the first part of a longer word: "Abfahrt", "hinweisen", "Umweg". */
        val PARTS = mapOf(
            "ab" to "ˈap", "an" to "ˈan", "um" to "ˈʊm", "un" to "ˈʊn", "hin" to "hˈɪn", "mit" to "mˈɪt", "dar" to "dˈɑːɾ", "nach" to "nˈɑːx", "her" to "hˈeːɾ", "vor" to "fˈoːɾ", "zu" to "tsˈuː", "über" to "ˈyːbɜ", "ein" to "ˈaɪn", "bei" to "bˈaɪ",
            "nächst" to "nˈɛːçst", "höchst" to "hˈøːçst", "ruck" to "rˈʊk", "weg" to "vˈeːk", "bus" to "bˈʊs", "straße" to "ʃtɾˈɑːsə",
        )
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "ah", 'b' to "beh", 'c' to "zeh", 'd' to "deh", 'e' to "eh", 'f' to "eff", 'g' to "geh", 'h' to "hah", 'i' to "ih", 'j' to "jott", 'k' to "kah", 'l' to "ell", 'm' to "emm", 'n' to "enn", 'o' to "oh",
            'p' to "peh", 'q' to "kuh", 'r' to "err", 's' to "ess", 't' to "teh", 'u' to "uh", 'v' to "fau", 'w' to "weh", 'x' to "icks", 'y' to "üppsilonn", 'z' to "zett", 'ä' to "äh", 'ö' to "öh", 'ü' to "üh",
        )
        val ONES = "null eins zwei drei vier fünf sechs sieben acht neun zehn elf zwölf dreizehn vierzehn fünfzehn sechzehn siebzehn achtzehn neunzehn".split(' ')
        val TENS = "- - zwanzig dreißig vierzig fünfzig sechzig siebzig achtzig neunzig".split(' ')
        val UND = Regex("^(ein|zwei|drei|vier|fünf|sechs|sieben|acht|neun)und(zwanzig.*|.*ßig.*|.*zig.*)$")
        val ORDINALS = ("erste zweite dritte vierte fünfte sechste siebte achte neunte zehnte elfte zwölfte dreizehnte vierzehnte fünfzehnte sechzehnte siebzehnte achtzehnte neunzehnte zwanzigste " +
            "einundzwanzigste zweiundzwanzigste dreiundzwanzigste vierundzwanzigste fünfundzwanzigste sechsundzwanzigste siebenundzwanzigste achtundzwanzigste neunundzwanzigste dreißigste einunddreißigste").split(' ')
        val MONTHS = "Januar Februar März April Mai Juni Juli August September Oktober November Dezember".split(' ')
        val ORDINAL = Regex("""\b(\d{1,2})\.(?= ?(Ausfahrt|Abfahrt|Straße|Etage|Stock|Januar|Februar|März|April|Mai|Juni|Juli|August|September|Oktober|November|Dezember))""")
        val STREET = Regex("""(?<=[sS])tr\.(?=$|[ ,;])""")
        val SAINT = Regex("""\bSt\. ?(?=\p{Lu})""")
        val UNITS = mapOf("km" to "Kilometer", "m" to "Meter", "kg" to "Kilo", "km/h" to "Kilometer pro Stunde")
        val UNIT = Regex("""(\d) ?(km/h|km|kg|m)(?![\p{L}/])""")
        val SHORT_FORMS = mapOf("nr" to "Nummer", "dr" to "Doktor", "ca" to "zirka", "prof" to "Professor", "bzw" to "beziehungsweise")
        val SHORTENED = Regex("""\b(nr|dr|ca|prof|bzw)\. ?""", RegexOption.IGNORE_CASE)
    }
}
