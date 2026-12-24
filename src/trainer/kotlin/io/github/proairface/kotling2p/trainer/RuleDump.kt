package io.github.proairface.kotling2p.trainer

import io.github.proairface.kotling2p.BulgarianG2P
import io.github.proairface.kotling2p.DutchG2P
import io.github.proairface.kotling2p.CzechG2P
import io.github.proairface.kotling2p.GreekG2P
import io.github.proairface.kotling2p.SlovakG2P
import io.github.proairface.kotling2p.FinnishG2P
import io.github.proairface.kotling2p.FrenchG2P
import io.github.proairface.kotling2p.G2P
import io.github.proairface.kotling2p.GermanG2P
import io.github.proairface.kotling2p.HungarianG2P
import io.github.proairface.kotling2p.ItalianG2P
import io.github.proairface.kotling2p.PolishG2P
import io.github.proairface.kotling2p.PortugueseG2P
import io.github.proairface.kotling2p.RomanianG2P
import io.github.proairface.kotling2p.SpanishG2P
import io.github.proairface.kotling2p.SwedishG2P
import io.github.proairface.kotling2p.UkrainianText

/** Reads lines from stdin and prints what a language's reader makes of them: `RuleDump es`. */
object RuleDump {
    @JvmStatic
    fun main(args: Array<String>) {
        val speak: (String) -> String = when (args[0]) {
            "nl" -> DutchG2P()::toEspeakIpa
            "en" -> G2P()::toEspeakIpa
            "de" -> GermanG2P()::toEspeakIpa
            "fr" -> FrenchG2P()::toEspeakIpa
            "pt" -> PortugueseG2P()::toEspeakIpa
            "ro" -> RomanianG2P()::toEspeakIpa
            "bg" -> BulgarianG2P()::toEspeakIpa
            "sv" -> SwedishG2P()::toEspeakIpa
            "cs" -> CzechG2P()::toEspeakIpa
            "el" -> GreekG2P()::toEspeakIpa
            "sk" -> SlovakG2P()::toEspeakIpa
            "fi" -> FinnishG2P()::toEspeakIpa
            "es" -> SpanishG2P()::toEspeakIpa
            "it" -> ItalianG2P()::toEspeakIpa
            "pl" -> PolishG2P()::toEspeakIpa
            "hu" -> HungarianG2P()::toEspeakIpa
            else -> UkrainianText()::toEspeakIpa
        }
        val out = java.io.PrintStream(System.out, true, "UTF-8")
        generateSequence(::readLine).forEach { out.println(speak(it)) }
    }
}
