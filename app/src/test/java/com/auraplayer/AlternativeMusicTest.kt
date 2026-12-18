package com.auraplayer

import com.auraplayer.data.repository.AlternativeMusicRepository
import com.auraplayer.data.repository.YouTubeMusicRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlternativeMusicTest {

    @Test
    fun parsesAudiusTracksAndRespectsGatingAndDownloadFlags() {
        val sampleJson = """
            {
              "data": [
                {
                  "id": "YmJWK",
                  "title": "Open LoFi Beat",
                  "duration": 180,
                  "genre": "Electronic",
                  "is_stream_gated": false,
                  "is_downloadable": true,
                  "user": { "name": "Open Artist" },
                  "artwork": { "480x480": "https://cdn.example/art480.jpg" }
                },
                {
                  "id": "StreamOnly1",
                  "title": "Stream Only Track",
                  "duration": 210,
                  "genre": "Pop",
                  "is_stream_gated": false,
                  "is_downloadable": false,
                  "user": { "name": "Stream Artist" },
                  "artwork": { "150x150": "https://cdn.example/art150.jpg" }
                },
                {
                  "id": "Gated99",
                  "title": "Gated Track",
                  "duration": 200,
                  "is_stream_gated": true,
                  "is_downloadable": false,
                  "user": { "name": "Locked Artist" }
                }
              ]
            }
        """.trimIndent()

        val allOpen = AlternativeMusicRepository.parseAudiusTracks(sampleJson, requireDownloadable = false)
        assertEquals(2, allOpen.size)
        assertEquals("au_YmJWK", allOpen[0].id)
        assertTrue(allOpen[0].isDownloadable)
        assertEquals("https://cdn.example/art480.jpg", allOpen[0].coverUrl)
        assertEquals(
            "https://api.audius.co/v1/tracks/YmJWK/stream?app_name=DaVEPlayer",
            allOpen[0].audioUrl
        )
        assertFalse(allOpen[1].isDownloadable)
        assertEquals("https://cdn.example/art150.jpg", allOpen[1].coverUrl)

        val downloadableOnly = AlternativeMusicRepository.parseAudiusTracks(sampleJson, requireDownloadable = true)
        assertEquals(1, downloadableOnly.size)
        assertEquals("au_YmJWK", downloadableOnly[0].id)
    }

    @Test
    fun parsesArchiveSearchAndRejectsRestrictedOrPrivateFiles() {
        val searchJson = """
            {
              "response": {
                "docs": [
                  {
                    "identifier": "open-song-1",
                    "title": ["Open Song"],
                    "creator": "Creative Artist",
                    "licenseurl": "https://creativecommons.org/licenses/by/4.0/"
                  }
                ]
              }
            }
        """.trimIndent()
        val docs = AlternativeMusicRepository.parseArchiveSearchDocs(searchJson)
        assertEquals(1, docs.size)
        assertEquals("open-song-1", docs[0].identifier)
        assertEquals("Open Song", docs[0].title)

        val restrictedMeta = """
            {
              "metadata": { "access-restricted-item": "true" },
              "files": [{ "name": "song.mp3", "length": "180.5", "source": "original" }]
            }
        """.trimIndent()
        assertNull(AlternativeMusicRepository.pickOpenArchiveMp3(restrictedMeta, "open-song-1"))

        val openMeta = """
            {
              "metadata": { "access-restricted-item": "false" },
              "files": [
                { "name": "secret.mp3", "length": "180", "private": "true", "source": "original" },
                { "name": "Open Track 01.mp3", "length": "03:45", "source": "original" }
              ]
            }
        """.trimIndent()
        val chosen = AlternativeMusicRepository.pickOpenArchiveMp3(openMeta, "open-song-1")
        assertNotNull(chosen)
        assertEquals(225, chosen!!.durationSec)
        assertEquals(
            "https://archive.org/download/open-song-1/Open%20Track%2001.mp3",
            chosen.downloadUrl
        )
    }

    @Test
    fun detectsRateLimitsAndManagesCooldownState() {
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit("LOGIN_REQUIRED: Sign in to confirm you're not a bot"))
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit("HTTP 429 Too Many Requests"))
        assertTrue(YouTubeMusicRepository.isBotBlockOrRateLimit(null, httpCode = 403))
        assertFalse(YouTubeMusicRepository.isBotBlockOrRateLimit("Socket timeout"))

        assertEquals(120_000L, YouTubeMusicRepository.parseRetryAfterMs("120"))
        assertEquals(30_000L, YouTubeMusicRepository.parseRetryAfterMs("2"))
        assertEquals(YouTubeMusicRepository.RATE_LIMIT_COOLDOWN_MS, YouTubeMusicRepository.parseRetryAfterMs(null))

        val repo = YouTubeMusicRepository()
        repo.clearCooldowns()
        assertFalse(repo.isInCooldown("youtube_player", nowMs = 1000L))
        repo.recordCooldown("youtube_player", durationMs = 60_000L, reason = "HTTP 429", nowMs = 1000L)
        assertTrue(repo.isInCooldown("youtube_player", nowMs = 30_000L))
        assertFalse(repo.isInCooldown("youtube_player", nowMs = 61_001L))
        assertTrue(YouTubeMusicRepository.formatUserFriendlyBlockMessage("HTTP 429").contains("Audius"))
    }
}
