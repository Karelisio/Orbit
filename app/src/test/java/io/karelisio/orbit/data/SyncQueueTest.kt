package io.karelisio.orbit.data

import io.karelisio.orbit.data.model.OrbitJson
import io.karelisio.orbit.data.model.RowKey
import io.karelisio.orbit.data.model.SyncTable
import io.karelisio.orbit.data.sync.SyncQueue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncQueueTest {
    private val storage = InMemoryQueueStorage()
    private val queue = SyncQueue(storage, DirectTransactions)

    private fun titleOf(json: String) =
        OrbitJson.decodeFromString(JsonObject.serializer(), json)["title"]!!.jsonPrimitive.content

    @Test
    fun replacingAnEntryKeepsItsPlaceInTheQueue() = runTest {
        val first = queue.enqueue(SyncTable.EVENTS, eventRow("e1", title = "Ciné"))
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        queue.enqueue(SyncTable.TASKS, taskRow("t2"))
        val renamed = queue.enqueue(SyncTable.EVENTS, eventRow("e1", title = "Ciné en VO"))

        val entries = queue.first(10)
        assertEquals(listOf("e1", "t1", "t2"), entries.map { it.rowId })
        assertEquals(first.seq, renamed.seq)
        assertEquals("Ciné en VO", titleOf(entries[0].rowJson))
        assertEquals(3, queue.count())
    }

    @Test
    fun eachEnqueueGetsANewVersion() = runTest {
        val a = queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        val b = queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        val c = queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        assertEquals(3, setOf(a.version, b.version, c.version).size)
        assertEquals(c.version, storage.all.single().version)
    }

    @Test
    fun removeIfUnchangedKeepsANewerVersion() = runTest {
        val sent = queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        val newer = queue.enqueue(SyncTable.TASKS, taskRow("t1", title = "Arroser les plantes"))
        assertNotEquals(sent.version, newer.version)

        assertFalse(queue.removeIfUnchanged("orbit_tasks", "t1", sent.version))
        assertEquals(1, queue.count())

        assertTrue(queue.removeIfUnchanged("orbit_tasks", "t1", newer.version))
        assertEquals(0, queue.count())
    }

    @Test
    fun sameIdInTwoTablesAreTwoEntries() = runTest {
        queue.enqueue(SyncTable.EVENTS, eventRow("x"))
        queue.enqueue(SyncTable.TASKS, taskRow("x"))
        assertEquals(2, queue.count())
    }

    @Test
    fun pendingKeysAndClear() = runTest {
        queue.enqueue(SyncTable.EVENTS, eventRow("e1"))
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        assertEquals(setOf(RowKey(SyncTable.EVENTS, "e1"), RowKey(SyncTable.TASKS, "t1")), queue.pendingKeys())
        queue.clear()
        assertEquals(0, queue.count())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rowWithoutIdIsRefused() = runTest {
        queue.enqueue(SyncTable.TASKS, JsonObject(emptyMap()))
    }
}
