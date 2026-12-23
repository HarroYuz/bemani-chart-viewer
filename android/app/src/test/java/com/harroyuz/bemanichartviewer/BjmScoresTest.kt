package com.harroyuz.bemanichartviewer

import com.harroyuz.bemanichartviewer.data.Game
import com.harroyuz.bemanichartviewer.data.Style
import com.harroyuz.bemanichartviewer.score.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class BjmScoresTest {
    private fun uint(value: Long): ByteArray {
        var n = value
        val bytes = mutableListOf<Byte>()
        while ((n and 127L.inv()) != 0L) {
            bytes += (n or 128L).toByte()
            n = n ushr 7
        }
        bytes += n.toByte()
        return bytes.toByteArray()
    }
    private fun num(tag: Int, v: Long) = uint(tag * 8L) + uint(v)
    private fun blob(tag: Int, b: ByteArray) = uint(tag * 8L + 2) + uint(b.size.toLong()) + b
    private fun str(tag: Int, s: String) = blob(tag, s.encodeToByteArray())
    private fun packed(tag: Int, vararg values: Int) =
        blob(tag, values.fold(byteArrayOf()) { a, i -> a + uint(i.toLong()) })
    private fun f64(tag: Int, v: Double) =
        uint(tag * 8L + 1) + ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putDouble(v).array()
    private fun frame(flag: Int, message: ByteArray) =
        ByteBuffer.allocate(5).put(flag.toByte()).putInt(message.size).array() + message
    private fun reply(message: ByteArray, status: Int = 0) =
        frame(0, message) + frame(128, "grpc-status: $status\r\n".encodeToByteArray())
    private fun score(payload: ByteArray) = reply(blob(1, payload) + num(2, 1))
    private val metadata = """{"MDX":{"mdb":{"2":"old","3":"current"}},"M32":{"hot":{"11":"hot"},"mdb":{"11":"current"}},"KFC":{"mdb":{"6":"old","7":"current"}}}"""
    private val dance = blob(1, num(1, 38572) + str(3, "VOLAQUAS") + str(5, "Artist") + num(6, 20) +
        str(7, "5 11 15 18 19 0 11 15 18 19"))
    private val band = blob(1, num(1, 610) + packed(3, 0,635,805,905,996,0,705,790,935,999,0,625,785,855,965) +
        str(38, "DAY DREAM") + packed(41, 0, 0, 0)) +
        blob(1, str(38, "I think about you") + packed(3, 0,220,305,395,0,0,180,490,585,0,0,0,0,0,0)) +
        blob(1, num(1, 2) + str(38, "Deleted") + packed(41, 1, 1, 1)) +
        blob(1, num(1, 4) + str(38, "Classic") + num(45, 1))
    private val volt = blob(1, num(1, 1910) + blob(2, str(2, "VOLAQUAS") + str(4, "Artist") + num(16, 6)) +
        blob(3, num(1, 70)) + blob(3, num(1, 140)) + blob(3, num(1, 170)) +
        blob(3, byteArrayOf()) + blob(3, num(1, 193)))

    private fun asset(name: String) = when (name) {
        "ver.json" -> metadata.encodeToByteArray()
        "KFC_mdb_7.bin" -> volt
        "MDX_mdb_3.bin" -> dance
        "M32_mdb_11.bin" -> band
        "M32_hot_11.bin" -> packed(1, 610)
        else -> error("unexpected public resource $name")
    }

    @Test fun ddrHasEmptyFramedRequestAndDpSkipsDummyDifficulty() {
        val snapshot = BjmScores.fetch(Game.DDR, ::asset, { method, body ->
            assertEquals("GetDdrScores", method)
            assertArrayEquals(ByteArray(5), body)
            score(num(1, 38572) + num(2, 7) + num(3, 1) + num(4, 7) + num(5, 958000) +
                num(6, 1894000500L) + num(7, 10) + str(100, "extension"))
        }, {}, { 153 })
        assertEquals(153L, snapshot.updated)
        val row = snapshot.rows.single()
        assertEquals(Style.DP, row.style)
        assertEquals(1800, row.chart.level)
        assertEquals(Pool.GOLD, row.chart.pool)
        assertEquals(1040, row.rating)
        assertEquals("FC", row.lamp)
        assertEquals(1894000500L, row.time)
    }

    @Test fun bandHandlesZeroIdZigZagMetadataAndNonSequentialSlotOrder() {
        val database = BjmScores.musicDatabase(Game.GTDR, ::asset).first
        assertEquals("0000", database.chart(0, 1).key.id)
        assertEquals(Pool.REMOVED, database.chart(1, 1).pool)
        assertEquals(Pool.CLASSIC, database.chart(2, 1).pool)
        assertEquals(Pool.HOT, database.chart(305, 4).pool)
        val body = listOf(4, 8, 12).fold(byteArrayOf()) { b, slot ->
            b + blob(1, num(1, 305) + num(2, slot.toLong()) + num(10, 9525) + num(11, 6) + num(13, 1) + num(14, 1))
        } + blob(1, num(2, 1) + num(10, -1) + num(12, 1))
        val results = BjmScores.fetch(Game.GTDR, ::asset, { method, request ->
            assertEquals("GetGitadoraMBestScoreEx", method)
            assertArrayEquals(ByteArray(5), request)
            reply(body)
        }, {}).rows
        assertEquals(listOf(Style.DRUM, Style.BASS, Style.GUITAR, Style.DRUM), results.map { it.style })
        assertEquals(listOf(999, 965, 996, 180), results.map { it.chart.level })
        assertEquals(listOf("FC", "FC", "FC", "AUTO"), results.map { it.lamp })
        assertEquals(19030, results.first().rating)
        assertEquals(0, results.last().rating)
    }

    private val voltScore = score(num(1, 1910) + num(2, 4) + num(3, 9900000) + num(4, 5) + num(5, 10))
    @Test fun sdvxKeepsEmptySlotsAndDecodesAccountRadarAndVf() {
        val snapshot = BjmScores.fetch(Game.SDVX, ::asset, { method, payload ->
            when (method) {
                "GetSdvxScores" -> {
                    assertArrayEquals(ByteArray(5), payload)
                    voltScore
                }
                "GetSdvxProfile" -> {
                    assertArrayEquals(byteArrayOf(0,0,0,0,2,16,7), payload)
                    reply(f64(12, 19.4) + packed(16, 12127, 8000, 11123, 9915, 6000, 12390))
                }
                else -> error(method)
            }
        }, {})
        assertEquals(19.4, snapshot.accountVf!!, 0.00001)
        assertEquals(listOf(12127,8000,11123,9915,6000,12390), snapshot.radar)
        assertEquals("MXM", snapshot.rows.single().chart.label)
        assertEquals(1930, snapshot.rows.single().chart.level)
        assertEquals(425, snapshot.rows.single().rating)
    }

    @Test fun missingRadarDoesNotInvalidateScoresOrInventZeroValues() {
        val snapshot = BjmScores.fetch(Game.SDVX, ::asset, { method, _ ->
            if (method == "GetSdvxScores") voltScore else error("profile unavailable")
        }, {})
        assertTrue(snapshot.radar.isEmpty())
        assertNull(snapshot.accountVf)
        assertTrue(BjmScores.profile(reply(packed(16, 100, 33))).radar.isEmpty())
        assertEquals(425, snapshot.rows.single().rating)
    }

    @Test fun rejectTruncatedDuplicateCompressedAndNonSuccessFrames() {
        val body = byteArrayOf(8, 1)
        val bad = listOf(reply(body, 7), byteArrayOf(0), byteArrayOf(0,-1,-1,-1,-1),
            frame(0, body).copyOf(6), frame(0, body) + frame(0, body), frame(1, body),
            frame(128, byteArrayOf()), reply(body) + frame(0, body))
        bad.forEach { assertTrue(runCatching { BjmScores.message(it) }.isFailure) }
        assertArrayEquals(body, BjmScores.message(reply(body)))
    }

    @Test fun rejectInvalidScoresAndEmptySuccessfulResponseBeforeCommitting() {
        val bad = listOf(reply(num(2, 1)), score(num(1, 38572) + num(2, 9)),
            score(num(1, 38572) + num(5, 1000001)), score(num(1, 38572) + num(5, 4294967297L)))
        bad.forEach { result ->
            assertTrue(runCatching { BjmScores.fetch(Game.DDR, ::asset, { _, _ -> result }, {}) }.isFailure)
        }
    }

    @Test fun nativeBjmJsonUsesTheSameRulesAsTheWireFormat() {
        val raw = """{"best_scores":[{"music_id":1910,"music_type":4,"score":9900000,"clear_type":5,"score_grade":10}]}"""
        val db = BjmScores.musicDatabase(Game.SDVX, ::asset).first
        val file = ScoreImport.parse(raw, Game.SDVX, emptyList(), 10) { db }
        assertEquals(BjmScores.decode(voltScore, db), file.rows)
    }
}
