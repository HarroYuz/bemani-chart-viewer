package com.harroyuz.bemanichartviewer.player

/** The same recording can have a different count-in in each game. */
internal object CommunityTiming {
    fun start(number: Int, owner: String): Int? = when (number) {
        38868 -> when (owner) {
            "GTDR-0305" -> -332
            "IIDX-daydream" -> 2668
            else -> null
        }
        5 -> 12.takeIf { owner == "DDR-0DDo1ilPDQoIoPd8ol9OPO1IPbi9ii6d" }
        11 -> 12.takeIf { owner == "DDR-PD9lP16dllbPqbdIO0Ii0I8D1I90QIIl" }
        918 -> when (owner) {
            "GTDR-0403" -> 8
            "DDR-lO68Q0iPIOiOIDDd8dOPoiql9OI81DQ0" -> 12
            else -> null
        }
        890 -> when (owner) {
            "GTDR-0021" -> 12
            "IIDX-jetworld" -> 448
            else -> null
        }
        23196 -> (-48).takeIf { owner == "SDVX-6" }
        24818 -> when (owner) {
            "GTDR-0403", "DDR-lO68Q0iPIOiOIDDd8dOPoiql9OI81DQ0" -> 872
            else -> null
        }
        26668 -> when (owner) {
            "DDR-6oI9d9lO6Q0iDD8dIIO08qIODiqiIqDl", "SDVX-2222" -> 12
            else -> null
        }
        32580 -> when (owner) {
            "DDR-PO9Pl1q896bDDl89qQb98D80DQoPio1I", "SDVX-1547" -> 12
            else -> null
        }
        58135 -> 12.takeIf { owner == "IIDX-aa_amuro" }
        36052 -> when (owner) {
            "DDR-6P18lOliIQqIO6Di0PP8iDlDQ01b0o0q" -> 8
            "IIDX-max300" -> 220
            else -> null
        }
        43325 -> when (owner) {
            "GTDR-0504", "IIDX-_kodomo" -> 2128
            else -> null
        }
        62863 -> when (owner) {
            "SDVX-2188" -> 16
            "IIDX-tpiece_2", "DDR-oIOq6lQQPoD1q11Qiq6dDI6l8DdoQ169" -> 20
            else -> null
        }
        35408 -> (-3896).takeIf { owner == "IIDX-quasar" }
        4770 -> (-3856).takeIf { owner == "IIDX-quasar" }
        53105 -> when (owner) {
            "GTDR-0619", "IIDX-concert", "IIDX-concertd", "SDVX-1098" -> -1700
            "DDR-qoD0olPq6qbOi6bbPllOib0q1i16iI1O" -> 12
            else -> null
        }
        53166 -> when (owner) {
            "IIDX-dualstr", "DDR-9b60DI1OQddDI6D9D1qPoDPODD19Db8d" -> 16
            else -> null
        }
        63195 -> 16.takeIf { owner == "DDR-006i1i6OOl1bPdql9ID8o6QQ6IIiqP0P" }
        54075 -> when (owner) {
            "IIDX-volaquas", "SDVX-1910" -> 12
            "DDR-QldQ19DlqDbq1l091q0l1Q1qD6ldQ6qi" -> 16
            else -> null
        }
        else -> null
    }
}

internal fun fitsChart(durationMs: Long, notes: IntArray): Boolean {
    val end = notes.maxOrNull() ?: return false
    return durationMs in 15_000..180_000 && durationMs - end in -9_000..16_000
}
