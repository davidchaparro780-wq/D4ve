package com.auraplayer

import com.auraplayer.data.repository.*
import com.auraplayer.service.PlayCounter
import java.io.ByteArrayOutputStream
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackAndStorageTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun sameSizeAndNamePreservesBothFiles() {
        val first = temp.newFile("foto.jpg").apply { writeText("AAAA") }
        val second = VaultFiles.reserve(temp.root, first.name)
        VaultFiles.writeReserved(second, 4) { "BBBB".byteInputStream() }
        assertEquals("AAAA", first.readText())
        assertEquals("BBBB", second.readText())
    }

    @Test fun reserveAlsoChecksPersistentCopies() {
        val mirror = temp.newFolder("mirror")
        File(mirror, "foto.jpg").writeText("old")
        assertEquals("foto_1.jpg", VaultFiles.reserve(temp.root, "foto.jpg", listOf(mirror)).name)
    }

    @Test fun cancellingOnlyRemovesTheNewCopies() {
        val mirror = temp.newFolder("mirror")
        val original = temp.newFile("foto.jpg").apply { writeText("AAAA") }
        val priorCopy = original.copyTo(File(mirror, original.name))
        val fresh = VaultFiles.reserve(temp.root, original.name, listOf(mirror))
        fresh.writeText("BBBB")
        val replica = fresh.copyTo(File(mirror, fresh.name))
        VaultFiles.cancelImport(fresh, replica)
        assertFalse(fresh.exists())
        assertFalse(replica.exists())
        assertEquals("AAAA", original.readText())
        assertEquals("AAAA", priorCopy.readText())
    }

    @Test fun incompleteFileIsRemoved() {
        val file = VaultFiles.reserve(temp.root, "foto.jpg")
        assertThrows(IllegalStateException::class.java) {
            VaultFiles.writeReserved(file, 4) { "AA".byteInputStream() }
        }
        assertFalse(file.exists())
    }

    @Test fun failedMediaStorePublishesRollBackOnlyDestination() {
        val source = temp.newFile().apply { writeText("original") }
        var rollbacks = 0
        for (stream in listOf(null, ByteArrayOutputStream())) {
            assertThrows(IllegalStateException::class.java) {
                VaultFiles.publish(source, { stream }, { false }, { rollbacks++ })
            }
        }
        assertEquals(2, rollbacks)
        assertEquals("original", source.readText())
    }

    @Test fun pathMatchesExactly() {
        val paths = setOf("/a/viaje_foto.jpg", "viaje_foto.jpg")
        assertFalse(VaultFiles.hidden("/b/foto.jpg", paths))
        assertFalse(VaultFiles.hidden("/b/viaje_foto.jpg", paths))
        assertTrue(VaultFiles.hidden("/a/viaje_foto.jpg", paths))
    }

    @Test fun validatesEntireBackupBeforeApplying() {
        val valid = """{"id":"1","name":"A","songs":[21,22]}"""
        validatePlaylistBackup(JSONObject("""{"playlists":[$valid]}"""))
        for (invalid in listOf("""{"id":"2","name":"B"}""", valid, """{"id":"2","name":"B","songs":[null]}""")) {
            assertThrows(Exception::class.java) {
                validatePlaylistBackup(JSONObject("""{"playlists":[$valid,$invalid]}"""))
            }
        }
    }

    @Test fun playlistIsUtf8OrderedAndSingleLinePerTag() {
        val content = formatM3u8("Día", listOf(
            M3uTrack(2500, "A", "B\nC", "/música/1.mp3"),
            M3uTrack(-1, "D", "E", "content://media/2")
        ))
        assertEquals("#EXTM3U\n#PLAYLIST:Día\n#EXTINF:2,A - B C\n/música/1.mp3\n#EXTINF:0,D - E\ncontent://media/2\n", content)
    }

    @Test fun playCountWaitsForPlaybackAndDoesNotCountResume() {
        val ids = mutableListOf<Long>()
        val counter = PlayCounter { ids.add(it) }
        counter.update("3", true, false, false)
        assertTrue(ids.isEmpty())
        counter.update("3", false, true, false)
        counter.update("3", false, false, false)
        counter.update("3", false, true, false)
        counter.update("4", true, true, false)
        counter.update("4", true, true, false)
        counter.update("online_5", true, true, false)
        assertEquals(listOf(3L, 4L, 4L), ids)
    }
}
