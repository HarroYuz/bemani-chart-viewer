package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Laser
import com.harroyuz.bemanichartviewer.player.LaserEnds
import com.harroyuz.bemanichartviewer.player.laserEnds
import com.harroyuz.bemanichartviewer.player.laserSlamDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class LaserRenderingTest {
    @Test fun interleavedKnobsAndSlamsPreservePhraseBoundaries() {
        val segments = listOf(
            Laser(true, 0.0, .1f, 2.0, .3f),
            Laser(false, 1.0, .9f, 3.0, .7f),
            Laser(true, 2.0, .3f, 2.0, .9f),
            Laser(true, 2.0, .9f, 4.0, .9f),
            Laser(true, 5.0, .9f, 6.0, .2f),
        )
        assertEquals(listOf(
            LaserEnds(true, false), LaserEnds(true, true), LaserEnds(false, false),
            LaserEnds(false, true), LaserEnds(true, true),
        ), laserEnds(segments))
    }

    @Test fun explicitPhraseFlagsKeepTouchingIndependentPhrasesSeparate() {
        val segments = listOf(
            Laser(true, 0.0, .1f, 2.0, .3f, true, true),
            Laser(true, 2.0, .3f, 2.0, .9f, true, false),
            Laser(true, 2.0, .9f, 4.0, .1f, false, true),
        )
        assertEquals(listOf(LaserEnds(true, true), LaserEnds(true, false), LaserEnds(false, true)), laserEnds(segments))
    }

    @Test fun slamArrowFollowsPhysicalMovementEvenOutsideLanesAndWithMirror() {
        val right = Laser(true, 2.0, -.5f, 2.0, 1.5f)
        val left = Laser(false, 2.0, 1f, 2.0, 0f)
        assertEquals(1, laserSlamDirection(right, false))
        assertEquals(-1, laserSlamDirection(right, true))
        assertEquals(-1, laserSlamDirection(left, false))
        assertEquals(1, laserSlamDirection(left, true))
        assertEquals(0, laserSlamDirection(right.copy(end = 2.25), false))
        assertEquals(0, laserSlamDirection(right.copy(to = right.from), false))
    }
}
