package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Dtx
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.player.DrumLane
import org.junit.Assert.assertEquals
import org.junit.Test

class DrumPaletteTest {
    @Test fun nineDrumLanesMatchOfficialOrderAndColorFamilies() {
        val expected = listOf(
            Triple(0x1A, "LC", 0xFFF55CE6),
            Triple(0x11, "HH", 0xFF4CA6FF),
            Triple(0x1B, "LP", 0xFFF55CE6),
            Triple(0x12, "SN", 0xFFFFE52A),
            Triple(0x14, "HT", 0xFF9CE12A),
            Triple(0x13, "BD", 0xFFB285FF),
            Triple(0x15, "LT", 0xFFFF6081),
            Triple(0x17, "FT", 0xFFFF942F),
            Triple(0x16, "CY", 0xFF4CA6FF),
        )
        assertEquals(expected.size, DrumLane.entries.size)
        for ((index, entry) in expected.withIndex()) {
            val (channel, name, argb) = entry
            assertEquals(1 shl index, Dtx.mask(channel, Style.DRUM))
            assertEquals(name, DrumLane.entries[index].name)
            assertEquals(argb, DrumLane.entries[index].argb)
        }
        assertEquals(listOf(2, 5), DrumLane.entries.filter { it.pedal }.map { it.ordinal })
        assertEquals(Dtx.mask(0x11, Style.DRUM), Dtx.mask(0x18, Style.DRUM))
        assertEquals(Dtx.mask(0x1B, Style.DRUM), Dtx.mask(0x1C, Style.DRUM))
        assertEquals(Dtx.mask(0x16, Style.DRUM), Dtx.mask(0x19, Style.DRUM))
    }
}
