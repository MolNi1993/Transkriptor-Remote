package app.transkriptorremote

import app.transkriptorremote.data.PairLink
import app.transkriptorremote.data.parseTranscript
import org.junit.Assert.assertEquals
import org.junit.Test

class DataTest {
    @Test
    fun `fremde QR-Codes werden abgelehnt`() {
        for (t in listOf(null, "", "https://example.org", "transkriptor://pair?d=AAAA", "transkriptor://pair?d=", "advtts://pair?d=AAAA")) assertEquals(null, PairLink.parse(t))
    }

    @Test
    fun `Transkript wird in Zeit, Sprecher und Text zerlegt`() {
        val raw = "Transkription: a.mp3\r\nErstellt: 2026-12-22 12:00\r\n\r\n[00:00:01] Sprecher 1: Hallo: ja\r\n[01:02:03] Sprecher 12: Gut\r\n\r\n[01:02:09] Um 10: Uhr\r\n"
        val l = parseTranscript(raw, true)
        assertEquals(listOf("00:00:01", "01:02:03", "01:02:09"), l.map { it.time })
        assertEquals(listOf("Sprecher 1", "Sprecher 12", "Um 10"), l.map { it.speaker })
        assertEquals("Hallo: ja", l[0].text)
        assertEquals("Um 10: Uhr", parseTranscript(raw, false)[2].text)
        assertEquals("说话人 1", parseTranscript("标题\n\n[00:00:00] 说话人 1：你好", true)[0].speaker)
        assertEquals(listOf("Nur Text."), parseTranscript("Kopf\n\nNur Text.\n", false).map { it.text })
    }
}
