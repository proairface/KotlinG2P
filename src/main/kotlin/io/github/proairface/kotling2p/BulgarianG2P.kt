package io.github.proairface.kotling2p

/**
 * Bulgarian text to the IPA a Piper voice expects, by rule. The spelling says every sound; what it
 * leaves out is the stress, which can fall anywhere. That comes from [STEMS] (the words of directions,
 * of this kind of app and of common street names, with their stress), then from the word's ending.
 *
 * Written from the published rules of Bulgarian spelling and stress. espeak-ng's output was used to
 * compare against, never copied from.
 */
class BulgarianG2P {
    fun toEspeakIpa(text: String): String = RuleSpeech.transcribe(prepare(text), ::number, ::word) { LETTERS[it] }

    private fun prepare(text: String): String = text
        .replace(DOCTOR, "доктор ")
        .replace(SHORTENED) { m -> SHORT_FORMS.getValue(m.groupValues[1].lowercase()) + " " }
        .replace(ORDINAL) { m -> ordinal(m.groupValues[1].toInt(), m.groupValues[2]) }
        // "Един километър", where counting on its own is "едно".
        .replace(ONE_UNIT) { m -> "един " + when (m.groupValues[1]) { "км" -> "километър"; "м" -> "метър"; else -> "километър в час" } }
        .replace(UNIT) { m ->
            val (digits, unit) = m.destructured
            digits + when (unit) { "км" -> " километра"; "м" -> " метра"; else -> " километра в час" }
        }
        // "2 пратки" is "две пратки", where masculine words take "два".
        .replace(ONE_TWO) { m -> if (m.groupValues[1] == "1") "една " else if (m.groupValues[2].isEmpty()) "две " else m.groupValues[2] + "0 и две " }
        // Where a speaker takes a breath: after the turn, before the name of the road.
        .replace(BREATH) { m -> m.groupValues[1] + ", " + m.groupValues[2] }

    /** "3-тия" is "третия", "8-ми" is "осми", "2-ра" is "втора". */
    private fun ordinal(n: Int, ending: String): String {
        val base = if (n < 20) FIRSTS[n] else if (n % 10 == 0) TENS[n / 10] + "и" else TENS[n / 10] + " и " + FIRSTS[n % 10]
        return when {
            ending.endsWith("ия") -> base + "я"
            ending.endsWith("ият") -> base + "ят"
            ending.endsWith("ата") -> base.dropLast(1) + "ата"
            ending.endsWith("а") -> base.dropLast(1) + "а"
            ending.endsWith("о") -> base.dropLast(1) + "о"
            else -> base
        }
    }

    private fun word(raw: String): String {
        val w = raw.map { LATIN[RuleSpeech.foreignLetter(it)] ?: it.toString() }.joinToString("").filter { it in 'а'..'я' || it == MARK || it == 'ѝ' }.replace('ѝ', 'и')
        if (w.isEmpty()) return ""
        SOUNDS[w]?.let { return it }
        val plain = w.replace(MARK.toString(), "")
        val vowels = plain.indices.filter { plain[it] in VOWELS }
        val main = when {
            vowels.isEmpty() || plain in UNSTRESSED && MARK !in w -> -1
            MARK in w -> w.indexOf(MARK) - 1
            else -> stressed(plain, vowels)
        }
        return sounds(plain, vowels, main)
    }

    /** Where in [w] the stressed vowel is. */
    private fun stressed(w: String, vowels: List<Int>): Int {
        if (vowels.size == 1) return vowels[0]
        STEMS["$w."]?.let { return it }
        for (n in w.length downTo 2) STEMS[w.substring(0, n)]?.let { if (it < w.length) return it }
        for ((ending, back) in ENDINGS) if (w.endsWith(ending)) return vowels[maxOf(0, vowels.size - back)]
        // "Маршрут", "телефон": a word that ends in a consonant is mostly stressed at its end.
        return if (w.last() in VOWELS) vowels[vowels.size - 2] else vowels.last()
    }

    private fun sounds(w: String, vowels: List<Int>, main: Int): String {
        val out = ArrayList<String>()
        val place = vowels.indexOf(main)
        fun at(k: Int) = w.getOrElse(k) { ' ' }
        for (i in w.indices) {
            val c = w[i]
            val before = at(i - 1)
            val next = at(i + 1)
            val soft = before !in VOWELS && before != ' ' && before != 'ь' && before != 'й'
            // A lighter beat two before the main one, and the a dulls away from the stress.
            val nth = vowels.indexOf(i)
            // "Шестстотин" is stressed twice: with one stress, or a lighter second one, 600 was sometimes misheard.
            val mark = when { i == main -> "ˈ"; c == 'о' && w.startsWith("стотин", i - 2) -> "ˈ"; nth >= 0 && place - nth >= 2 && (place - nth) % 2 == 0 -> "ˌ"; else -> "" }
            val a = if (i == main || place - nth == 1) "a" else "ɐ"
            when (c) {
                'а' -> out += mark + a
                'ъ' -> out += mark + "ə"
                'о', 'у', 'е', 'и' -> {
                    if (c == 'е' && before == 'и' && i == w.length - 1) out += "e" else
                        out += mark + when (c) { 'о' -> "o"; 'у' -> "u"; 'е' -> "e"; else -> if (i == w.length - 1 && i > 0) "iː" else "i" }
                }
                'я', 'ю' -> {
                    if (!soft) out += "j" else if (before !in "лн") out += "ʲ"
                    out += mark + if (c == 'я') a else "u"
                }
                'ь' -> if (before !in "лн") out += "ʲ"
                'л' -> out += if (next in "еиюяь") "l" else "ɫ"
                'н' -> out += if (next in "юяь") "ɲ" else "n"
                'х' -> out += if (next == 'и') "ç" else "x"
                'щ' -> { out += "ʃ"; out += "t" }
                'д' -> if (next == 'ж' || next == 'з') out += if (next == 'ж') "dʒ" else "dz" else out += "d"
                'ж', 'з' -> if (before != 'д') out += if (c == 'ж') "ʒ" else "z"
                // "Пътна" keeps its t, "нощта" and "областта" say one long t.
                else -> if (c != before) out += CONSONANTS.getValue(c)
            }
        }
        return agree(out).joinToString("")
    }

    /** Voiced and voiceless: a cluster follows its last consonant, and a word ends voiceless. */
    private fun agree(s: MutableList<String>): List<String> {
        for (i in s.indices.reversed()) {
            val next = s.getOrNull(i + 1)
            when {
                next == null || next in VOICELESS -> TO_VOICELESS[s[i]]?.let { s[i] = it }
                next in TO_VOICELESS && next != "v" -> TO_VOICED[s[i]]?.let { s[i] = it }
            }
        }
        return s
    }

    private fun number(digits: String): List<String> = RuleSpeech.spell(digits, "запетая", ::below1000) { if (it == 1) listOf("хиляда") else (if (it == 2) listOf("две") else below1000(it)) + "хиляди" }

    private fun below1000(n: Int): List<String> {
        if (n < 20) return listOf(ONES[n])
        val parts = listOfNotNull(
            if (n >= 100) HUNDREDS[n / 100] else null,
            if (n % 100 >= 20) TENS[n % 100 / 10] else null,
            if (n % 100 in 1..19) ONES[n % 100] else if (n % 10 > 0) ONES[n % 10] else null,
        )
        return if (parts.size == 1) parts else parts.dropLast(1) + "и" + parts.last()
    }

    private companion object {
        const val MARK = '`'
        const val VOWELS = "аъоуеиюя"
        val CONSONANTS = mapOf(
            'б' to "b", 'в' to "v", 'г' to "ɡ", 'к' to "k", 'м' to "m", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'ф' to "f",
            'ц' to "ts", 'ч' to "tʃ", 'ш' to "ʃ", 'й' to "j", 'ы' to "i", 'э' to "e", 'ѝ' to "i",
        )
        val TO_VOICELESS = mapOf("b" to "p", "d" to "t", "ɡ" to "k", "z" to "s", "ʒ" to "ʃ", "v" to "f", "dʒ" to "tʃ", "dz" to "ts")
        val TO_VOICED = mapOf("p" to "b", "t" to "d", "k" to "ɡ", "s" to "z", "ʃ" to "ʒ", "tʃ" to "dʒ")
        val VOICELESS = setOf("p", "t", "k", "s", "ʃ", "f", "x", "ç", "ts", "tʃ")
        /** Latin letters in a name, as the nearest Bulgarian one. */
        val LATIN: Map<Char, String> = "aаbбcкdдeеfфgгhхiиjйkкlлmмnнoоpпqкrрsсtтuуvвwуyиzз".chunked(2).associate { it[0] to it.substring(1) } + ('x' to "кс") + listOf('ó' to "о", 'á' to "а", 'é' to "е", 'í' to "и", 'ú' to "у", 'à' to "а", 'è' to "е", 'ì' to "и", 'ò' to "о", 'ù' to "у", 'ě' to "е")
        val UNSTRESSED = "на по за да се не от до и в във с със към ще ви ми ти си ги го им че ли е са без при през над под му й".split(' ').toSet()
        val SOUNDS = mapOf("жп" to "ʒˌəpˈə", "гпс" to "dʒˌiːpiːˈes")

        /** Beginnings of words, or whole words where a dot follows, with a mark after the stressed vowel; the longest that fits counts. */
        val STEMS: Map<String, Int> = """
            зави`й дя`сн ля`в надя`сно наля`во дръ`ж кръгово` кръ`г кара`й ка`ра вземе`те. вле`з изле`з и`зход изхо`д оста`н остане`те. продължа`ва продълже`те. напре`д напра`во
            направе`те. пра`в обра`т заво`й заво` о`стър о`стр ле`к ря`з мину`т се`вер ю`г и`зток и`зточ за`пад северои`з югои`з североза`п югоза`п то`зи та`зи те`зи присти`гн сво`й
            сво`я ва`ш ме`тър ме`тр киломе`т у`лиц булева`р площа`д шосе` ра`мп разклоне`н кръсто`в отби`в отсе`ч мо`ст туне`л фе`рибот тра`фик заде`рж задръ`ст закъсне`н пра`т
            доста`в доставе`те. доставе`н спи`р адре`с но`мер вто`р пъ`рв тре`т четвъ`рт пе`т ше`ст се`дм о`см деве`ти десе`ти еди`н една`. едно`. две`ста три`ста че`тири четири`йсет
            че`тиристотин пе`тстотин ше`стстотин се`демстотин о`семстотин де`ветстотин се`дем о`сем де`вет де`сет едина`йс двана`йс трина`йс четирина`йс петна`йс шестна`йс седемна`йс
            осемна`йс деветна`йс два`йс три`йс петдесе`т ше`йс седемдесе`т осемдесе`т деветдесе`т хиля`д ну`л запета`я мо`же мо`га ня`ма са`мо о`ще. или`. кога`то като`. дока`то
            кои`то коя`то кое`то къде`. къде`то ко`лко то`лкова то`чк ве`че. сега`. та`ка така`. вси`ч все`к вся`к ня`к защо` ако`. да`ли. по`вече. по`сле преди`. око`ло. вътре`.
            въ`рху. ме`жду. бли`з дале`ч ведна`га. веднъ`ж ви`наги. ни`кога. и`ме вре`ме времето`. мя`ст места`. местата`. мястото`. местоположе`н ка`рт гласъ`т. гласа`. гласове`
            и`збор избере`те. маршру`т приложе`н пока`зв паро`л архи`в бе`лез беле`ж бусъ`т. буса`. за`пис запа`зв запи`св и`ска и`зтег изте`г заре`ж рабо`т по`лзв изпо`лзв тъ`рс
            търсе`н потърсе`те. въведе`те. добаве`те. оставе`те. докосне`те. провере`те. попълне`те. отбележе`те. стигне`те. пресече`те. проверя` прове`рк доба`в оста`в насо`ч
            настро`й устро`й телефо`н екра`н движе`н ско`рост скоростта`. о`бласт областта`. о`бщ гори`в цена`. цени`. зо`н ли`ни ле`нт ка`мер камио`н висо`к височи`н ни`с шири`н
            дължи`н тегло`. почи`в де`н дни`. дните`. ча`с часъ`т. часа`. часове`. пъ`т пъ`тя пътува`н пъ`тищ голя`м ма`лк ма`лък мно`го бъ`рз ба`в гото`в пра`зн затво`р отво`р
            свобо`д ли`пс тря`б обико`л ра`зход при`ход та`кс пла`т бъ`лгар бълга`ри е`вроп ива`н васи`л ле`в христо` бо`тев ва`зов стефа`н ца`р симео`н бори`с фердина`нд освободи`тел
            алекса`ндъ алекса`ндр константи`н дими`т гео`рги нико`ла никола`й пе`тър пе`тко мате`й климе`нт о`хрид ки`рил мето`ди мари`я каравело`в рако`в стамболи`й самуи`л калоя`н
            асе`н аспару`х кру`м омурта`г тра`к свети`. света`. нау`м со`фи пло`вдив ва`рн бурга`с ру`се. ста`р заго`р пле`вен сли`вен ви`дин казанлъ`к кюстенди`л пе`рник до`брич
            шу`мен ха`сково я`мбол вели`ко тъ`рново тъ`рновс га`брово ви`тош ри`л пири`н родо`п ду`нав че`рн бя`л бе`л зеле`н черве`н си`н но`в голе`м съедине`н септе`мври окто`мври
            ное`мври деке`мври я`нуари февруа`ри апри`л майо`р генера`л полко`вник капита`н до`ктор акаде`мик профе`сор примо`р черномо`р помори`й приста`н индустриа`л наро`д буди`тел
            моги`л ора`ч влада`я ниша`в осо`гов е`рма дру`г гради`н па`рк парки`н га`ра гара`ж живо`т до`лн го`рн го`ре. до`лу. сре`д изгре`в за`лез младо`ст лю`лин наде`жд мо`р
            и`скър мари`ц ту`ндж предпочита`н указа`н напо`мн разстоя`н съобще` пробле`м про`фил сигна`л райо`н ве`рси депо`. ра`дар оконча`т о`фис магази`н бензи`н болни`ц учи`лищ
            университе`т ле`тищ поща` це`нтъ це`нтр кварта`л къ`щ вхо`д ета`ж апартаме`нт клие`нт пока`за внима`н оби`кол цари` ца`ри съ`бот неде`л понеде`л вто`рник сря`да четвъ`ртък
            пе`тък дне`с у`тре вче`ра зада`й да`й теглото`. имена`. номера`. да`нък ве`чер ма`ркер то`пъл я`рък ме`синг пя`сък пря`кор ре`чник дне`вни ди`зел ни`кой о`пит о`тказ
            по`дпис ся`каш лю`ксем едното`. едната`. тако`в така`в и`нтер интерва`л синхронизи`р старти`р центри`р вода`т горива`та. страна`та. цена`та. диа`м километра`ж ра`диус
            доказа`т сто`йн стойността`. самоли`ч първонача`л благода`р многоета`ж бензиноста`н о`тгов петро`л систе`м стра`ниц о`бяд следо`бед по`лунощ со`фтуер ко`съм депото`.
            отно`во. гото`во. мо`ля. бла`год здраве`й
        """.trim().split(Regex("\\s+")).associate { it.replace(MARK.toString(), "") to it.indexOf(MARK) - 1 }

        /** Endings with the stressed vowel counted from the end. */
        val ENDINGS: List<Pair<String, Int>> = listOf(
            "цията" to 4, "ията" to 4, "ция" to 3, "ции" to 3, "ението" to 4, "ение" to 3, "ения" to 3, "енията" to 4, "анието" to 4, "ание" to 3, "ания" to 3, "анията" to 4, "яние" to 3, "ството" to 3, "ство" to 2,
            "ирането" to 4, "иране" to 3, "уване" to 3, "аване" to 3, "яване" to 3, "ането" to 4, "янето" to 4, "ане" to 3, "яне" to 3, "енето" to 3, "ене" to 2, "ете" to 2, "айте" to 3, "яйте" to 3, "ийте" to 2,
            "ителен" to 3, "ителна" to 3, "ително" to 3, "ителни" to 3, "телят" to 3, "тел" to 2, "ският" to 3, "ската" to 3, "ските" to 3, "ското" to 3, "ичната" to 3, "ичните" to 3, "ически" to 3, "остта" to 1, "ост" to 2,
            "ката" to 3, "ките" to 3, "ата" to 3, "ята" to 3, "ите" to 3, "ото" to 3, "ът" to 2, "ят" to 2, "ия" to 3, "ов" to 2, "ев" to 2, "ова" to 3, "ева" to 3, "ер" to 1, "ат" to 2, "ен" to 2, "ин" to 2,
        )
        val BREATH = Regex("""(дясно|ляво|надясно|наляво|направо|изход|изхода|изток|запад|север|юг|югоизток|югозапад|североизток|северозапад|кръговото|останете|рампата) (по \S|за да|към|завийте|дръжте|влезте|излезте|карайте)""", RegexOption.IGNORE_CASE)
        val ORDINAL = Regex("""(?<![\d.,])(\d{1,2})-?(вият|рият|тият|мият|вия|рия|тия|мия|ви|ри|ти|ми|вата|рата|тата|мата|ва|ра|та|ма|во|ро|то|мо)(?!\p{L})""")
        val ONE_TWO = Regex("""(?<![\d.,])(?:(1)|((?:\d*[02-9])??)2) (?=(?:пратк|доставк|спирк|минут|тон|седмиц|стотинк)\p{L}*)""")
        val ONE_UNIT = Regex("""(?<![\d.,])1 ?(км/ч|км|м)(?![\p{L}/])""")
        val UNIT = Regex("""(?<!\d)(\d[\d.,]*) ?(км/ч|км|м)(?![\p{L}/])""")
        val DOCTOR = Regex("""(?<!\p{L})[дД]-р (?=\p{L})""")
        val SHORT_FORMS = mapOf(
            "бул" to "булевард", "ул" to "улица", "пл" to "площад", "акад" to "академик", "проф" to "професор", "ген" to "генерал", "св" to "свети", "кап" to "капитан", "полк" to "полковник", "инж" to "инженер", "арх" to "архитект",
        )
        val SHORTENED = Regex("""(?<!\p{L})(бул|ул|пл|акад|проф|ген|св|кап|полк|инж|арх)\. ?(?=[\p{L}\d])""", RegexOption.IGNORE_CASE)
        val LETTERS: Map<Char, String> = mapOf(
            'a' to "а`", 'b' to "бе`", 'c' to "це`", 'd' to "де`", 'e' to "е`", 'f' to "еф`", 'g' to "ге`", 'h' to "ха`", 'i' to "и`", 'j' to "йо`та", 'k' to "ка`", 'l' to "е`л", 'm' to "е`м", 'n' to "е`н", 'o' to "о`",
            'p' to "пе`", 'q' to "ку`", 'r' to "е`р", 's' to "е`с", 't' to "те`", 'u' to "у`", 'v' to "ве`", 'w' to "дубълве`", 'x' to "и`кс", 'y' to "и`грек", 'z' to "зе`т",
            'а' to "а`", 'б' to "бъ`", 'в' to "въ`", 'г' to "гъ`", 'д' to "дъ`", 'е' to "е`", 'ж' to "жъ`", 'з' to "зъ`", 'и' to "и`", 'к' to "къ`", 'л' to "лъ`", 'м' to "мъ`", 'н' to "нъ`", 'о' to "о`", 'п' to "пъ`", 'р' to "ръ`",
            'с' to "съ`", 'т' to "тъ`", 'у' to "у`", 'ф' to "фъ`", 'х' to "хъ`", 'ц' to "цъ`", 'ч' to "чъ`", 'ш' to "шъ`",
        )
        val FIRSTS = "- първи втори трети четвърти пети шести седми осми девети десети единайсети дванайсети тринайсети четиринайсети петнайсети шестнайсети седемнайсети осемнайсети деветнайсети".split(' ')
        val ONES = "нула едно два три четири пет шест седем осем девет десет единайсет дванайсет тринайсет четиринайсет петнайсет шестнайсет седемнайсет осемнайсет деветнайсет".split(' ')
        val TENS = "- - двайсет трийсет четирийсет петдесет шейсет седемдесет осемдесет деветдесет".split(' ')
        val HUNDREDS = "- сто двеста триста четиристотин петстотин шестстотин седемстотин осемстотин деветстотин".split(' ')
    }
}
