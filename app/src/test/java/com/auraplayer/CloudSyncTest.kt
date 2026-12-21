package com.auraplayer

import com.auraplayer.data.repository.CloudSyncCoordinator
import com.auraplayer.data.repository.CloudSyncEvents
import com.auraplayer.data.repository.CloudSyncJson
import com.auraplayer.data.repository.CloudSyncLocalStore
import com.auraplayer.data.repository.CloudSyncMerge
import com.auraplayer.data.repository.CloudSyncRemote
import com.auraplayer.data.repository.CloudSyncResult
import com.auraplayer.data.repository.CloudSyncSnapshot
import com.auraplayer.data.repository.ListeningHistoryItem
import com.auraplayer.data.repository.SyncFavorite
import com.auraplayer.data.repository.SyncPlaylist
import com.auraplayer.data.repository.SyncSettings
import com.auraplayer.data.repository.SyncTrackMeta
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncTest {

    private class FakeRemote(
        var remote: CloudSyncSnapshot? = null,
        var failPull: Boolean = false,
        var failPush: Boolean = false
    ) : CloudSyncRemote {
        var pullCount = 0
        var pushCount = 0
        var lastPushed: CloudSyncSnapshot? = null

        override suspend fun pull(uid: String): CloudSyncSnapshot? {
            pullCount++
            if (failPull) throw IllegalStateException("offline")
            return remote
        }

        override suspend fun push(uid: String, snapshot: CloudSyncSnapshot) {
            pushCount++
            if (failPush) throw IllegalStateException("no network")
            lastPushed = snapshot
            remote = snapshot
        }
    }

    private class FakeLocal(var snapshot: CloudSyncSnapshot = CloudSyncSnapshot()) : CloudSyncLocalStore {
        var appliedCount = 0
        override fun readLocal(): CloudSyncSnapshot = snapshot
        override fun applyMerged(snapshot: CloudSyncSnapshot): CloudSyncSnapshot {
            appliedCount++
            this.snapshot = snapshot
            return snapshot
        }
    }

    @Test
    fun `json round trip preserves favorites playlists history and settings`() {
        val snapshot = CloudSyncSnapshot(
            favorites = listOf(SyncFavorite(trackId = 7L, favorite = true, judged = true, updatedAt = 500L)),
            playlists = listOf(
                SyncPlaylist(
                    id = "pl1",
                    name = "Noche",
                    trackIds = listOf(7L, 9L),
                    tracks = listOf(SyncTrackMeta(7L, "Tema", "Artista", "Álbum", 210_000L)),
                    updatedAt = 600L
                )
            ),
            history = listOf(
                ListeningHistoryItem("t1", "Tema", "Artista", "Audius", 700L, 42_000L)
            ),
            settings = SyncSettings(
                lMode = true,
                shinigamiEyes = true,
                eqPreset = 4,
                theme = "DEATH_NOTE",
                updatedAt = 800L
            ),
            updatedAt = 900L
        )
        val raw = CloudSyncJson.encode(snapshot)
        val decoded = CloudSyncJson.decode(raw)
        assertEquals(snapshot, decoded)
        assertNull(CloudSyncJson.decode("broken"))
        assertNull(CloudSyncJson.decode(""))
    }

    @Test
    fun `favorite conflict resolves by timestamp and tie unions flags`() {
        val local = listOf(
            SyncFavorite(1L, favorite = true, judged = false, updatedAt = 200L),
            SyncFavorite(2L, favorite = false, judged = true, updatedAt = 300L)
        )
        val remote = listOf(
            SyncFavorite(1L, favorite = false, judged = false, updatedAt = 100L),
            SyncFavorite(2L, favorite = true, judged = false, updatedAt = 400L),
            SyncFavorite(3L, favorite = true, judged = false, updatedAt = 50L)
        )
        val merged = CloudSyncMerge.mergeFavorites(local, remote).associateBy { it.trackId }
        assertEquals(true, merged[1L]?.favorite)
        assertEquals(true, merged[2L]?.favorite)
        assertEquals(400L, merged[2L]?.updatedAt)
        assertEquals(true, merged[3L]?.favorite)

        val tie = CloudSyncMerge.mergeFavorites(
            listOf(SyncFavorite(9L, favorite = true, judged = false, updatedAt = 100L)),
            listOf(SyncFavorite(9L, favorite = false, judged = true, updatedAt = 100L))
        ).single()
        assertTrue(tie.favorite)
        assertTrue(tie.judged)
    }

    @Test
    fun `playlist conflict keeps newest and tie unions tracks`() {
        val local = listOf(
            SyncPlaylist(
                id = "p1", name = "Vieja",
                trackIds = listOf(1L),
                tracks = listOf(SyncTrackMeta(1L, "A")),
                updatedAt = 100L
            )
        )
        val remote = listOf(
            SyncPlaylist(
                id = "p1", name = "Nueva",
                trackIds = listOf(2L),
                tracks = listOf(SyncTrackMeta(2L, "B")),
                updatedAt = 200L
            ),
            SyncPlaylist(
                id = "p2", name = "Empate",
                trackIds = listOf(3L),
                updatedAt = 300L
            )
        )
        val merged = CloudSyncMerge.mergePlaylists(local, remote).associateBy { it.id }
        assertEquals("Nueva", merged["p1"]?.name)
        assertEquals(listOf(2L), merged["p1"]?.trackIds)

        val tie = CloudSyncMerge.mergePlaylists(
            listOf(SyncPlaylist("px", "Mía", listOf(1L, 2L), listOf(SyncTrackMeta(1L, "A")), 500L)),
            listOf(SyncPlaylist("px", "Suya", listOf(2L, 3L), listOf(SyncTrackMeta(3L, "C")), 500L))
        ).single()
        assertEquals(listOf(1L, 2L, 3L), tie.trackIds)
        assertEquals(listOf(1L, 3L), tie.tracks.map { it.id })
    }

    @Test
    fun `history merge dedupes by track and timestamp keeping longest listen`() {
        val local = listOf(
            ListeningHistoryItem("a", "A", "Art", "Audius", 1000L, 20_000L),
            ListeningHistoryItem("b", "B", "Art", "YouTube", 3000L, 5_000L)
        )
        val remote = listOf(
            ListeningHistoryItem("a", "A", "Art", "Audius", 1000L, 45_000L),
            ListeningHistoryItem("c", "C", "Art", "Jamendo", 2000L, 8_000L)
        )
        val merged = CloudSyncMerge.mergeHistory(local, remote)
        assertEquals(3, merged.size)
        assertEquals(listOf("b", "c", "a"), merged.map { it.trackId })
        assertEquals(45_000L, merged.first { it.trackId == "a" }.listenedMs)
    }

    @Test
    fun `settings conflict resolves by newest timestamp per snapshot`() {
        val older = SyncSettings(lMode = false, eqPreset = 1, updatedAt = 100L)
        val newer = SyncSettings(lMode = true, eqPreset = 5, updatedAt = 200L)
        assertEquals(newer, CloudSyncMerge.mergeSettings(older, newer))
        assertEquals(newer, CloudSyncMerge.mergeSettings(newer, older))
        assertNull(CloudSyncMerge.mergeSettings(null, null))
        assertEquals(older, CloudSyncMerge.mergeSettings(older, null))
    }

    @Test
    fun `settings merge resolves each field independently by its own timestamp`() {
        val local = SyncSettings(
            lMode = false, shinigamiEyes = true, eqPreset = 2, theme = "DEATH_NOTE",
            updatedAt = 500L,
            lModeUpdatedAt = 100L,
            shinigamiEyesUpdatedAt = 500L,
            eqPresetUpdatedAt = 300L,
            themeUpdatedAt = 400L
        )
        val remote = SyncSettings(
            lMode = true, shinigamiEyes = false, eqPreset = 7, theme = "MYSTIC_OBSIDIAN",
            updatedAt = 450L,
            lModeUpdatedAt = 400L,       // más nuevo -> gana remote.lMode
            shinigamiEyesUpdatedAt = 200L, // más viejo -> conserva local
            eqPresetUpdatedAt = 300L,    // empate -> desempate determinista por valor (7 > 2)
            themeUpdatedAt = 600L        // más nuevo -> gana remote.theme
        )
        val merged = CloudSyncMerge.mergeSettings(local, remote)!!
        assertEquals(true, merged.lMode)
        assertEquals(400L, merged.lModeUpdatedAt)
        assertEquals(true, merged.shinigamiEyes)
        assertEquals(500L, merged.shinigamiEyesUpdatedAt)
        assertEquals(7, merged.eqPreset)
        assertEquals(300L, merged.eqPresetUpdatedAt)
        assertEquals("MYSTIC_OBSIDIAN", merged.theme)
        assertEquals(600L, merged.themeUpdatedAt)
        assertEquals(600L, merged.updatedAt)

        // Simétrico: el resultado no depende de quién es local o remoto.
        val reverse = CloudSyncMerge.mergeSettings(remote, local)!!
        assertEquals(merged, reverse)
    }

    @Test
    fun `playlist tombstone is not resurrected by older active copy and newer copy can recreate`() {
        val deleted = SyncPlaylist(id = "p1", name = "", updatedAt = 500L, deleted = true)
        val olderActive = SyncPlaylist(id = "p1", name = "Vieja", trackIds = listOf(1L), updatedAt = 400L)
        val merged = CloudSyncMerge.mergePlaylists(listOf(olderActive), listOf(deleted)).single()
        assertTrue(merged.deleted)
        assertEquals(500L, merged.updatedAt)
        assertTrue(merged.trackIds.isEmpty())

        val tie = CloudSyncMerge.mergePlaylists(
            listOf(SyncPlaylist(id = "p2", name = "Activa", trackIds = listOf(2L), updatedAt = 700L)),
            listOf(SyncPlaylist(id = "p2", name = "", updatedAt = 700L, deleted = true))
        ).single()
        assertTrue("En empate el tombstone gana", tie.deleted)

        val recreated = SyncPlaylist(id = "p1", name = "Renacida", trackIds = listOf(9L), updatedAt = 900L)
        val afterRecreate = CloudSyncMerge.mergePlaylists(listOf(deleted), listOf(recreated)).single()
        assertFalse(afterRecreate.deleted)
        assertEquals("Renacida", afterRecreate.name)
        assertEquals(listOf(9L), afterRecreate.trackIds)
    }

    @Test
    fun `favorite tombstone with newer timestamp clears older favorite`() {
        val local = listOf(SyncFavorite(5L, favorite = true, judged = true, updatedAt = 100L))
        val remote = listOf(SyncFavorite(5L, favorite = false, judged = false, updatedAt = 300L))
        val merged = CloudSyncMerge.mergeFavorites(local, remote).single()
        assertFalse(merged.favorite)
        assertFalse(merged.judged)
        assertEquals(300L, merged.updatedAt)

        val tie = CloudSyncMerge.mergeFavorites(local, listOf(remote.single().copy(updatedAt = 100L))).single()
        assertFalse("Tombstone gana en empate para no resucitar", tie.favorite)
        assertFalse(tie.judged)
    }

    @Test
    fun `json round trip preserves playlist tombstones and per-field setting timestamps`() {
        val snapshot = CloudSyncSnapshot(
            playlists = listOf(
                SyncPlaylist(id = "gone", name = "", updatedAt = 700L, deleted = true),
                SyncPlaylist(id = "live", name = "Viva", trackIds = listOf(1L), updatedAt = 650L)
            ),
            settings = SyncSettings(
                lMode = true, shinigamiEyes = false, eqPreset = 3, theme = "DEATH_NOTE",
                updatedAt = 900L,
                lModeUpdatedAt = 110L,
                shinigamiEyesUpdatedAt = 220L,
                eqPresetUpdatedAt = 330L,
                themeUpdatedAt = 900L
            ),
            updatedAt = 900L
        )
        val decoded = CloudSyncJson.decode(CloudSyncJson.encode(snapshot))
        assertEquals(snapshot, decoded)
        assertEquals(true, decoded!!.playlists.first { it.id == "gone" }.deleted)

        // Compatibilidad con JSON legacy sin timestamps por campo ni "deleted".
        val legacy = """{"version":1,"playlists":[{"id":"old","name":"Old","trackIds":[1],"updatedAt":10}],"settings":{"lMode":false,"eqPreset":1,"theme":"X","updatedAt":42},"updatedAt":42}"""
        val legacyDecoded = CloudSyncJson.decode(legacy)!!
        assertEquals(false, legacyDecoded.playlists.single().deleted)
        val legacySettings = legacyDecoded.settings!!
        assertEquals(42L, legacySettings.lModeUpdatedAt)
        assertEquals(42L, legacySettings.shinigamiEyesUpdatedAt)
        assertEquals(42L, legacySettings.eqPresetUpdatedAt)
        assertEquals(42L, legacySettings.themeUpdatedAt)
    }

    @Test
    fun `sync does not push when remote already matches merged state`() = runTest {
        val same = CloudSyncSnapshot(
            favorites = listOf(SyncFavorite(1L, true, true, 100L)),
            settings = SyncSettings(lMode = true, eqPreset = 2, theme = "DEATH_NOTE", updatedAt = 100L),
            updatedAt = 100L
        )
        val local = FakeLocal(same)
        val remote = FakeRemote(same)
        val result = CloudSyncCoordinator(remote, local).sync("uid-1", isGuest = false)
        assertTrue(result is CloudSyncResult.Synced)
        assertFalse((result as CloudSyncResult.Synced).pushed)
        assertEquals(1, remote.pullCount)
        assertEquals(0, remote.pushCount)
    }

    @Test
    fun `guest sync is strictly local and never touches remote`() = runTest {
        val local = FakeLocal(CloudSyncSnapshot(updatedAt = 123L))
        val remote = FakeRemote()
        val coordinator = CloudSyncCoordinator(remote, local)
        val result = coordinator.sync(uid = "guest-uid", isGuest = true)
        assertTrue(result is CloudSyncResult.GuestLocalOnly)
        assertEquals(0, remote.pullCount)
        assertEquals(0, remote.pushCount)
        assertEquals(0, local.appliedCount)
        assertEquals(123L, result.snapshot.updatedAt)
    }

    @Test
    fun `authenticated sync pulls merges applies and pushes`() = runTest {
        val localSnapshot = CloudSyncSnapshot(
            favorites = listOf(SyncFavorite(1L, true, true, 100L)),
            updatedAt = 100L
        )
        val remoteSnapshot = CloudSyncSnapshot(
            favorites = listOf(
                SyncFavorite(1L, false, false, 50L),
                SyncFavorite(2L, true, true, 300L)
            ),
            history = listOf(ListeningHistoryItem("x", "X", "Y", "Archive", 400L, 1000L)),
            updatedAt = 400L
        )
        val local = FakeLocal(localSnapshot)
        val remote = FakeRemote(remoteSnapshot)
        val result = CloudSyncCoordinator(remote, local).sync("uid-1", isGuest = false)
        assertTrue(result is CloudSyncResult.Synced)
        val synced = result as CloudSyncResult.Synced
        assertTrue(synced.pushed)
        assertEquals(1, remote.pullCount)
        assertEquals(1, remote.pushCount)
        assertEquals(1, local.appliedCount)
        assertEquals(2, local.snapshot.favorites.size)
        assertEquals(1, local.snapshot.history.size)
        assertEquals(true, local.snapshot.favorites.first { it.trackId == 2L }.favorite)
        assertTrue(remote.lastPushed!!.updatedAt >= 400L)
    }

    @Test
    fun `firestore failure degrades gracefully to local snapshot`() = runTest {
        val local = FakeLocal(CloudSyncSnapshot(updatedAt = 777L))
        val remote = FakeRemote(failPull = true)
        val result = CloudSyncCoordinator(remote, local).sync("uid-2", isGuest = false)
        assertTrue(result is CloudSyncResult.OfflineFallback)
        val fallback = result as CloudSyncResult.OfflineFallback
        assertEquals(777L, fallback.snapshot.updatedAt)
        assertEquals("IllegalStateException", fallback.cause)
        assertEquals(CloudSyncCoordinator.OFFLINE_FALLBACK_MESSAGE, fallback.message)
        assertEquals(0, local.appliedCount)
    }

    @Test
    fun `local change events are suppressed during remote apply`() {
        var events = 0
        val previous = CloudSyncEvents.onLocalChange
        try {
            CloudSyncEvents.onLocalChange = { events++ }
            CloudSyncEvents.notifyChanged()
            assertEquals(1, events)
            CloudSyncEvents.suppressing { CloudSyncEvents.notifyChanged() }
            assertEquals(1, events)
            assertFalse(CloudSyncEvents.suppressing { true }.not())
            CloudSyncEvents.notifyChanged()
            assertEquals(2, events)
        } finally {
            CloudSyncEvents.onLocalChange = previous
        }
    }
}
