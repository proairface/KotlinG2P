package io.github.proairface.kotling2p

/**
 * Brazilian Portuguese text to the IPA a Piper voice expects, by rule. The spelling gives the stress
 * (the written accent, else the last syllable but one, or the last after r, l, z, i, u and nasals) and
 * nearly every sound; whether a stressed e or o is open ("nova") or closed ("novo") is only partly
 * written, so that comes from word endings and a list.
 *
 * Written from the published rules of Portuguese spelling. espeak-ng's output was used to compare
 * against, never copied from.
 */
class PortugueseG2P {
    // The Portuguese voice Faber takes a breath at a colon more often than at a comma (measured on twelve directions).
    fun toEspeakIpa(text: String): String = join(RuleSpeech.transcribe(breathe(prepare(text)), ::number, ::word) { LETTERS[it] }.replace(", ", ": "))

    private fun prepare(text: String): String = text
        .replace(ORDINAL) { m ->
            val n = m.groupValues[1].toInt()
            val said = (if (n >= 10) listOf(TENTHS[n / 10]) else emptyList()) + if (n % 10 > 0) listOf(FIRSTS[n % 10]) else emptyList()
            said.joinToString(" ") { if (m.groupValues[2] == "ª" || m.groupValues[2] == "a") it.dropLast(1) + "a" else it }
        }
        // "2 saídas" is "duas saídas": the words Detour says after a number that are feminine.
        .replace(FEMININE) { m -> (if (m.groupValues[1] == "1") "uma " else "duas ") }
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1]) + " " }
        .replace(UNIT) { m -> m.groupValues[1] + " " + UNITS.getValue(m.groupValues[2]).let { if (m.groupValues[1] == "1") it.replace("metros", "metro") else it } }

    /** Where a speaker takes a breath in a direction: after the turn, before the name of the road. */
    private fun breathe(text: String) = BREATH.replace(text) { m -> m.groupValues[1] + ", " + m.groupValues[2] }

    /** Across words: a last e before a vowel is a clear i ("vire à"), an s before a voiced sound a z ("dos Araújos"). */
    private fun join(ipa: String): String = LINKED_S.replace(LINKED_E.replace(ipa, "i "), "z ").replace("õ", "o\u0303").replace("ũ", "u\u0303")

    private fun word(raw: String): String {
        val word = raw.replace("'", "").map { if (it in ACCENTED) it else RuleSpeech.foreignLetter(it) }.joinToString("")
            .replace('ü', 'u').filter { it in 'a'..'z' || it in ACCENTED }
        if (word.isEmpty()) return ""
        SOUNDS[word]?.let { return it }
        if ('à' in word) return word(word.replace('à', 'a'))
        if (word.length > 7 && word.endsWith("mente")) return sounds(word.dropLast(5), true).replace('ˈ', 'ˌ') + "mˈeɪŋtʃy"
        return sounds(RESPELLED[word] ?: RESPELLED[word.removeSuffix("s")]?.plus("s") ?: word.replace("onex", "onecs").replace("flex", "flecs").replace(TRANS, "tranz"), word !in UNSTRESSED)
    }

    /** One vowel that can carry stress: where it sits in the output, and which letter it was. */
    private class Nucleus(val at: Int, val letter: Char, val letterAt: Int)

    private fun sounds(w: String, stressed: Boolean): String {
        val out = ArrayList<String>()
        val nuclei = ArrayList<Nucleus>()
        val primary = if (stressed) stressAt(w) else -1
        fun at(k: Int) = w.getOrElse(k) { ' ' }
        fun vowel(k: Int) = at(k) in VOWELS
        /** Whether the m or n at [k] only makes the vowel before it nasal. */
        fun nasal(k: Int) = at(k) in "mn" && !vowel(k + 1) && at(k + 1) != 'h'
        val stem = w.trimEnd('s').length
        var i = 0
        while (i < w.length) {
            val c = w[i]
            val next = at(i + 1)
            var used = 1
            if (c in VOWELS) {
                val main = i == primary
                val last = i == stem - 1 && !main
                val glide = c != next && next in "iu" && (c !in "iy" || i + 2 == w.length) && i + 1 != primary && !hiatus(w, i + 1)
                var ipa: String
                when {
                    c == 'ã' && next == 'o' -> { ipa = "ɐ̃ʊ̃"; used = 2 }
                    c == 'ã' && next == 'e' -> { ipa = "ɐ̃y"; used = 2 }
                    c == 'ã' -> ipa = "ɐ̃"
                    c == 'õ' && next == 'e' -> { ipa = "õj"; used = 2 }
                    c == 'õ' -> ipa = "õ"
                    // "Falam" ends like "ão", only without the stress.
                    c == 'a' && next == 'm' && i + 2 == w.length && !main -> { ipa = "ɐ̃ʊ̃"; used = 2 }
                    nasal(i + 1) -> {
                        val closing = if (at(i + 2) in "pb") "m" else "ŋ"
                        ipa = when (c) { 'a', 'â', 'á' -> "ɐ̃"; 'e', 'ê', 'é' -> "eɪ"; 'i', 'í', 'y' -> "i"; 'u', 'ú' -> "ũ"; else -> "o" } + closing
                        used = 2
                        // A double "mm"/"nn" in a name is said once.
                        if (at(i + 2) in "mn" && at(i + 1) == at(i + 2)) used = 1
                    }
                    // The weak i, e, u or o before the last vowel: "história", "água".
                    c in "ieuo" && !main && i > 0 && next in "aeo" && i + 1 == stem - 1 && primary < i -> ipa = if (c in "ie") "j" else "w"
                    c == 'o' && next == 'u' && i + 1 != primary -> { ipa = "ow"; used = 2 }
                    glide -> {
                        ipa = vowelSound(w, i, main) + if (next == 'i') "ɪ" else "ʊ"; used = 2
                    }
                    last && c == 'a' -> ipa = "æ"
                    last && c == 'e' -> ipa = "y"
                    last && c == 'o' -> ipa = "ʊ"
                    else -> ipa = vowelSound(w, i, main)
                }
                if (ipa != "j" && ipa != "w") nuclei += Nucleus(out.size, c, i)
                out += if (main) "ˈ$ipa" else ipa
            } else {
                val soft = next in "eiéêíy"
                val before = at(i - 1)
                when {
                    c == 'c' && next == 'h' -> { out += "ʃ"; used = 2 }
                    c == 's' && next == 'h' -> { out += "ʃ"; used = 2 }
                    c == 'l' && next == 'h' -> { out += "lj"; used = 2; if (at(i + 2) == 'i') out[out.lastIndex] = "lj" }
                    c == 'n' && next == 'h' -> { out += "ɲ"; used = 2 }
                    c == 'p' && next == 'h' -> { out += "f"; used = 2 }
                    c == 't' && next == 'h' -> { out += "t"; used = 2 }
                    c == 'q' && next == 'u' -> { out += if (at(i + 2) in "aoáãâ" || SPOKEN_U.containsMatchIn(w)) "kw" else "k"; used = 2 }
                    c == 'g' && next == 'u' && vowel(i + 2) -> { out += if (at(i + 2) in "aoáãâ" || SPOKEN_U.containsMatchIn(w)) "ɡw" else "ɡ"; used = 2 }
                    c in "sx" && next == 'c' && at(i + 2) in "eiéêí" && (c == 's' || at(i - 1) == 'e') -> { out += "s"; used = 2 }
                    c == 's' && next == 'ç' -> { out += "s"; used = 2 }
                    c == 's' && next == 's' -> { out += "s"; used = 2 }
                    c == 's' -> out += if (i > 0 && vowel(i - 1) && vowel(i + 1) || next in "bdgmnlrv" && i > 0) "z" else "s"
                    c == 'z' -> out += if (i == w.lastIndex) "s" else "z"
                    c == 'x' -> out += when {
                        i == 1 && before in "eê" && (vowel(2) || at(2) == 'h') -> "z"
                        i == 1 && before == 'e' -> "s"
                        i == w.lastIndex -> "ks"
                        else -> "ʃ"
                    }
                    c == 'ç' -> out += "s"
                    c == 'c' && next == 'c' && at(i + 2) in "eiéêí" -> { out += "ks"; used = 2 }
                    c == 'c' -> { out += if (soft) "s" else "k"; if (next == 'c' || next == 'k') used = 2 }
                    c == 'g' -> out += if (soft) "ʒ" else "ɡ"
                    c == 'j' -> out += "ʒ"
                    c == 'r' && next == 'r' -> { out += "x"; used = 2 }
                    c == 'r' -> out += when {
                        i == 0 || before in "nls" -> "x"
                        i == w.lastIndex -> "r"
                        vowel(i + 1) -> if (vowel(i - 1)) "ɾ" else "r"
                        else -> "ɾə"
                    }
                    c == 'l' && !vowel(i + 1) -> { out += if (next == 'l') "" else if (before == 'u' || before == 'ú') (if (i == w.lastIndex) "w" else "l") else if (before in "oó" && i == w.lastIndex) "l" else "ʊ" }
                    c in "td" -> {
                        val hiss = next in "iíy" || next == 'e' && i + 1 == stem - 1 && i + 1 != primary
                        out += if (!hiss) c.toString() else if (c == 't') "tʃ" else "dʒ"
                        if (next == c) used = 2
                    }
                    c == 'h' -> Unit
                    (c == 'm' || c == 'n') && !(c == next) -> out += c.toString()
                    c == next -> Unit
                    else -> out += c.toString()
                }
            }
            i += used
        }
        // A longer word gets a lighter beat on its first vowel, so it doesn't run flat, and so does a shorter one
        // that goes on after the stress: "direita".
        val main = nuclei.indexOfFirst { it.letterAt == primary }
        if (main >= 2 || main == 1 && nuclei.size > 2) nuclei[0].let { out[it.at] = "ˌ" + out[it.at] }
        return out.joinToString("")
    }

    /** An i or u that is a syllable of its own after a vowel: "raiz", "rainha", "ruim". */
    private fun hiatus(w: String, k: Int): Boolean {
        val rest = w.substring(k + 1)
        return rest.startsWith("nh") || rest == "z" || rest == "l" || rest == "r" || rest == "m" || rest == "n" || Regex("^(?:n|m|l|r)[^aeiouháéíóúâêôãõ]").containsMatchIn(rest)
    }

    private fun vowelSound(w: String, i: Int, main: Boolean): String {
        val c = w[i]
        val next = w.getOrElse(i + 1) { ' ' }
        return when (c) {
            'á', 'a' -> if (next in "mn" && c == 'a') (if (main || w.getOrElse(i + 2) { ' ' } == 'h') "ɐ̃" else "æ") else "a"
            'â' -> "ɐ̃"
            'é' -> if (next in "mn") "e" else "ɛ"
            'ê' -> "e"
            'ó' -> "ɔ"
            'ô' -> "o"
            'í', 'i', 'y' -> "i"
            'ú', 'u' -> if (main && next == 'n' && w.getOrNull(i + 2) == 'h') "ũ" else "u"
            'e' -> if (main && next !in "mniu" && (w in OPEN || OPEN_E.containsMatchIn(w.substring(i)) && w !in CLOSED)) "ɛ" else "e"
            'o' -> if (main && next !in "mnu" && (w in OPEN || OPEN_O.containsMatchIn(w.substring(i)) && w !in CLOSED)) "ɔ" else "o"
            else -> "e"
        }
    }

    /** The index in [w] of the vowel that carries the stress, or -1. */
    private fun stressAt(w: String): Int {
        val written = w.indexOfLast { it in "áéíóúâêô" }
        if (written >= 0) return written
        val tilde = w.indexOfLast { it in "ãõ" }
        if (tilde >= 0) return tilde
        if (w.endsWith("iu")) return w.length - 2
        // The vowels that make a syllable: a weak i or u after another vowel, and the u of qu and gu, don't.
        val beats = w.indices.filter { k ->
            w[k] in VOWELS && !(w[k] in "iu" && k > 0 && w[k - 1] in "aeou" && !hiatus(w, k) && !(w[k - 1] == 'u' && w[k] == 'u') && !(k > 1 && w[k - 1] == 'u' && w[k - 2] in "qg")) &&
                !(w[k] == 'u' && k > 0 && w[k - 1] in "qg" && w.getOrElse(k + 1) { ' ' } in VOWELS)
        }
        if (beats.isEmpty()) return w.indexOfFirst { it in VOWELS }
        val late = LATE.containsMatchIn(w) || w.last() in "iuy"
        return if (late || beats.size == 1) beats.last() else beats[beats.size - 2]
    }

    private fun number(digits: String): List<String> =
        RuleSpeech.spell(digits, "vírgula", ::below1000) { if (it == 1) listOf("mil") else below1000(it) + "mil" }

    private fun below1000(n: Int): List<String> = when {
        n < 20 -> listOf(ONES[n])
        n < 100 -> listOf(TENS[n / 10]) + if (n % 10 == 0) emptyList() else listOf("e", ONES[n % 10])
        n == 100 -> listOf("cem")
        else -> listOf(HUNDREDS[n / 100]) + if (n % 100 == 0) emptyList() else listOf("e") + below1000(n % 100)
    }

    private companion object {
        const val VOWELS = "aeiouyáéíóúâêôãõ"
        const val ACCENTED = "áàâãéêíóôõúüç"
        val LINKED_E = Regex("y (?=[ˈˌ]?[aeiouɐɛɔæũõ])")
        val LINKED_S = Regex("s (?=[ˈˌ]?[aeiouɐɛɔæũõbdɡʒvzmnlɲ])")
        /** The last syllable is stressed: a final consonant other than s, or a nasal that isn't am or em. */
        val LATE = Regex("(?:[rlzxkgdtbcpf]|[iou]m|[iou]ns|[iu]s|[ou]n)$")
        val SPOKEN_U = Regex("cinquent|lingui|tranqui|frequen|sequ[eê]n|aguent|pingui|sequestr|equino|unguent")
        /** What follows a stressed e or o that is open, whatever the word. */
        val OPEN_E = Regex("^e(?:l$|la|lo|r[tnvl]|rr|ro$|ros$|ct|pt|ss[ao]$|tr[oa]|tros|dr|c$|g[ao]|gue|que|be$|cem?$|t$|gr)")
        val OPEN_O = Regex("^o(?:l$|r[tdnm][ea]|r[tnd]es|rt[ae]s|va|vas|ta$|tas$|tes?$|la$|las$|li|le|pi|p[ea]|c[aeo]$|que|gi|d[eao]$|br[ea]|str[ae]|st[ae]|sa$|ss[ao]$|tr[ea]|r[aeo]$|lt[ae]|rr[ea])")
        val OPEN = "pegue deve leve breve neve reta metro metros centímetro quero nove dezenove sete dezessete dez serra terra norte leste oeste nordeste sudeste noroeste sudoeste celeste esta estas nesta nestas desta destas caracteres espera qualquer estiver houver tiver puder repete resto prefere começa perde pede altere afeta perto aberto correto direto oeste foto fotos logo loja lojas moto motos maior maiores menor menores melhor melhores redor major suor mulher mulheres quer colher letra letras erra sexta festa testa posto postos horas hora blocos novos porto portos corpos vozes podem pode rose hermes tijuca coleta completo completa trajeto discreta deserto ferro velho velha velhos hotel nosso nossa sol sós queiroga".split(' ').toSet()
        val CLOSED = "sobre este estes ele eles seta hoje erro erros toda todo todos todas moço força".split(' ').toSet()
        val UNSTRESSED = "a as o os de do da dos das em no na nos nas ao aos e ou por pelo pela pelos pelas com se que lhe me te sem".split(' ').toSet()
        val SOUNDS = mapOf(
            "à" to "ˌaː", "às" to "ˌaːs", "a" to "a", "as" to "as", "o" to "ʊ", "os" to "ʊs", "e" to "i", "de" to "dʒy", "do" to "dʊ", "da" to "da", "dos" to "dʊs", "das" to "das", "em" to "eɪŋ", "no" to "nʊ", "na" to "na", "nos" to "nʊs", "nas" to "nas", "ao" to "aʊ", "aos" to "aʊs",
            "ou" to "ow", "por" to "pur", "para" to "pˌaɾæ", "com" to "koŋ", "se" to "sy", "mantenha" to "mˌɐ̃ŋtˈeɲæ", "que" to "ky", "um" to "ˈũŋ", "uma" to "ˈumæ", "muito" to "mwˈiŋtʊ", "muita" to "mwˈiŋtæ", "muitos" to "mwˈiŋtʊs", "muitas" to "mwˈiŋtæs", "luís" to "lwˈis", "luiz" to "lwˈis", "é" to "ˈɛ", "são" to "sˈɐ̃ʊ̃",
            "stop" to "stˈɔpi", "pizza" to "pˈitsæ", "wilson" to "wˈiʊsoŋ", "washington" to "wˈɔʃiŋtoŋ", "shopping" to "ʃˈɔpiŋ", "john" to "dʒˈɔŋ", "kennedy" to "kˈenedʒi", "gps" to "ʒˌepeˈɛsi", "wi" to "wˈaɪ", "fi" to "fˈaɪ",
        )
        /** Written the way the rules would need it. */
        val RESPELLED: Map<String, String> = ("táxi tácsi, táxis tácsis, próximo próssimo, próxima próssima, máximo mássimo, máxima mássima, fixo ficso, fixa ficsa, tóxico tócsico, sexo secso, anexo anecso, oxigênio ocsigênio, trouxe trousse, auxílio aussílio, sexto sesto, texto testo, " +
            "maxi macsi, saxofone sacsofone, conexão conecsão, reflexo reflecso, complexo complecso, flexível flecsível, moraes moráis, novaes nováis, paes páis, goes góis, góes góis, queiroz queirós, vaz vás, thomaz tomás, assis assís, lopes lópes, gomes gômes, alves álves, chaves cháves, nunes núnes, " +
            "brooklin bruclin, higienópolis igienópolis, obrigado obrigádo, trânsito trânzito, rubem rúbem, ruben rúben, nelson nélson, edson édson, anderson ânderson, jefferson jéferson, milton mílton, newton níuton, airton áirton, ayrton áirton, elton élton, hilton rílton, itaim itaím, jardim jardim").split(", ").associate { it.substringBefore(' ') to it.substringAfter(' ') }
        val TRANS = Regex("trans(?=[aeiouáéíó])")
        val FIRSTS = "- primeiro segundo terceiro quarto quinto sexto sétimo oitavo nono".split(' ')
        val TENTHS = "- décimo vigésimo trigésimo quadragésimo quinquagésimo sexagésimo septuagésimo octogésimo nonagésimo".split(' ')
        val ORDINAL = Regex("""(?<![\d.,])([1-9]\d?)\.?([ªº°])""")
        val BREATH = Regex("""(esquerda|direita|saída|frente|norte|sul|leste|oeste|nordeste|sudeste|noroeste|sudoeste|metros|quilômetros|rotatória|giratório) (na \p{Lu}|no \p{Lu}|em \p{Lu}|em direção|para \p{L}+ \p{L}|vire|pegue|mantenha|e (?:continue|siga|pegue|vire))""")
        val FEMININE = Regex("""(?<![\d.,])([12]) (?=(?:saída|entrega|parada|rua|hora|faixa|encomenda|caixa|tonelada)s?\b)""")
        val UNITS = mapOf("km" to "quilômetros", "m" to "metros", "km/h" to "quilômetros por hora")
        val UNIT = Regex("""(?<!\d)(\d[\d.,]*) ?(km/h|km|m)(?![\p{L}/])""")
        val SHORT_FORMS = mapOf("Av" to "avenida", "R" to "rua", "Pç" to "praça", "Pça" to "praça", "Al" to "alameda", "Tv" to "travessa", "Rod" to "rodovia", "Est" to "estrada", "Dr" to "doutor", "Dra" to "doutora", "Prof" to "professor", "Profa" to "professora", "Pe" to "padre", "Cel" to "coronel", "Gen" to "general", "Gov" to "governador", "Eng" to "engenheiro", "Sta" to "santa", "Sto" to "santo", "S" to "são", "Pres" to "presidente")
        val SHORTENED = Regex("""\b(Av|R|Pça|Pç|Al|Tv|Rod|Est|Dra|Dr|Profa|Prof|Pe|Cel|Gen|Gov|Eng|Sta|Sto|S|Pres)\. ?(?=\p{L})""")
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "á", 'b' to "bê", 'c' to "cê", 'd' to "dê", 'e' to "é", 'f' to "éfe", 'g' to "gê", 'h' to "agá", 'i' to "í", 'j' to "jóta", 'k' to "cá", 'l' to "éle", 'm' to "eme", 'n' to "ene", 'o' to "ó",
            'p' to "pê", 'q' to "quê", 'r' to "érre", 's' to "ésse", 't' to "tê", 'u' to "ú", 'v' to "vê", 'w' to "dábliu", 'x' to "xis", 'y' to "ípsilom", 'z' to "zê",
        )
        val ONES = ("zero um dois três quatro cinco seis sete oito nove dez onze doze treze quatorze quinze dezesseis dezessete dezoito dezenove").split(' ')
        val TENS = "- dez vinte trinta quarenta cinquenta sessenta setenta oitenta noventa".split(' ')
        val HUNDREDS = "- cento duzentos trezentos quatrocentos quinhentos seiscentos setecentos oitocentos novecentos".split(' ')
    }
}
