package com.unshoo.pixelmusic.data.spotify

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpotifyProfileLookupTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun concurrentObserversClaimEachLoginOnlyOnce() = runBlocking {
        val job = SupervisorJob()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) {
            folder.root.resolve("profile.preferences_pb")
        }
        try {
            assertFalse(store.claimPendingProfile())
            store.edit { it[PROFILE_PENDING_KEY] = true }
            val claims = List(8) { async(Dispatchers.Default) { store.claimPendingProfile() } }.awaitAll()
            assertEquals(1, claims.count { it })
            assertFalse(store.claimPendingProfile())
            store.edit { it[PROFILE_PENDING_KEY] = true }
            assertTrue(store.claimPendingProfile())
        } finally {
            job.cancelAndJoin()
        }
    }
}
