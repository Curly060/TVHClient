package org.tvheadend.tvhclient.service.htsp

import org.tvheadend.data.entity.Program
import org.tvheadend.htsp.HtspMessage

internal class HtspEpgSync(
        private val connectionId: Int,
        private val saveEvents: (List<Program>) -> Unit,
        private val replaceGuide: (Collection<Program>) -> Unit,
        private val findEvent: (Int) -> Program?,
        private val removeStoredEvent: (Int) -> Unit
) {
    private var pendingEvents: MutableMap<Int, Program>? = null

    fun startSnapshot(request: HtspMessage, maxTime: Long) {
        pendingEvents = LinkedHashMap()
        // A delta cannot report deletions that happened while we were disconnected.
        request["epg"] = 1
        request["epgMaxTime"] = maxTime
    }

    fun completeSnapshot() {
        val snapshot = pendingEvents ?: return
        replaceGuide(snapshot.values)
        pendingEvents = null
    }

    fun addEvent(message: HtspMessage): Int? {
        if (!message.containsKey("eventId")) return null
        val program = convertMessageToProgramModel(Program(connectionId = connectionId), message)
        val snapshot = pendingEvents
        if (snapshot != null) {
            snapshot[program.eventId] = program
            return snapshot.size
        }
        saveEvents(listOf(program))
        return null
    }

    fun updateEvent(message: HtspMessage) {
        if (!message.containsKey("eventId")) return
        val eventId = message.getInteger("eventId")
        val snapshot = pendingEvents
        if (snapshot != null) {
            snapshot[eventId]?.let { convertMessageToProgramModel(it, message) }
        } else {
            val program = findEvent(eventId)?.takeIf { it.connectionId == connectionId } ?: return
            saveEvents(listOf(convertMessageToProgramModel(program, message)))
        }
    }

    fun deleteEvent(message: HtspMessage) {
        if (!message.containsKey("eventId")) return
        val eventId = message.getInteger("eventId")
        val snapshot = pendingEvents
        if (snapshot != null) {
            snapshot.remove(eventId)
        } else {
            removeStoredEvent(eventId)
        }
    }
}
