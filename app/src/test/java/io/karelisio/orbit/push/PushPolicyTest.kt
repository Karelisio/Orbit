package io.karelisio.orbit.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PushPolicyTest {
    @Test
    fun syncRequestOnlyForTypeSync() {
        assertTrue(PushPolicy.isSyncRequest(mapOf("type" to "sync")))
        assertFalse(PushPolicy.isSyncRequest(emptyMap()))
        assertFalse(PushPolicy.isSyncRequest(mapOf("type" to "other")))
        assertFalse(PushPolicy.isSyncRequest(mapOf("type" to "cycle")))
    }

    @Test
    fun cycleChangeOnlyForTypeCycle() {
        assertTrue(PushPolicy.isCycleChange(mapOf("type" to "cycle")))
        assertFalse(PushPolicy.isCycleChange(mapOf("type" to "sync")))
        assertFalse(PushPolicy.isCycleChange(emptyMap()))
    }

    @Test
    fun tokenSentWhenNeverSent() {
        assertTrue(PushPolicy.shouldSendToken("tok", null, null, "dev"))
    }

    @Test
    fun tokenNotResentForSameDevice() {
        assertFalse(PushPolicy.shouldSendToken("tok", "tok", "dev", "dev"))
    }

    @Test
    fun tokenResentWhenItChanges() {
        assertTrue(PushPolicy.shouldSendToken("new", "old", "dev", "dev"))
    }

    @Test
    fun tokenResentForNewPairing() {
        assertTrue(PushPolicy.shouldSendToken("tok", "tok", "old-device", "new-device"))
    }

    @Test
    fun missingTokenNeverSent() {
        assertFalse(PushPolicy.shouldSendToken(null, null, null, "dev"))
        assertFalse(PushPolicy.shouldSendToken("  ", null, null, "dev"))
    }

    @Test
    fun deviceKeyIsStableShortHash() {
        val key = PushPolicy.deviceKey("secret-token")
        assertEquals(32, key.length)
        assertEquals(key, PushPolicy.deviceKey("secret-token"))
        assertNotEquals(key, PushPolicy.deviceKey("other-token"))
        assertFalse(key.contains("secret"))
    }
}
