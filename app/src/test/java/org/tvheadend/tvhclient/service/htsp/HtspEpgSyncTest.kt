package org.tvheadend.tvhclient.service.htsp

import org.junit.Assert.*
import org.junit.Test
import org.tvheadend.data.entity.Program
import org.tvheadend.htsp.HtspMessage

class HtspEpgSyncTest {
    private val cache = mutableMapOf<Int, Program>()
    private val guide = HtspEpgSync(
            connectionId = 1,
            saveEvents = { events -> events.forEach { cache[it.eventId] = it } },
            replaceGuide = { events ->
                cache.clear()
                events.forEach { cache[it.eventId] = it }
            },
            findEvent = { cache[it] },
            removeStoredEvent = { cache.remove(it) }
    )

    @Test
    fun liveDeleteRemovesOnlyTheSupersededBroadcast() {
        guide.addEvent(event(10, 1560))
        guide.addEvent(event(11, 1620))
        guide.deleteEvent(HtspMessage().apply { put("eventId", 10) })

        assertEquals(setOf(11), cache.keys)
    }

    @Test
    fun reconnectReplacesTheOldGuideOnlyWhenTheFullSnapshotArrives() {
        guide.addEvent(event(10, 1560))
        val request = HtspMessage()
        guide.startSnapshot(request, 3600)
        assertEquals(1, request.getInteger("epg"))
        assertEquals(3600L, request.getLong("epgMaxTime"))
        assertFalse(request.containsKey("lastUpdate"))
        guide.addEvent(event(11, 1620))

        assertEquals(setOf(10), cache.keys)

        guide.completeSnapshot()

        assertEquals(setOf(11), cache.keys)
    }

    @Test
    fun aDeleteDuringTheSnapshotDoesNotResurrectTheRemovedBroadcast() {
        guide.startSnapshot(HtspMessage(), 3600)
        guide.addEvent(event(10, 1560))
        guide.deleteEvent(HtspMessage().apply { put("eventId", 10) })
        guide.addEvent(event(11, 1620))
        guide.completeSnapshot()

        assertEquals(setOf(11), cache.keys)
    }

    private fun event(id: Int, stop: Long) = HtspMessage().apply {
        put("eventId", id)
        put("channelId", 4)
        put("start", 60L)
        put("stop", stop)
        put("title", "The Middle")
    }
}
