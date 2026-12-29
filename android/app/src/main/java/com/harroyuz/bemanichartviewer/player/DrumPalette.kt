package com.harroyuz.bemanichartviewer.player

// Konami GITADORA GALAXY WAVE DELTA's default (Type A) lane order and colors.
// https://p.eagate.573.jp/game/gfdm/gitadora_galaxywave_delta/p/img/howto/top/howto_game_04.png
// These display shades are adapted for contrast on the viewer's dark background.
internal enum class DrumLane(val argb: Long, val pedal: Boolean = false) {
    LC(0xFFF55CE6),
    HH(0xFF4CA6FF),
    LP(0xFFF55CE6, pedal = true),
    SN(0xFFFFE52A),
    HT(0xFF9CE12A),
    BD(0xFFB285FF, pedal = true),
    LT(0xFFFF6081),
    FT(0xFFFF942F),
    CY(0xFF4CA6FF),
}
