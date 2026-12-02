package io.karelisio.orbit.data

import io.karelisio.orbit.data.api.ApiException
import io.karelisio.orbit.data.api.CoupleInfo
import io.karelisio.orbit.data.api.SpaceInfo
import io.karelisio.orbit.data.api.SyncApi
import io.karelisio.orbit.data.api.SyncChange
import io.karelisio.orbit.data.api.SyncRequest
import io.karelisio.orbit.data.api.SyncResponse
import io.karelisio.orbit.data.api.TableRows
import io.karelisio.orbit.data.model.OrbitEvent
import io.karelisio.orbit.data.model.OrbitJson
import io.karelisio.orbit.data.model.OrbitTask
import io.karelisio.orbit.data.model.SyncTable
import io.karelisio.orbit.data.sync.SyncEngine
import io.karelisio.orbit.data.sync.SyncQueue
import io.karelisio.orbit.data.sync.SyncStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncEngineTest {
    private val storage = InMemoryQueueStorage()
    private val queue = SyncQueue(storage, DirectTransactions)
    private val store = FakeSyncStore()
    private val requests = mutableListOf<SyncRequest>()
    private val spaces = mutableListOf<SpaceInfo>()
    private var token: String? = "jeton"

    /** Réponse calculée par le test pour chaque requête. */
    private var respond: suspend (SyncRequest) -> SyncResponse = { req ->
        SyncResponse(results = req.changes.map { "ok" }, cursor = 1)
    }

    private val api = SyncApi { req ->
        requests += req
        respond(req)
    }

    private fun engine(scope: CoroutineScope) =
        SyncEngine(queue, store, api, scope, sessionKey = { token }, onSpace = { spaces += it })

    private fun TestScope.newEngine() = engine(backgroundScope)

    private fun space(name: String) = SpaceInfo(
        memberId = "m1",
        role = "owner",
        couple = CoupleInfo(id = "h1", name = name, togetherSince = "2020-02-14", ownerId = "m1", partnerId = "m2")
    )

    @Test
    fun okAndStaleEntriesLeaveTheQueueAndCursorAdvances() = runTest {
        store.cursorValue = 7
        queue.enqueue(SyncTable.EVENTS, eventRow("e1"))
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        respond = { SyncResponse(results = listOf("ok", "stale"), cursor = 12) }

        newEngine().flush()

        val req = requests.single()
        assertEquals(7L, req.since)
        assertEquals(listOf("e1", "t1"), req.changes.map { it.row["id"]!!.jsonPrimitive.content })
        assertEquals(listOf("orbit_events", "orbit_tasks"), req.changes.map { it.table })
        assertEquals(0, queue.count())
        assertEquals(12L, store.cursorValue)
        assertTrue(store.errors.isEmpty())
    }

    @Test
    fun rejectedWithoutConflictDropsTheLocalRowAndLogs() = runTest {
        // Catégorie créée hors ligne sous un nom déjà pris : le Worker la refuse sans ligne serveur.
        store.rows.getValue(SyncTable.EVENT_CATEGORIES)["c1"] = categoryRow("c1", "Sortie")
        queue.enqueue(SyncTable.EVENT_CATEGORIES, categoryRow("c1", "Sortie"))
        respond = { SyncResponse(results = listOf("rejected"), reasons = listOf("catégorie déjà existante"), cursor = 3) }

        newEngine().flush()

        assertTrue(store.rows.getValue(SyncTable.EVENT_CATEGORIES).isEmpty())
        assertEquals(
            listOf(Triple("orbit_event_categories", "c1", "Refusée par le serveur : catégorie déjà existante")),
            store.errors
        )
        assertEquals(0, queue.count())
    }

    @Test
    fun rejectedWithConflictAppliesTheServerRow() = runTest {
        val local = eventRow("e1").with("title", "Note d'une autre")
        store.rows.getValue(SyncTable.EVENTS)["e1"] = local
        queue.enqueue(SyncTable.EVENTS, local)
        val serverRow = eventRow("e1", title = "Ciné")
        respond = {
            SyncResponse(
                results = listOf("rejected"),
                reasons = listOf(null),
                conflicts = TableRows(events = listOf(serverRow)),
                cursor = 4
            )
        }

        newEngine().flush()

        assertEquals(serverRow, store.rows.getValue(SyncTable.EVENTS)["e1"])
        assertEquals("Refusée par le serveur : refusée", store.errors.single().third)
    }

    @Test
    fun serverRowIsIgnoredWhileANewerLocalWriteIsQueued() = runTest {
        queue.enqueue(SyncTable.TASKS, taskRow("t1", title = "Courses"))
        val local = taskRow("t1", title = "Courses du samedi")
        store.rows.getValue(SyncTable.TASKS)["t1"] = local
        respond = {
            // Modification locale pendant la requête : nouvelle version en file.
            queue.enqueue(SyncTable.TASKS, local)
            SyncResponse(
                results = listOf("ok"),
                rows = TableRows(tasks = listOf(taskRow("t1", title = "Courses"), taskRow("t9"))),
                cursor = 5
            )
        }

        newEngine().flush()

        assertEquals(local, store.rows.getValue(SyncTable.TASKS)["t1"])
        assertTrue(store.rows.getValue(SyncTable.TASKS).containsKey("t9"))
        // La nouvelle version reste en file (pas de sync supplémentaire demandée ici).
        assertEquals(1, queue.count())
        assertEquals(5L, store.cursorValue)
    }

    @Test
    fun loopsByBatchesOf200() = runTest {
        repeat(250) { queue.enqueue(SyncTable.TASKS, taskRow("t$it")) }
        var cursor = 0L
        respond = { req -> SyncResponse(results = req.changes.map { "ok" }, cursor = ++cursor * 10) }

        newEngine().flush()

        assertEquals(listOf(200, 50), requests.map { it.changes.size })
        assertEquals(listOf(0L, 10L), requests.map { it.since })
        assertEquals("t0", requests[0].changes.first().row["id"]!!.jsonPrimitive.content)
        assertEquals("t200", requests[1].changes.first().row["id"]!!.jsonPrimitive.content)
        assertEquals(0, queue.count())
        assertEquals(20L, store.cursorValue)
    }

    @Test
    fun spaceOfEachResponseIsForwarded() = runTest {
        respond = { SyncResponse(cursor = 2, space = space("Nous deux")) }

        newEngine().flush()

        assertEquals("Nous deux", spaces.single().couple.name)
        assertEquals("2020-02-14", spaces.single().couple.togetherSince)
    }

    @Test
    fun networkErrorMarksOfflineAndKeepsTheQueue() = runTest {
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        respond = { throw ApiException(0, "timeout") }
        val engine = newEngine()

        engine.flush()

        assertTrue(engine.unreachable.value)
        assertEquals(SyncStatus.OFFLINE, SyncEngine.status(engine.unreachable.value, queue.count()))
        assertEquals(1, queue.count())

        respond = { req -> SyncResponse(results = req.changes.map { "ok" }, cursor = 1) }
        engine.flush()
        assertFalse(engine.unreachable.value)
        assertEquals(SyncStatus.SYNCED, SyncEngine.status(engine.unreachable.value, queue.count()))
    }

    @Test
    fun serverErrorStopsWithoutTouchingAnything() = runTest {
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        respond = { throw ApiException(500, "Erreur interne") }
        val engine = newEngine()

        engine.flush()

        assertFalse(engine.unreachable.value)
        assertEquals(1, queue.count())
        assertEquals(SyncStatus.PENDING, SyncEngine.status(engine.unreachable.value, queue.count()))
        assertEquals(0L, store.cursorValue)
    }

    @Test
    fun nothingIsSentWithoutSession() = runTest {
        token = null
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        newEngine().flush()
        assertTrue(requests.isEmpty())
    }

    @Test
    fun responseIsDroppedWhenTheSessionChangedMeanwhile() = runTest {
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        respond = { req ->
            token = null // Téléphone délié pendant la requête.
            SyncResponse(
                results = req.changes.map { "ok" },
                rows = TableRows(tasks = listOf(taskRow("t7"))),
                cursor = 9,
                space = space("Ancien espace")
            )
        }
        newEngine().flush()
        assertTrue(store.rows.getValue(SyncTable.TASKS).isEmpty())
        assertEquals(0L, store.cursorValue)
        assertTrue(spaces.isEmpty())
    }

    @Test
    fun concurrentFlushJoinsTheRunningSyncAndRunsAgain() = runTest {
        val gate = CompletableDeferred<Unit>()
        respond = { req ->
            if (requests.size == 1) gate.await()
            SyncResponse(results = req.changes.map { "ok" }, cursor = requests.size.toLong())
        }
        val engine = newEngine()

        val first = launch { engine.flush() }
        runCurrent()
        // Écriture pendant la sync : le second flush rejoint la sync en cours.
        queue.enqueue(SyncTable.TASKS, taskRow("t1"))
        val second = launch { engine.flush() }
        runCurrent()
        assertEquals(1, requests.size)

        gate.complete(Unit)
        first.join()
        second.join()

        assertEquals(2, requests.size)
        assertEquals(1, requests[1].changes.size)
        assertEquals(0, queue.count())

        // Une fois terminée, un nouveau flush relance bien une sync.
        engine.flush()
        assertEquals(3, requests.size)
    }

    @Test
    fun syncRequestSerializesLikeTheWebApp() {
        val req = SyncRequest(since = 3, changes = listOf(SyncChange("orbit_tasks", taskRow("t1"))))
        val json = OrbitJson.encodeToString(SyncRequest.serializer(), req)
        assertTrue(json.startsWith("{\"since\":3,\"changes\":[{\"table\":\"orbit_tasks\",\"row\":{\"id\":\"t1\""))
        assertTrue(json.endsWith("\"deleted_at\":null}}]}"))
    }

    @Test
    fun entityRoundTripsThroughTheWireFormat() {
        val event = OrbitJson.decodeFromJsonElement(OrbitEvent.serializer(), eventRow("e1"))
        val back = OrbitJson.encodeToJsonElement(OrbitEvent.serializer(), event) as JsonObject
        assertEquals(eventRow("e1"), back)
    }

    @Test
    fun syncResponseParsesServerPayload() {
        val payload = """
            {"results":["ok","rejected"],"reasons":[null,"colonne title invalide"],
             "rows":{"orbit_events":[{"id":"e1","couple_id":"h1","title":"Anniv","description":null,
               "location":null,"category":"Anniversaire","color":"#b3261e",
               "starts_at":"2026-05-02T00:00:00.000Z","ends_at":null,"all_day":true,
               "reminder_minutes_before":[0,1440],"assigned_to":"m2","recurrence":"yearly",
               "created_by":"m1","created_at":"2026-01-01T00:00:00.000Z",
               "updated_at":"2026-01-01T00:00:00.000Z","deleted_at":null}],
               "orbit_tasks":[{"id":"t1","couple_id":"h1","title":"Plantes","notes":null,"assigned_to":null,
               "due_date":"2026-01-31","recurrence":"monthly","recurrence_interval":1,"recurrence_day":31,
               "done":false,"done_at":null,"created_by":null,"created_at":"2026-01-01T00:00:00.000Z",
               "updated_at":"2026-01-01T00:00:00.000Z","deleted_at":null}],
               "orbit_journal_entries":[],"orbit_expenses":[],"orbit_event_categories":[]},
             "conflicts":{"orbit_events":[],"orbit_tasks":[],"orbit_journal_entries":[],
               "orbit_expenses":[],"orbit_event_categories":[]},
             "cursor":42,
             "space":{"member_id":"m1","role":"owner","couple":{"id":"h1","name":"Notre orbite",
               "together_since":null,"created_at":"2026-01-01T00:00:00.000Z","owner_id":"m1","partner_id":null}}}
        """.trimIndent()
        val res = OrbitJson.decodeFromString(SyncResponse.serializer(), payload)
        assertEquals(listOf("ok", "rejected"), res.results)
        assertEquals(listOf(null, "colonne title invalide"), res.reasons)
        assertEquals(42L, res.cursor)
        assertEquals("Notre orbite", res.space!!.couple.name)
        assertNull(res.space!!.couple.partnerId)

        val event = OrbitJson.decodeFromJsonElement(OrbitEvent.serializer(), res.rows.events.single())
        assertTrue(event.allDay)
        assertEquals(listOf(0, 1440), event.reminderMinutesBefore)
        assertEquals("yearly", event.recurrence)
        val task = OrbitJson.decodeFromJsonElement(OrbitTask.serializer(), res.rows.tasks.single())
        assertEquals(31, task.recurrenceDay)
        assertNull(task.createdBy)
    }
}
