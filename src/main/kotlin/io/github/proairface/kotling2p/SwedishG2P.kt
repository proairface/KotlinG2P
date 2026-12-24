package io.github.proairface.kotling2p

/**
 * Swedish text to the IPA a Piper voice expects, by rule. A word is first cut into the parts it is
 * glued from ("Kungsgatan" is kungs + gatan), because the first part's vowels, stress and soft
 * consonants each go by their own part ([compound]); then each part is read ([stem]): a stressed vowel
 * is long before one consonant and short before two, and k, g and sk are soft before e, i, y, ä and ö
 * where a part starts.
 *
 * Swedish word tones are not marked: the voices learned them from the words themselves. Written from
 * the published rules of Swedish spelling. espeak-ng's output was used to compare against, never
 * copied from.
 */
class SwedishG2P {
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] }

    private fun prepare(text: String): String = text
        .replace(SAINT, "Sankt ")
        .replace(ORDINAL) { m -> ORDINALS.getOrNull(m.groupValues[1].toInt() - 1) ?: m.groupValues[1] }
        // "En kilometer" and "en minut", where counting on its own is "ett".
        .replace(ONE) { m -> "en " + (UNITS[m.groupValues[1]] ?: m.groupValues[1]) }
        .replace(UNIT) { m -> m.groupValues[1] + " " + UNITS.getValue(m.groupValues[2]) }
        .replace(ROAD) { "riksväg " }
        .replace(COMPASS) { m -> COMPASS_WORDS.getValue(m.groupValues[1]) + " " }

    private fun word(raw: String): String {
        val w = raw.replace("'", "").map { if (it in "åäöéü") it else SPECIAL[it] ?: RuleSpeech.foreignLetter(it) }
            .joinToString("").replace("ü", "y").replace("æ", "ä").filter { it in 'a'..'z' || it in "åäöé" }
        if (w.isEmpty()) return ""
        SOUNDS[w]?.let { return it }
        var main = false
        val parts = compound(w)
        return parts.withIndex().joinToString("") { (n, part) ->
            val ipa = PARTS[part] ?: SOUNDS[part]?.takeIf { 'ˈ' in it } ?: linked(part, n < parts.lastIndex)
            if (!main && 'ˈ' in ipa) { main = true; ipa } else ipa.replace('ˈ', 'ˌ')
        }
    }

    /** "Gårds" in "gårdsgatan": the s glues the parts together and says nothing about the vowel. */
    private fun linked(part: String, more: Boolean): String {
        if (!more || part.length < 4 || !part.endsWith("s") || part.endsWith("ss")) return stem(part)
        val base = part.dropLast(1)
        val ipa = SOUNDS[base] ?: PARTS[base] ?: stem(base)
        return if (ipa.endsWith("r")) ipa.dropLast(1) + "ʂ" else ipa + "s"
    }

    /** [w] cut into the words it is glued from. */
    private fun compound(w: String): List<String> {
        if (w in PARTS || w in SOUNDS || w in WHOLE || w.length < 5) return listOf(w)
        for (n in minOf(w.length - 2, 12) downTo 2) {
            val head = w.dropLast(n)
            if (w.takeLast(n) in HEADS && head.any { it in VOWELS } && (head.length >= 3 || head in FIRSTS)) return compound(head) + w.takeLast(n)
        }
        for (n in minOf(w.length - 3, 8) downTo 2) {
            if (w.take(n) in FIRSTS && w.drop(n).any { it in VOWELS } && w[n] !in "aeiou") return listOf(w.take(n)) + compound(w.drop(n))
        }
        return listOf(w)
    }

    /** One part of a word: where its stress falls, how long that vowel is, and the consonants around it. */
    private fun stem(s: String): String {
        val vowels = s.indices.filter { s[it] in VOWELS && !(s[it] == 'i' && s.startsWith("ion", it) && it > 0 && s[it - 1] in "ts") }
        if (vowels.isEmpty()) return s.map { LETTERS[it] ?: "" }.filter { it.isNotEmpty() }.joinToString(" ") { SOUNDS[it] ?: stem(it) }
        val stress = vowels.firstOrNull { s[it] == 'é' }
            ?: LATE_STRESS.find(s)?.takeIf { m -> vowels.first() < m.range.first }?.let { m -> vowels.first { it >= m.range.first } }
            ?: vowels.first { it > 1 || !LIGHT_START.containsMatchIn(s) }
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (i !in vowels) { i += consonant(s, i, out); continue }
            val cluster = s.drop(i + 1).takeWhile { it !in VOWELS }
            val last = i + 1 + cluster.length == s.length
            if (i == stress) out.append('ˈ').append(if (long(s[i], cluster, last)) LONG.getValue(s[i]) else SHORT.getValue(s[i]))
            else out.append(light(s[i], cluster, last, i < stress && i > 1))
            i++
        }
        // The stress mark goes right before the vowel, also after a glide.
        return out.toString()
    }

    private fun long(v: Char, cluster: String, last: Boolean): Boolean = when {
        cluster.isEmpty() || v == 'é' -> true
        cluster == "rd" || cluster == "rn" || cluster == "rl" -> v != 'u' && v != 'i' && v != 'e' && v != 'ö'
        cluster == "m" && last || cluster == "x" -> false
        cluster.length == 1 -> true
        // "Göra", but also "Söd-ra" in one breath: a stop and r, l or j starts the next syllable.
        cluster == "dj" || cluster == "tj" -> true
        else -> false
    }

    private fun light(v: Char, cluster: String, last: Boolean, early: Boolean): String = when {
        v == 'e' -> if (early || cluster.length > 1 && !last) "ɛ" else "ə"
        v == 'i' -> if (cluster.isEmpty()) "i" else "ɪ"
        v == 'o' -> if (cluster.isEmpty() && last) "uː" else if (cluster.length > 1 || cluster == "m" && last) "ɔ" else "ʊ"
        v == 'a' -> "a"
        cluster.isEmpty() && last -> LONG.getValue(v)
        else -> SHORT.getValue(v)
    }

    /** Appends the consonant at [i] and says how many letters it took. */
    private fun consonant(s: String, i: Int, out: StringBuilder): Int {
        fun at(x: String) = s.startsWith(x, i)
        val start = i == 0
        fun soft(n: Int) = s.getOrNull(i + n)?.let { it in "eiyäöé" } == true
        fun say(ipa: String, n: Int): Int { out.append(ipa); return n }
        return when {
            at("skj") || at("stj") -> say("sx", 3)
            at("sch") -> say("ʃ", 3)
            at("sj") || (at("ti") || at("si")) && s.startsWith("ion", i + 1) -> say("sx", if (at("sj")) 2 else 2)
            start && at("sk") && soft(2) -> say("sx", 2)
            start && (at("tj") || at("kj")) -> say("ɕ", 2)
            start && (at("dj") || at("gj") || at("hj") || at("lj")) -> say("j", 2)
            start && at("k") && soft(1) -> say("ɕ", 1)
            start && at("g") && soft(1) -> say("j", 1)
            at("rs") -> say("ʂ", if (s.startsWith("ss", i + 1)) 3 else 2)
            at("rt") -> say("t", if (s.startsWith("tt", i + 1)) 3 else 2)
            (at("rg") || at("lg")) && (i + 2 == s.length || s.substring(i + 2) in listOf("et", "en", "s")) -> say(s[i] + "j", 2)
            at("ng") -> say("ŋ", 2)
            at("nk") -> say("ŋk", 2)
            at("gn") && i > 0 -> say("ŋn", 2)
            at("ck") -> say(if (i + 2 < s.length && s[i + 2] in VOWELS) "kː" else "k", 2)
            at("tt") -> say(if (i + 2 < s.length && s[i + 2] in VOWELS) "tː" else "t", 2)
            at("ch") -> say(if (start) "ʃ" else "k", 2)
            at("ph") -> say("f", 2)
            at("th") -> say("t", 2)
            at("wh") || at("hv") && start -> say("v", 2)
            at("qu") -> say("kv", 2)
            at("c") -> say(if (soft(1)) "s" else "k", 1)
            at("q") -> say("k", 1)
            at("x") -> say("ks", 1)
            at("z") -> say("s", if (at("zz")) 2 else 1)
            at("w") -> say("v", 1)
            at("g") -> say("ɡ", if (at("gg")) 2 else 1)
            i + 1 < s.length && s[i + 1] == s[i] -> say(s.substring(i, i + 1), 2)
            else -> say(s.substring(i, i + 1), 1)
        }
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "komma", ::below1000) { n -> (if (n == 1) listOf("ett") else below1000(n)) + "tusen" }

    private fun below1000(n: Int): List<String> = buildList {
        if (n == 0) { add("noll"); return@buildList }
        if (n >= 100) add(DIGITS[n / 100] + "hundra")
        val rest = n % 100
        when {
            rest == 0 -> {}
            rest < 20 -> add(DIGITS[rest])
            else -> add(TENS[rest / 10 - 2] + if (rest % 10 > 0) DIGITS[rest % 10] else "")
        }
    }

    private companion object {
        const val VOWELS = "aeiouyåäöé"
        val LONG = mapOf('a' to "ɑː", 'e' to "eː", 'é' to "eː", 'i' to "iː", 'o' to "uː", 'u' to "ʉ", 'y' to "yː", 'å' to "oː", 'ä' to "ɛː", 'ö' to "øː")
        val SHORT = mapOf('a' to "a", 'e' to "ɛ", 'é' to "eː", 'i' to "ɪ", 'o' to "ɔ", 'u' to "ɵ", 'y' to "y", 'å' to "ɔ", 'ä' to "ɛ", 'ö' to "œ")
        val SPECIAL = mapOf('ø' to 'ö', 'æ' to 'ä', 'è' to 'e', 'à' to 'a')

        /** Endings of borrowed words that take the stress: "station", "trafik", "parkering", "hotell". */
        val LATE_STRESS = Regex("(?:(?<=[ts])ion(?:en|er|s)?|(?:i|e)tet(?:en)?|(?:f|n|t|r|s|bl)ik(?:en)?|ering(?:en|s)?|era|ell(?:en|et)?|ör(?:en)?|ist(?:en)?|(?:n|k|tr|t)al(?:en|er)?|ang(?:en)?|ent(?:en)?|ekt(?:en)?|(?<=er)i(?:et)?|tek(?:et)?|in|ad(?:en)?)$")
        val LIGHT_START = Regex("^(?:be|för(?!ort|del|slag|man|mid|st))(?=[bcdfghjklmnprstv][a-zåäö]*[aeiouyåäö])")

        val DIGITS = "noll ett två tre fyra fem sex sju åtta nio tio elva tolv tretton fjorton femton sexton sjutton arton nitton".split(" ")
        val TENS = "tjugo trettio fyrtio femtio sextio sjuttio åttio nittio".split(" ")
        val ORDINALS = "första andra tredje fjärde femte sjätte sjunde åttonde nionde tionde elfte tolfte".split(" ")
        val UNITS = mapOf("km" to "kilometer", "m" to "meter", "km/h" to "kilometer i timmen", "min" to "minuter")

        val SAINT = Regex("""(?<!\p{L})S(?::t|t\.?|:ta|ta\.?) (?=\p{Lu})""")
        val ORDINAL = Regex("""(?<![\d.,])(\d{1,2}):(?:a|e)(?!\p{L})""")
        val ONE = Regex("""(?<![\d.,])1 ?(km/h|km|m|kilometer|meter|minut|stopp|timme)(?![\p{L}/])""")
        val UNIT = Regex("""(\d) ?(km/h|km|min|m)(?![\p{L}/])""")
        val ROAD = Regex("""(?<!\p{L})[Rr]v\.? (?=\d)""")
        val COMPASS = Regex("""(?<![\p{L}\d] ?)([NSVÖ])\. (?=\p{Lu})""")
        val COMPASS_WORDS = mapOf("N" to "Norra", "S" to "Södra", "V" to "Västra", "Ö" to "Östra")

        val LETTERS: Map<Char, String> = mapOf(
            'a' to "a", 'b' to "be", 'c' to "se", 'd' to "dé", 'e' to "e", 'f' to "eff", 'g' to "ge", 'h' to "hå", 'i' to "i", 'j' to "ji", 'k' to "kå",
            'l' to "ell", 'm' to "emm", 'n' to "enn", 'o' to "o", 'p' to "pe", 'q' to "ku", 'r' to "err", 's' to "ess", 't' to "te", 'u' to "u", 'v' to "ve",
            'w' to "dubbelve", 'x' to "eks", 'y' to "y", 'z' to "säta", 'å' to "å", 'ä' to "ä", 'ö' to "ö",
        )

        /** Last parts of street and place names, and of the words directions use. */
        val HEADS = ("gatan gata gator vägen väg vägar leden led rondellen rondell avfarten avfart infarten infart påfarten påfart utfarten utfart backen backe backa " +
            "torget torg platsen plats bron bro parken park gränd gränden stigen stig stråket allén allé holmen holm holms hamnen hamn borg borgs berg berget bergs " +
            "köping köpings stad staden stads by byn bys äng ängen ängs lund lunden lunds dal dalen dals dahl dahls fors forsen viken vik viks näs näset sjön sjö sjöns " +
            "strand stranden kajen kaj esplanaden esplanad kyrkan kyrka kyrko skolan skola huset hus kullen kulla mark marken gård gården gårds torp torpet torps ström " +
            "ströms kvist tull tuna viadukten viadukt plan planen terminalen terminal stationen station centrum vall valla vallen udden udde rås löv köp hälla ås åsen " +
            "ön ö lycka lyckan äng bäck bäcks bäcken björn björns sund sunds stan linje linjen kvarn kvarnen fält fältet tomt slätt stens sten stenen meter varning " +
            "lampan ljus ljuset körning körningen hållplats uppfart ramp rampen bana banan hagen haga hage hags skog skogen skogs mosse mossen het heten hov hovs hög högs dag malm malmen grav graven rum rummet kärr kärrs hundra").split(" ").toSet() + TENS

        /** First parts the word can be cut after, whatever follows. */
        val FIRSTS = ("väst öst nord syd väster söder norr öster över under järn stor lill kungs drottning skol park kyrko ring hamn sten björn sjö skog berg lång ny ny gammel " +
            "motor cykel trafik last buss tåg fram bak ut upp av på in till från mid midsommar hjort jön lin två tre fem sex sju riks läns års").split(" ").toSet()

        /** Words that only look glued together. */
        val WHOLE = setOf("station", "stationen", "olycka", "varning", "kvarn", "backa", "minuter")

        /** Parts whose sound the rules miss. */
        val PARTS = mapOf(
            "gatan" to "ɡˈɑːtan", "avfarten" to "ˈɑːvfˌɑːtən", "avfart" to "ˈɑːvfˌɑːt", "infarten" to "ˈɪnfˌɑːtən", "infart" to "ˈɪnfˌɑːt", "utfarten" to "ˈʉtfˌɑːtən", "utfart" to "ˈʉtfˌɑːt",
            "påfarten" to "pˈoːfˌɑːtən", "påfart" to "pˈoːfˌɑːt", "uppfart" to "ˈɵpfˌɑːt", "rondellen" to "rɔndˈɛlən", "rondell" to "rɔndˈɛl", "köping" to "ɕˈøːpɪŋ", "köpings" to "ɕˈøːpɪŋs",
            "bron" to "brˈuːn", "björn" to "bjˈœːrn", "björns" to "bjˈœːrns", "holm" to "hˈɔlm", "borg" to "bˈɔrj", "stan" to "stˈɑːn", "esplanaden" to "ɛsplanˈɑːdən", "allé" to "alˈeː", "allén" to "alˈeːn",
            "väst" to "vˈɛst", "öst" to "ˈœst", "stad" to "stˈɑːd", "in" to "ˈɪn", "av" to "ˈɑːv", "upp" to "ˈɵp", "till" to "tˈɪl", "kör" to "ɕˈøːr", "körning" to "ɕˈøːrnɪŋ", "körningen" to "ɕˈøːrnɪŋən",
            "drottning" to "drˈɔtnɪŋ", "års" to "ˈoːʂ", "kyrko" to "ɕˈyrkʊ", "ljus" to "jˈʉs", "ljuset" to "jˈʉsət", "varning" to "vˈɑːrnɪŋ", "centrum" to "sˈɛntrɵm", "motor" to "mˈuːtɔr", "man" to "mˈan",
            "lov" to "lˈoːv", "god" to "ɡˈuːd", "för" to "fˈøːr", "fort" to "fˈuːt", "kvarn" to "kvˈɑːrn", "fart" to "fˈɑːt", "hjort" to "jˈuːt", "jön" to "jˈœn", "lin" to "lˈɪn", "kasern" to "kasˈɛːrn", "marie" to "marˈiː", "lovisa" to "lʊvˈiːsa",
            "viadukten" to "viadˈɵktən", "viadukt" to "viadˈɵkt", "hov" to "hˈoːv", "kärr" to "ɕˈɛr", "årsta" to "ˈoːʂta", "kvarnen" to "kvˈɑːrnən", "odin" to "ˈuːdɪn", "gustav" to "ɡˈɵstav", "stock" to "stˈɔk",
        )

        /** Whole words: borrowed ones, and the everyday ones Swedish says shorter than it writes ("femti" for femtio). */
        val SOUNDS: Map<String, String> = """
            och=ɔ jag=jˈɑː du=dˈʉ han=han en=ɛn ett=ˈɛt den=dɛn det=dˈeː de=dɔm dem=dɔm din=dɪn ditt=dɪt min=mɪn är=ɛː i=iː in=ˈɪn på=poː av=ɑːv om=ɔm till=tɪl för=fœr att=at med=meː mot=muːt
            från=froːn men=mɛn som=sɔm har=hɑːr kan=kan mig=mˈɛj dig=dˈɛj sig=sˈɛj igen=ɪjˈɛn därefter=dˌɛːrˈɛftər genom=jˈeːnɔm under=ˈɵndər utan=ˈʉtan innan=ˈɪnan vid=viː ta=tˈɑː ut=ˈʉt ur=ʉr
            hundra=hˈɵndra tusen=tˈʉsən noll=nˈɔl två=tvˈoː tre=trˈeː fyra=fˈyːra fem=fˈɛm sex=sˈɛks sju=sxˈʉ åtta=ˈɔtːa nio=nˈiːu tio=tˈiːu elva=ˈɛlva tolv=tˈɔlv tretton=trˈɛtːɔn fjorton=fjˈuːtɔn
            femton=fˈɛmtɔn sexton=sˈɛkstɔn sjutton=sxˈɵtːɔn arton=ˈɑːtɔn nitton=nˈɪtːɔn tjugo=ɕˈʉɡʊ trettio=trˈɛtːɪ fyrtio=fˈœtɪ femtio=fˈɛmtɪ sextio=sˈɛkstɪ sjuttio=sxˈɵtːɪ åttio=ˈɔtːɪ nittio=nˈɪtːɪ
            första=fˈœʂta först=fˈœʂt tredje=trˈeːdjə fjärde=fjˈɛːrdə sjätte=sxˈɛtːə sjunde=sxˈɵndə åttonde=ˈɔtːɔndə nionde=nˈiːɔndə tionde=tˈiːɔndə
            sväng=svˈɛŋ skarpt=skˈarpt vänster=vˈɛnstər höger=hˈøːɡər fortsätt=fˈuːtsɛt rakt=rˈɑːkt korsningen=kˈɔʂnɪŋən korsning=kˈɔʂnɪŋ destination=dɛstɪnasxˈuːn anlänt=ˈanlɛnt framme=frˈamə avståndet=ˈɑːvstˌɔndət
            håll=hˈɔl stanna=stˈana kvar=kvˈɑːr följ=fˈœlj färjan=fˈɛrjan färja=fˈɛrja norrut=nˈɔrˌʉt söderut=sˈøːdərˌʉt österut=ˈœstərˌʉt västerut=vˈɛstərˌʉt nordöst=nʊrdˈœst nordväst=nʊrdvˈɛst sydöst=sydˈœst sydväst=sydvˈɛst
            kilometer=ɕˈiːlʊmˌeːtər meter=mˈeːtər minut=mɪnˈʉt minuter=mɪnˈʉtər timme=tˈɪmə timmen=tˈɪmən paket=pakˈeːt leverera=lɛvərˈeːra leverans=lɛvərˈans lämna=lˈɛmna hämta=hˈɛmta stopp=stˈɔp
            adress=adrˈɛs affär=afˈɛːr polis=pʊlˈiːs system=systˈeːm problem=prʊblˈeːm person=pɛʂˈuːn garage=ɡarˈɑːʃ garaget=ɡarˈɑːʃət bagage=baɡˈɑːʃ restaurang=rɛstʊrˈaŋ journal=sxʊrnˈɑːl telefon=tɛləfˈoːn kamera=kˈɑːməra
            kameror=kˈɑːmərʊr museum=mʉsˈeːɵm gymnasium=jymnˈɑːsɪɵm geni=ʃenˈiː energi=ɛnærʃˈiː ingenjör=ɪnʃənjˈøːr människa=mˈɛnɪsxa människor=mˈɛnɪsxʊr kanske=kˈanʃə chef=ʃˈeːf choklad=ʃʊklˈɑːd match=mˈatʃ lunch=lˈɵnʃ
            schema=ʃˈeːma kung=kˈɵŋ kö=kˈøː kön=kˈøːn kiosk=ɕˈɔsk kista=ɕˈɪsta solna=sˈoːlna oslo=ˈʊslʊ köpenhamn=ɕøːpənhˈamn göteborg=jøːtəbˈɔrj malmö=mˈalmøː uppsala=ˈɵpsˌɑːla örebro=øːrəbrˈuː umeå=ˈʉməoː gävle=jˈɛːvlə
            västerås=vɛstərˈoːs borås=bʊrˈoːs huddinge=hˈɵdɪŋə sverige=svˈɛrjə danmark=dˈanmark norge=nˈɔrjə sankt=saŋkt vasa=vˈɑːsa birger=bˈɪrjər jarls=jˈɑːls norr=nˈɔr norra=nˈɔra södra=sˈøːdra östra=ˈœstra västra=vˈɛstra
            stora=stˈuːra stor=stˈuːr lilla=lˈɪla gamla=ɡˈamla nya=nˈyːa sov=sˈoːv lov=lˈoːv bort=bˈɔt borta=bˈɔta vart=vˈat svart=svˈat vara=vˈɑːra var=vˈɑːr där=dˈɛːr här=hˈɛːr gärna=jˈɛːrna värld=vˈɛːrd
            karl=kˈɑːl olycka=ˈuːlˌykːa väglag=vˈɛːɡlˌɑːɡ trafik=trafˈiːk bensin=bɛnsˈiːn komma=kˈɔma kommer=kˈɔmər gjorde=jˈuːrdə sevärdhet=sˈeːvɛrdhˌeːt björn=bjˈœːrn vän=vˈɛn man=mˈan sen=sˈɛn sedan=sˈɛn köer=kˈøːər förort=fˈøːrˌuːt ni=nˈiː vi=vˈiː än=ɛn paus=pˈaʉs pausa=pˈaʉsa lördag=lˈœrdɑː regementet=rɛɡəmˈɛntət regements=rɛɡəmˈɛnts regissör=rɛʃɪsˈøːr religion=rɛlɪjˈuːn hastighet=hˈastɪɡhˌeːt student=stɵdˈɛnt
            erik=ˈeːrɪk dahl=dˈɑːl och=ɔ alströmer=ˈalstrœmər karlstad=kˈɑːlstad stockholm=stˈɔkhɔlm stockholms=stˈɔkhɔlms helsingborg=hɛlsɪŋbˈɔrj universitet=ɵnɪvɛʂɪtˈeːt universitetet=ɵnɪvɛʂɪtˈeːtət direkt=dɪrˈɛkt effekt=ɛfˈɛkt perfekt=pɛrfˈɛkt
        """.trim().split(Regex("\\s+")).associate { it.substringBefore('=') to it.substringAfter('=') }.let { words ->
            // "Tjugoåtta" is one word with the stress on its last part.
            words + TENS.flatMap { ten ->
                DIGITS.subList(1, 10).map { ten + it to words.getValue(ten).replace('ˈ', 'ˌ') + words.getValue(it) }
            }
        }
    }
}
