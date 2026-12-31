package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.data.compareGtdrDtx
import java.io.File

/** Local-only audit of an authorized pair of charts. Outputs counts, not individual notes. */
object GtdrDifficultyAudit {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size in 3..4) { "Usage: instrument lower.dtx higher.dtx [toleranceMs]" }
        val style = Style.valueOf(args[0].uppercase())
        require(style in listOf(Style.DRUM, Style.GUITAR, Style.BASS))
        val lower = File(args[1]); val higher = File(args[2])
        require(lower.isFile && higher.isFile) { "Specify two authorized local DTX files" }
        val result = compareGtdrDtx(lower.readText(), higher.readText(), style, args.getOrNull(3)?.toDouble() ?: 5.0)
        println("instrument=$style lower=${result.lowerOnsets} higher=${result.higherOnsets} exactMatched=${result.matched} timingMatched=${result.timingMatched} lowerOnly=${result.lowerOnly} higherOnly=${result.higherOnly} higherOnlyNearRetained=${result.higherOnlyNearRetained} subset=${result.lowerIsSubset}")
    }
}
