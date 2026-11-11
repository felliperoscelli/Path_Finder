package com.pathfinder.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CloudRelayTest {
    private fun pos(origin: String) = Envelope(
        origin = origin, originName = "Ana", createdAt = 0,
        body = PositionUpdate(-17.7, -48.6, 5f, 0, "", "", "", "Ana", 0, 0),
    )

    @Test fun eventKeyHidesTheCodeAndSeparatesEvents() {
        val key = CloudRelay.eventKey("AGUIA27")
        assertEquals(32, key.length)
        assertFalse("AGUIA27" in key)
        assertEquals(key, CloudRelay.eventKey("AGUIA27"))
        assertNotEquals(key, CloudRelay.eventKey("AGUIA28"))
    }

    @Test fun positionsOfTheSameDeviceShareOneDocument() {
        assertEquals(CloudRelay.docId(pos("d1")), CloudRelay.docId(pos("d1")))
        assertNotEquals(CloudRelay.docId(pos("d1")), CloudRelay.docId(pos("d2")))
        val text = Envelope(origin = "d1", originName = "Ana", createdAt = 0, body = TextMessage("oi", "MONITOR"))
        assertEquals(text.id, CloudRelay.docId(text))
    }
}
