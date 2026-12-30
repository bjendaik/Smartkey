package com.bjendaik.smartkey.security

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemorySecretStorage : SecretStorage {
    private val map = mutableMapOf<String, String>()
    override fun saveSecret(alias: String, plaintext: String): Boolean {
        map[alias] = plaintext
        return true
    }
    override fun readSecret(alias: String): String? = map[alias]
    override fun hasSecret(alias: String): Boolean = map.containsKey(alias)
    override fun removeSecret(alias: String) { map.remove(alias) }
    override fun clearAll() { map.clear() }
}

class AuthenticationManagerTest {

    @Test
    fun `saves masked credentials and validates minimum pin length`() {
        val manager = AuthenticationManager(InMemorySecretStorage())
        assertTrue(manager.saveCredentials("", "1234").isFailure)
        assertTrue(manager.saveCredentials("owner01", "12").isFailure)
        assertTrue(manager.saveCredentials("owner01", "5678").isSuccess)

        val snap = manager.snapshot.value
        assertTrue(snap.hasStoredCredentials)
        assertFalse(snap.maskedAccount!!.contains("owner01"))
        assertEquals("owner01", manager.readCredentialsForProtocol()?.account)
    }

    @Test
    fun `tracks authenticated session and expires properly`() = runTest {
        var now = 1_000L
        val manager = AuthenticationManager(InMemorySecretStorage(), clock = { now })
        manager.saveCredentials("owner01", "5678")

        val res = manager.authenticate("02:00:00:00:00:01", requireStoredCredentials = true) {
            AuthResult.Authenticated("REF-OK", now + 60_000L)
        }
        assertTrue(res is AuthResult.Authenticated)
        assertTrue(manager.hasActiveSession("02:00:00:00:00:01", now))

        now += 61_000L
        assertFalse(manager.hasActiveSession("02:00:00:00:00:01", now))
        assertEquals(AuthSessionState.SESSION_EXPIRED, manager.snapshot.value.state)
    }

    @Test
    fun `locks out after repeated failures and stops continuous retries`() = runTest {
        var now = 1_000L
        val manager = AuthenticationManager(
            secretStorage = InMemorySecretStorage(),
            clock = { now },
            maxAttemptsBeforeLockout = 3,
            baseLockoutMs = 30_000L
        )
        manager.saveCredentials("owner01", "5678")

        repeat(3) {
            val r = manager.authenticate("02:00:00:00:00:01", requireStoredCredentials = true) {
                AuthResult.Failed("Wrong PIN")
            }
            assertTrue(r is AuthResult.Failed)
        }
        assertEquals(AuthSessionState.LOCKED_OUT, manager.snapshot.value.state)
        assertFalse(manager.canAttemptAuthentication(now))

        var blockCalled = false
        val lockedRes = manager.authenticate("02:00:00:00:00:01", requireStoredCredentials = true) {
            blockCalled = true
            AuthResult.Authenticated("SHOULD-NOT-RUN", now + 10_000L)
        }
        assertTrue(lockedRes is AuthResult.Failed)
        assertFalse("Auth block must NOT run while locked out", blockCalled)

        now += 31_000L
        assertTrue(manager.canAttemptAuthentication(now))
    }

    @Test
    fun `missing protocol does not increment failed credential attempts`() = runTest {
        val manager = AuthenticationManager(InMemorySecretStorage())
        val r = manager.authenticate("02:00:00:00:00:01", requireStoredCredentials = false) {
            AuthResult.ProtocolNotConfigured(listOf("missing opcode"))
        }
        assertTrue(r is AuthResult.ProtocolNotConfigured)
        assertEquals(AuthSessionState.NOT_CONFIGURED, manager.snapshot.value.state)
        assertEquals(0, manager.snapshot.value.failedAttempts)
    }

    @Test
    fun `clearCredentials removes stored data and invalidates session`() {
        val manager = AuthenticationManager(InMemorySecretStorage())
        manager.saveCredentials("owner01", "5678")
        manager.clearCredentials()
        assertFalse(manager.hasCredentials())
        assertNull(manager.readCredentialsForProtocol())
    }
}
