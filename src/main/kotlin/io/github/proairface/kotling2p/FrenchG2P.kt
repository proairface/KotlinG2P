package io.github.proairface.kotling2p

/**
 * French text to the IPA a Piper voice expects, by rule. French spelling says how to read a word far
 * better than how to write one: which last letters are silent, when "n" only colours the vowel before
 * it, and when a silent "s" comes back before a vowel ("dans une"). Words that break the rules are in
 * [SOUNDS] or, respelled, in [RESPELLED].
 *
 * Written from the published rules of French spelling. espeak-ng's output was used to compare
 * against, never copied from.
 */
class FrenchG2P {
    fun toEspeakIpa(text: String): String =
        RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] }

    private fun prepare(text: String): String = text
        .replace('’', '\'')
        .replace(ORDINAL) { m ->
            val n = m.groupValues[1].toInt()
            if (n == 1) (if (m.groupValues[2] == "er") "premier" else "première") else ordinal(n)
        }
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1]) + " " }
        .replace(UNIT) { m -> m.groupValues[1] + " " + UNITS.getValue(m.groupValues[2]) }
        // "6 mètres" is "si mètres", but the 6 of "A 6 vers Lyon" keeps its s.
        .replace(BEFORE_CONSONANT) { m -> m.groupValues[1] + CLIPPED.getValue(m.groupValues[2]) + " " }
        // The letter that comes back before a vowel is written as an extra one: "dansz avenue".
        .replace(LIAISON) { m -> m.groupValues[1] + LINKS.getValue(m.groupValues[1].lowercase()) + " " }
        .replace(EAST, "$1esst")

    private fun ordinal(n: Int): String {
        val words = below1000(n)
        val last = words.last()
        val stem = when { last == "cinq" -> "cinqu"; last == "neuf" -> "neuv"; else -> last.removeSuffix("e").removeSuffix("s").let { if (last == "trois") "trois" else it } }
        return (words.dropLast(1) + (stem + "ième")).joinToString(" ")
    }

    private fun word(raw: String): String {
        // "l'hôtel" and "d'Agde": the short word before the apostrophe leans on the next.
        val cut = raw.lastIndexOf('\'')
        if (cut in 1 until raw.length - 1) {
            val head = raw.substring(0, cut)
            return (ELIDED[head] ?: word(head)) + word(raw.substring(cut + 1))
        }
        val word = raw.filter { it != '\'' }.map { if (it in ACCENTED) it else RuleSpeech.foreignLetter(it) }
            .joinToString("").replace("œ", "oe").replace("æ", "é").filter { it in 'a'..'z' || it in ACCENTED }
        if (word.isEmpty()) return ""
        SOUNDS[word]?.let { return it }
        val sounds = sounds(RESPELLED[word] ?: word.replace(COUNT, "cont").replace(AULT, "au"))
        if (word in UNSTRESSED) return sounds
        // The stress falls on the last vowel that is really said.
        val at = sounds.indexOfLast { it in FULL_VOWELS }.takeIf { it >= 0 } ?: return sounds
        return sounds.substring(0, at) + "ˈ" + sounds.substring(at)
    }

    private fun sounds(w: String): String {
        val out = StringBuilder()
        val end = spokenEnd(w)
        var i = 0
        fun at(k: Int) = w.getOrNull(k) ?: ' '
        fun vowel(k: Int) = at(k) in VOWELS
        fun starts(s: String) = w.startsWith(s, i)
        /** Whether an n or m at [k] only makes the vowel before it nasal. */
        fun nasal(k: Int) = at(k) in "nm" && !vowel(k + 1) && at(k + 1) !in "nmh"
        fun add(ipa: String, n: Int) { out.append(ipa); i += n }
        while (i < end) {
            val c = w[i]
            val next = at(i + 1)
            when {
                // Vowels that n or m turns nasal, longest spelling first.
                (starts("ain") || starts("ein") || starts("aim") || starts("eim")) && nasal(i + 2) -> add("ɛ̃", 3)
                starts("oin") && nasal(i + 2) -> add("wɛ̃", 3)
                (starts("ien") || starts("yen")) && nasal(i + 2) && (at(i + 3) != 't' || COMES.containsMatchIn(w)) -> add("jɛ̃", 3)
                starts("éen") && nasal(i + 2) -> add("eɛ̃", 3)
                starts("ean") && nasal(i + 2) || starts("aen") && nasal(i + 2) -> add("ɑ̃", 3)
                starts("en") && i + 2 >= w.trimEnd('s').length && i > 1 -> add("ɛ̃", 2)
                c in "aeâ" && nasal(i + 1) -> add("ɑ̃", 2)
                c in "iyî" && nasal(i + 1) -> add("ɛ̃", 2)
                c in "oô" && nasal(i + 1) -> add("ɔ̃", 2)
                starts("um") && i + 2 == w.length && i > 1 && w != "parfum" -> add("ɔm", 2)
                c == 'u' && nasal(i + 1) && at(i - 1) !in "aeo" -> add("œ̃", 2)
                // "Travail", "feuille", "famille".
                starts("ueil") -> add("œj", if (at(i + 4) == 'l') 5 else 4)
                starts("euil") || starts("ouil") && (at(i + 4) == 'l') -> add(if (c == 'e') "œj" else "uj", if (at(i + 4) == 'l') 5 else 4)
                (starts("ail") || starts("eil")) && (at(i + 3) == 'l' || i + 3 >= w.trimEnd('s').length) -> add(if (c == 'a') "aj" else "ɛj", if (at(i + 3) == 'l') 4 else 3)
                starts("ill") && i > 0 && (!vowel(i - 1) || at(i - 1) == 'u' && at(i - 2) in "gq") && vowel(i + 3) && !VILLE.containsMatchIn(w) -> add("ij", 3)
                starts("eau") -> add("o", 3)
                starts("oeu") -> add(if (closed(w, i + 3, end)) "œ" else "ø", 3)
                starts("au") -> add(if (at(i + 2) == 'r') "ɔ" else "o", 2)
                starts("aî") || starts("ei") || starts("ai") && at(i + 2) != 'ï' -> add("ɛ", 2)
                starts("ay") && vowel(i + 2) || starts("ey") && vowel(i + 2) -> add("ɛj", 2)
                starts("ay") || starts("ey") -> add("ɛ", 2)
                starts("oy") && vowel(i + 2) -> add("waj", 2)
                starts("uy") && vowel(i + 2) -> add("yij", 2)
                starts("oi") || starts("oî") || starts("oy") -> add("wa", 2)
                starts("oe") -> add(if (closed(w, i + 2, end)) "ɛ" else "e", 2)
                starts("ou") || starts("oû") || starts("où") -> add(if (vowel(i + 2) && (i + 2 < end - 1 || at(i + 2) != 'e')) "w" else "u", 2)
                starts("oo") -> add("u", 2)
                (starts("eu") || starts("eû")) -> add(if (closed(w, i + 2, end) && at(i + 2) !in "sx") "œ" else "ø", 2)
                starts("ge") && at(i + 2) in "aoâô" -> add("ʒ", 2)
                c == 'e' -> add(e(w, i, end), 1)
                c in "éë" && !(c == 'ë' && closed(w, i + 1, end)) -> add("e", 1)
                c in "èêë" -> add("ɛ", 1)
                c in "aàâ" -> add("a", 1)
                c in "iîïy" -> when {
                    vowel(i + 1) && i + 1 < end && !(next == 'e' && i + 2 >= w.trimEnd('s').length) -> add(if (i > 1 && at(i - 1) in "lr" && at(i - 2) in "bcdfgptv") "ij" else "j", 1)
                    else -> add("i", 1)
                }
                c == 'ô' -> add("o", 1)
                c == 'o' -> add(if (closed(w, i + 1, end) && !(at(i + 1) == 's' && vowel(i + 2))) "ɔ" else "o", 1)
                c in "uûùü" -> add("y", 1)
                // Consonants.
                c == next && c !in "cgs" && !vowel(i) -> i++ // a double letter is said once
                starts("sch") -> add("ʃ", 3)
                starts("ch") -> add(if (at(i + 2) in "rln") "k" else "ʃ", 2)
                starts("ph") -> add("f", 2)
                starts("th") -> add("t", 2)
                starts("gn") -> add("ɲ", 2)
                starts("qu") -> add("k", 2)
                starts("gu") && at(i + 2) in "eiéèêy" -> add("ɡ", 2)
                starts("cqu") -> add("k", 3)
                starts("cc") -> add(if (at(i + 2) in "eiéèêy") "ks" else "k", 2)
                starts("sc") && at(i + 2) in "eiéèêy" -> add("s", 2)
                starts("ck") -> add("k", 2)
                starts("ss") -> add("s", 2)
                starts("gg") -> add("ɡ", 2)
                c == 'c' -> add(if (next in "eiéèêy") "s" else "k", 1)
                c == 'ç' -> add("s", 1)
                c == 'g' -> add(if (next in "eiéèêy") "ʒ" else "ɡ", 1)
                c == 'h' -> i++
                c == 'j' -> add("ʒ", 1)
                c == 'r' -> add("ʁ", 1)
                c == 's' -> add(if (i > 0 && vowel(i - 1) && vowel(i + 1)) "z" else "s", 1)
                c == 't' && TION.matchesAt(w, i) && at(i - 1) != 's' -> add("s", 1)
                c == 'x' -> add(if (IEME.matchesAt(w, i)) "z" else if (i == 1 && at(0) in "eé" && (vowel(2) || at(2) == 'h')) "ɡz" else "ks", 1)
                c == 'w' -> add("w", 1)
                else -> add(c.toString(), 1)
            }
        }
        return out.toString()
    }

    /** Where the silent letters at the end of [w] begin. */
    private fun spokenEnd(w: String): Int {
        val last = w.last()
        if (w.length < 3 && last != 'e') return w.length
        if (SPOKEN_ENDING.containsMatchIn(w)) return w.length
        var end = w.length
        // "Premier" and "traverser" end in an é, "vers" and "hiver" in a spoken r.
        if (w.endsWith("er") || w.endsWith("ers")) return w.lastIndexOf('r') + if (spokenEr(w)) 1 else 0
        THEY.find(w)?.let { return w.length - 3 }
        while (end > 1 && w[end - 1] in "stdxzpg") {
            // The g of "long" and "Bourg" is silent; the vowel letters stop the search.
            end--
        }
        if (end < w.length && w[end - 1] in "nm" && w.length - end >= 1) return end
        // A last e is silent; the consonant before it is not.
        if (end > 1 && w[end - 1] == 'e' && (end == w.length || w.substring(end) == "s") && w.any { it in VOWELS && it != 'e' || it == 'e' } && w.take(end - 1).any { it in VOWELS }) return end - 1
        return end
    }

    private fun spokenEr(w: String) = w.count { it in VOWELS } == 1 || w in SPOKEN_ER

    /** Whether the vowel before [k] is in a closed syllable: two consonants after it, or a spoken one at the end. */
    private fun closed(w: String, k: Int, end: Int): Boolean {
        if (k >= end) return false
        val a = w[k]
        if (a in VOWELS) return false
        val b = w.getOrNull(k + 1) ?: return true
        if (k + 1 >= end) return true
        if (b in VOWELS) return false
        if (b == 'h' || a == 'g' && b == 'n') return k + 2 >= end
        return !(b in "lr" && a in "bcdfgptv") || k + 2 >= end
    }

    private fun e(w: String, i: Int, end: Int): String {
        val after = w.substring(i + 1)
        if (after == "r" || after == "rs") return if (spokenEr(w)) "ɛ" else "e"
        if (after == "z" || after == "d" || after == "ds") return "e"
        if (after == "t" || after == "ts") return "ɛ"
        if (closed(w, i + 1, end) || w.getOrNull(i + 1) == 'x') return "ɛ"
        // "Avenue", "boulevard": dropped between two single consonants, past the first syllable.
        val first = w.take(i).none { it in VOWELS }
        val single = i >= 2 && w[i - 1] !in VOWELS && (w[i - 2] in VOWELS || i >= 3 && (w[i - 2] == w[i - 1] || w[i - 2] in "nm" && w[i - 3] in VOWELS))
        return if (!first && (single || w[i - 1] in VOWELS)) "" else "ə"
    }

    private fun number(digits: String): List<String> =
        RuleSpeech.spell(digits, "virgule", ::below1000) { if (it == 1) listOf("mille") else below1000(it) + "mille" }

    private fun below1000(n: Int): List<String> = when {
        n < 17 -> listOf(ONES[n])
        n < 20 -> listOf("diz", ONES[n - 10])
        n < 70 -> {
            val ten = TENS[n / 10]
            when (n % 10) { 0 -> listOf(ten); 1 -> listOf(ten, "et", "un"); else -> listOf(if (ten == "vingt") "vinte" else ten, ONES[n % 10]) }
        }
        n == 71 -> listOf("soixante", "et", "onze")
        n < 80 -> listOf("soixante") + below1000(n - 60)
        n < 100 -> listOf("quatre", "vingt") + if (n == 80) emptyList() else below1000(n - 80)
        else -> (if (n < 200) emptyList() else listOf(CLIPPED[(n / 100).toString()] ?: ONES[n / 100])) + "cent" + if (n % 100 == 0) emptyList() else below1000(n % 100)
    }

    private companion object {
        const val VOWELS = "aeiouyàâéèêëîïôûùü"
        const val ACCENTED = "àâéèêëîïôûùüç"
        const val FULL_VOWELS = "aeiouyɛɔøœɑ"
        val VILLE = Regex("vill|^mill|tranquill|^lill|achill|gill|pupill|distill|cyrill")
        /** "They" forms, whose -ent is silent: "tournent", "peuvent". */
        val THEY = Regex("(?:aient|[aiu]issent|[ai]ssent|nnent|[^é]quent|urnent|rsent|stent|isent|ttent|ngent|ndent|glent|rtent|euvent|rvent|mptent|gnent|chent)$")
        val COMES = Regex("(?:v|[^ao]t)ient$|^tient$")
        val TION = Regex("ti(?:on|el|eu|aire)")
        val COUNT = Regex("compt")
        val AULT = Regex("aul[tdx]s?$")
        val IEME = Regex("xième")
        /** Endings whose last consonants are said after all. */
        val SPOKEN_ENDING = Regex("(?:[^o]ct|est|ept|sst|[aiu]x|[aio][mnrt]?pus|irus|inus|otus|onus|ocus|arius|ps|oz|[^o]ing)$(?<!eaux|aux|oux|eux|ieux|aix|oix|dessus|ouest.|vous|nous|champs|temps|corps|tous|sous|dessous|prix|paix)")
        val SPOKEN_ER = "mer fer hiver cher fier ver hier super enfer amer travers divers univers envers alger thiers weber wagner kléber schuman auber auger niger quimper".split(' ').toSet()
        val ELIDED = mapOf("l" to "l", "d" to "d", "s" to "s", "n" to "n", "j" to "ʒ", "c" to "s", "m" to "m", "t" to "t", "qu" to "k", "jusqu" to "ʒysk", "aujourd" to "oʒuʁd")
        val UNSTRESSED = "le la les de des du à a au aux et en dans sur vers pour par ou votre vous ce que dansz lesz desz auxz enn vousz".split(' ').toSet()
        /** Said in a way no spelling gives away. */
        val SOUNDS = mapOf(
            "le" to "lə", "la" to "la", "les" to "le", "de" to "də", "des" to "de", "du" to "dy", "ce" to "sə", "ces" to "se", "je" to "ʒə", "me" to "mə", "ne" to "nə", "se" to "sə", "te" to "tə", "que" to "kə", "mes" to "me", "ses" to "se",
            "lesz" to "lez", "desz" to "dez", "cesz" to "sez", "dansz" to "dɑ̃z", "auxz" to "oz", "vousz" to "vuz", "nousz" to "nuz", "deuxz" to "døz", "troisz" to "tʁwaz", "enn" to "ɑ̃n", "unn" to "œ̃n", "champsz" to "ʃˈɑ̃z", "grandt" to "ɡʁɑ̃t", "petitt" to "pətit", "êtesz" to "ɛtz", "saintt" to "sɛ̃t",
            "et" to "e", "est" to "ɛ", "esst" to "ˈɛst", "es" to "ɛ", "à" to "a", "a" to "a", "au" to "o", "aux" to "o", "ou" to "u", "où" to "u", "en" to "ɑ̃", "un" to "ˈœ̃", "une" to "yn", "dans" to "dɑ̃", "votre" to "vɔtʁ", "êtes" to "ɛt", "y" to "i",
            "deux" to "dˈø", "six" to "sˈis", "sii" to "sˈi", "sept" to "sˈɛt", "huit" to "yˈit", "huii" to "yˈi", "neuf" to "nˈœf", "dix" to "dˈis", "dii" to "dˈi", "diz" to "dˈiz", "vingt" to "vˈɛ̃", "vinte" to "vˈɛ̃t", "cinq" to "sˈɛ̃k", "mille" to "mˈil", "cent" to "sˈɑ̃", "onze" to "ˈɔ̃z",
            "monsieur" to "məsjˈø", "femme" to "fˈam", "fils" to "fˈis", "sens" to "sˈɑ̃s", "août" to "ˈut", "sud" to "sˈyd", "nord" to "nˈɔʁ", "ouest" to "wˈɛst", "second" to "səɡˈɔ̃", "seconde" to "səɡˈɔ̃d", "secondes" to "səɡˈɔ̃d", "pied" to "pjˈe", "clef" to "klˈe", "bus" to "bˈys", "tram" to "tʁˈam", "parking" to "paʁkˈiŋ", "zoo" to "zo", "quai" to "kˈe",
            "reims" to "ʁˈɛ̃s", "metz" to "mˈɛs", "caen" to "kˈɑ̃", "laon" to "lˈɑ̃", "rouen" to "ʁuˈɑ̃", "agen" to "aʒˈɛ̃", "jean" to "ʒˈɑ̃", "auxerre" to "osˈɛʁ", "bruxelles" to "bʁysˈɛl", "aix" to "ˈɛks", "alès" to "alˈɛs", "jaurès" to "ʒoʁˈɛs", "john" to "dʒˈɔn", "juin" to "ʒyˈɛ̃", "leclerc" to "ləklˈɛʁ", "nancy" to "nɑ̃sˈi", "gérard" to "ʒeʁˈaʁ", "saint" to "sˈɛ̃", "sainte" to "sˈɛ̃t",
            "saint-ouen" to "sɛ̃twˈɛ̃", "arras" to "aʁˈas", "calvados" to "kalvadˈos", "tournus" to "tuʁnˈy", "gers" to "ʒˈɛʁs", "lens" to "lˈɑ̃s", "blum" to "blˈum", "schuman" to "ʃumˈan", "kennedy" to "kenedˈi", "roosevelt" to "ʁozvˈɛlt", "churchill" to "ʃœʁʃˈil", "wilson" to "wilsˈɔn", "washington" to "waʃiŋtˈɔn", "tour" to "tˈuʁ", "android" to "ɑ̃dʁoˈid", "diagnostic" to "djaɡnostˈik", "david" to "davˈid", "philip" to "filˈip", "verdun" to "vɛʁdˈœ̃", "palmieri" to "palmjeʁˈi", "internet" to "ɛ̃tɛʁnˈɛt", "tous" to "tˈus", "gps" to "ʒepeˈɛs",
        )
        /** Written the way the rules would need it. */
        val RESPELLED: Map<String, String> = ("tabac taba, banc ban, blanc blan, franc fran, blancs blan, porc por, marc mar, outil outi, fusil fuzi, gentil genti, persil persi, automne autone, condamné condané, sculpteur sculteur, baptiste batiste, " +
            "examen examin, lycée licée, faubourg faubour, bourg bour, solidarité solidarité, clemenceau clémanceau, moulins moulin, desmoulins démoulin, descartes décarte, estienne étienne, ledru ledru, montparnasse monparnasse, montmartre monmartre, montpellier monpélié, montreuil monreuil, " +
            "orient oriant, client cliant, ingrédient ingrédiant, orléans orléan, vosges vôge, cours cour, secours secour, concours concour, toujours toujour, velours velour, gambetta gambéta, dessous deçou, dessus deçu, pays péï, coordonnées cohordonnées, coordonnée cohordonnée, zone zône, zones zônes, leclercq leclerque, compte conte, plus plu, jésus jézu, nuits nui, août oute, chœur keur, orchestre orkestre, archange arkange, christophe cristofe, michel michel, michelet michelet, bach bak, munich munik, zurich zurik").split(", ").associate { it.substringBefore(' ') to it.substringAfter(' ') }
        /** Words whose silent last letter is said before a vowel, and that letter. */
        val LINKS = mapOf("les" to "z", "des" to "z", "ces" to "z", "dans" to "z", "aux" to "z", "vous" to "z", "nous" to "z", "deux" to "z", "trois" to "z", "champs" to "z", "êtes" to "z", "en" to "n", "un" to "n", "grand" to "t", "petit" to "t", "saint" to "t")
        val LIAISON = Regex("""\b(les|des|ces|dans|aux|vous|nous|deux|trois|champs|êtes|en|un|grand|petit|saint)[ -](?=[aeiouyâàéèêîôœ]|h(?!all|aut|éros|ollan|uit|ong|âl|ame|arl|av|avre))(?!onz|oui|yv|une? |et )""", RegexOption.IGNORE_CASE)
        val EAST = Regex("""([lL]'|[- ]|^)[eE]st(?=$|[,.;:]| sur| vers| pour| pendant)(?<!on est|tion est)""")
        val CLIPPED = mapOf("6" to "sii", "8" to "huii", "10" to "dii")
        val BEFORE_CONSONANT = Regex("""((?:^|[^\d.,\p{Lu}]) ?)(?<!\p{Lu} )(6|8|10) (?=[bcdfgjklmnpqrstvw])""")
        val ORDINAL = Regex("""\b(\d{1,3})(er|re|ère|ème|eme|e)\b""")
        val UNITS = mapOf("km" to "kilomètres", "m" to "mètres", "km/h" to "kilomètres heure")
        val UNIT = Regex("""(\d) ?(km/h|km|m)(?![\p{L}/])""")
        val SHORT_FORMS = mapOf("Av" to "avenue", "Bd" to "boulevard", "Bld" to "boulevard", "Pl" to "place", "St" to "saint", "Ste" to "sainte", "Dr" to "docteur", "Gal" to "général", "Mal" to "maréchal", "Imp" to "impasse", "Rte" to "route", "Fg" to "faubourg")
        val SHORTENED = Regex("""\b(Av|Bd|Bld|Pl|Ste|St|Dr|Gal|Mal|Imp|Rte|Fg)(?:\. ?|[ -])(?=\p{L})""")
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "ah", 'b' to "bé", 'c' to "cé", 'd' to "dé", 'e' to "euh", 'f' to "effe", 'g' to "gé", 'h' to "ache", 'i' to "ii", 'j' to "ji", 'k' to "ka", 'l' to "elle", 'm' to "emme", 'n' to "enne", 'o' to "oh",
            'p' to "pé", 'q' to "ku", 'r' to "erre", 's' to "esse", 't' to "té", 'u' to "uh", 'v' to "vé", 'w' to "doublevé", 'x' to "ixe", 'y' to "igrec", 'z' to "zède",
        )
        val ONES = "zéro un deux trois quatre cinq six sept huit neuf dix onze douze treize quatorze quinze seize".split(' ')
        val TENS = "- dix vingt trente quarante cinquante soixante".split(' ')
    }
}
