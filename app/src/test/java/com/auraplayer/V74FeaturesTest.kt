package com.auraplayer

import android.net.TestUri
import com.auraplayer.audio.PlaybackPolishLogic
import com.auraplayer.audio.ReplayGainTags
import com.auraplayer.data.model.MediaModel
import com.auraplayer.data.repository.*
import com.auraplayer.widget.TileAction
import com.auraplayer.widget.TileStateMapper
import com.auraplayer.widget.WidgetDisplayState
import com.auraplayer.widget.WidgetPlayPauseIcon
import com.auraplayer.widget.WidgetStateMapper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Pruebas JVM de la versión v7.4.0:
 * Part 1 configuración remota, Part 2 widget/tile, Part 3 música local,
 * Part 4 pulido de reproducción, Part 5 enriquecimiento, Part 6 backup/M3U,
 * Part 7 QR y mirror del actualizador.
 */
class V74FeaturesTest {
    @get:Rule val temp = TemporaryFolder()

    @After
    fun tearDown() {
        SourceChainConfig.clearRemoteDisabledSources()
        SourceChainConfig.ORDERED_SOURCES.forEach { SourceChainConfig.setEnabled(it, true) }
        GlobalConfigStore.apply(GlobalConfig(), persist = false)
    }

    // ---------------------------------------------------------------------
    // Part 1: remote config
    // ---------------------------------------------------------------------

    @Test
    fun remoteConfigParsingDefaultsAndCacheRoundTrip() {
        assertNull(GlobalConfigParser.parse("not-json"))
        val defaults = GlobalConfig()
        assertFalse(defaults.bannerEnabled)
        assertEquals(GlobalConfig.SEVERITY_INFO, defaults.bannerSeverity)
        assertEquals(0, defaults.minVersionCode)
        assertTrue(defaults.disabledSources.isEmpty())
        assertTrue(defaults.notebookRules.isEmpty())
        assertFalse(defaults.maintenanceMode)

        val raw = """
            {
              "bannerEnabled": true,
              "bannerText": "  Aviso global  ",
              "bannerSeverity": "CRITICAL",
              "minVersionCode": 272,
              "forceUpdate": true,
              "updateMessage": "Actualiza ya",
              "disabledSources": ["audius", "INTERNET ARCHIVE", "desconocida"],
              "notebookRules": ["  Regla 1  ", "Regla 1", "Regla 2"],
              "maintenanceMode": true,
              "maintenanceMessage": "Volvemos pronto",
              "updatedAt": 123456
            }
        """.trimIndent()
        val parsed = GlobalConfigParser.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.bannerEnabled)
        assertEquals("Aviso global", parsed.bannerText)
        assertEquals(GlobalConfig.SEVERITY_CRITICAL, parsed.bannerSeverity)
        assertEquals(272, parsed.minVersionCode)
        assertTrue(parsed.forceUpdate)
        assertEquals("Actualiza ya", parsed.updateMessage)
        assertEquals(listOf("Audius", "Archive"), parsed.disabledSources)
        assertEquals(listOf("Regla 1", "Regla 2"), parsed.notebookRules)
        assertTrue(parsed.maintenanceMode)
        assertEquals("Volvemos pronto", parsed.maintenanceMessage)
        assertEquals(123456L, parsed.updatedAt)

        val prefs = InMemorySharedPreferences()
        assertEquals(GlobalConfig(), GlobalConfigParser.fromPrefs(prefs))
        GlobalConfigParser.saveToPrefs(prefs, parsed)
        assertEquals(parsed, GlobalConfigParser.fromPrefs(prefs))
    }

    @Test
    fun disabledSourcesOverrideManualSourceChainToggles() {
        SourceChainConfig.setEnabled("Audius", true)
        SourceChainConfig.setEnabled("Archive", true)
        SourceChainConfig.setRemoteDisabledSources(listOf("audius", "INTERNET ARCHIVE", "nope"))
        assertFalse(SourceChainConfig.isEnabled("Audius"))
        assertTrue(SourceChainConfig.isManuallyEnabled("Audius"))
        assertTrue(SourceChainConfig.isRemotelyDisabled("Audius"))
        assertFalse(SourceChainConfig.isEnabled("Archive"))
        assertTrue(SourceChainConfig.isEnabled("YouTube"))
        assertFalse(SourceChainConfig.enabledSources().contains("Audius"))
        assertFalse(SourceChainConfig.isTrackSourceEnabled("Audius", "https://api.audius.co/x"))
        assertTrue(SourceChainConfig.isTrackSourceEnabled("Música local", "content://media/1"))

        SourceChainConfig.clearRemoteDisabledSources()
        assertTrue(SourceChainConfig.isEnabled("Audius"))
        assertTrue(SourceChainConfig.isEnabled("Archive"))
        assertFalse(SourceChainConfig.isRemotelyDisabled("Audius"))
    }

    @Test
    fun versionGateAndMaintenanceCreatorBypass() {
        assertFalse(GlobalConfigLogic.isVersionBlocked(GlobalConfig(), 1))
        assertTrue(GlobalConfigLogic.isVersionBlocked(GlobalConfig(minVersionCode = 272), 271))
        assertFalse(GlobalConfigLogic.isVersionBlocked(GlobalConfig(minVersionCode = 272), 272))
        assertTrue(GlobalConfigLogic.isVersionBlocked(GlobalConfig(minVersionCode = 100, forceUpdate = true), 200))
        assertFalse(GlobalConfigLogic.isVersionBlocked(GlobalConfig(minVersionCode = 0, forceUpdate = true), 1))
        assertEquals("Actualiza", GlobalConfigLogic.versionGateMessage(GlobalConfig(updateMessage = "Actualiza")))
        assertTrue(GlobalConfigLogic.versionGateMessage(GlobalConfig()).isNotBlank())

        val critical = GlobalConfig(bannerEnabled = true, bannerText = "Crítico", bannerSeverity = "critical")
        assertFalse(GlobalConfigLogic.isBannerDismissible(critical))
        assertEquals("Crítico", GlobalConfigLogic.activeBannerText(critical, GlobalConfigLogic.bannerSignature(critical)))
        val warning = GlobalConfig(bannerEnabled = true, bannerText = "Aviso", bannerSeverity = "warning")
        assertTrue(GlobalConfigLogic.isBannerDismissible(warning))
        assertNull(GlobalConfigLogic.activeBannerText(warning, GlobalConfigLogic.bannerSignature(warning)))
        assertNull(GlobalConfigLogic.activeBannerText(warning.copy(bannerEnabled = false), null))

        val maintenance = GlobalConfig(maintenanceMode = true)
        assertTrue(GlobalConfigLogic.isMaintenanceBlocked(maintenance, isVerifiedCreator = false))
        assertFalse(GlobalConfigLogic.isMaintenanceBlocked(maintenance, isVerifiedCreator = true))
        assertFalse(GlobalConfigLogic.isMaintenanceBlocked(GlobalConfig(maintenanceMode = false), false))
        assertTrue(GlobalConfigLogic.maintenanceMessage(maintenance).isNotBlank())

        assertTrue(GlobalConfigLogic.isVerifiedCreator("Davidchaparro780@gmail.com", true))
        assertTrue(GlobalConfigLogic.isVerifiedCreator("davidchaparro780@gmail.com", true))
        assertFalse(GlobalConfigLogic.isVerifiedCreator("Davidchaparro780@gmail.com", false))
        assertFalse(GlobalConfigLogic.isVerifiedCreator("otro@example.com", true))

        val rules = listOf("A", "B", "C")
        assertEquals("B", GlobalConfigLogic.rotatingRule(rules, 4))
        assertNull(GlobalConfigLogic.rotatingRule(emptyList(), 0))
        assertEquals(0, GlobalConfigLogic.nextRuleTick(listOf("A"), 0))
        assertEquals(1, GlobalConfigLogic.nextRuleTick(rules, 0))
    }

    @Test
    fun remoteConfigRepositoryGuardsWritesAndFallsBackToCache() = runBlocking {
        val ctx = TempTestContext(temp.root)
        val writes = mutableListOf<String>()
        var failReader = false
        val remoteJson = GlobalConfigParser.toJson(
            GlobalConfig(
                bannerEnabled = true,
                bannerText = "Hola",
                disabledSources = listOf("Audius")
            )
        )
        val repo = GlobalConfigRepository(
            context = ctx,
            remoteReader = {
                if (failReader) throw IllegalStateException("offline") else remoteJson
            },
            remoteWriter = { writes += it }
        )

        val refreshed = repo.refresh()
        assertTrue(refreshed.isSuccess)
        assertEquals("Hola", refreshed.getOrNull()?.bannerText)
        assertFalse(SourceChainConfig.isEnabled("Audius"))

        failReader = true
        val offline = repo.refresh()
        assertTrue(offline.isFailure)
        assertEquals("Hola", repo.cached().bannerText)
        assertEquals("Hola", GlobalConfigStore.current().bannerText)

        val config = GlobalConfig(bannerEnabled = true, bannerText = "Nuevo", disabledSources = listOf("Archive"))
        val nonCreator = repo.publish(config, "otro@example.com", true)
        assertTrue(nonCreator.isFailure)
        val unverified = repo.publish(config, "Davidchaparro780@gmail.com", false)
        assertTrue(unverified.isFailure)
        assertTrue(writes.isEmpty())

        val creator = repo.publish(config, "Davidchaparro780@gmail.com", true)
        assertTrue(creator.isSuccess)
        assertEquals(1, writes.size)
        assertTrue(writes.first().contains("Nuevo"))
        assertFalse(SourceChainConfig.isEnabled("Archive"))
    }

    // ---------------------------------------------------------------------
    // Part 2: widget y tile
    // ---------------------------------------------------------------------

    @Test
    fun widgetAndTileStateMapping() {
        val empty = WidgetStateMapper.map(null, null, isPlaying = false)
        assertEquals(WidgetStateMapper.EMPTY_TITLE, empty.title)
        assertTrue(empty.isEmpty)
        assertEquals(WidgetPlayPauseIcon.PLAY, empty.playPauseIcon)
        assertFalse(empty.showCountdown)

        val now = 1_000_000L
        val playing = WidgetStateMapper.map(
            songTitle = "Kira",
            songArtist = "L",
            isPlaying = true,
            timedDeadlineMs = now + 60_000L,
            nowMs = now
        )
        assertFalse(playing.isEmpty)
        assertEquals("Kira", playing.title)
        assertEquals("L", playing.artist)
        assertEquals(WidgetPlayPauseIcon.PAUSE, playing.playPauseIcon)
        assertTrue(playing.showCountdown)
        assertEquals("HORA DE MUERTE // 01:00", playing.countdownLabel)

        val paused = WidgetStateMapper.map("Kira", "", isPlaying = false, endOfTrackActive = true, nowMs = now)
        assertEquals(WidgetPlayPauseIcon.PLAY, paused.playPauseIcon)
        assertEquals(WidgetStateMapper.END_OF_TRACK_LABEL, paused.countdownLabel)
        assertEquals("Artista desconocido", paused.artist)

        val inactive = TileStateMapper.map(nowMs = now)
        assertFalse(inactive.active)
        assertEquals(TileAction.START_SLEEP_15, inactive.action)
        assertEquals(TileStateMapper.START_LABEL, inactive.label)

        val active = TileStateMapper.map(timedDeadlineMs = now + 125_000L, nowMs = now)
        assertTrue(active.active)
        assertEquals(TileAction.CANCEL_SLEEP, active.action)
        assertTrue(active.label.contains("02:05"))

        val endTrack = TileStateMapper.map(endOfTrackActive = true, nowMs = now)
        assertTrue(endTrack.active)
        assertEquals(TileAction.CANCEL_SLEEP, endTrack.action)
    }

    // ---------------------------------------------------------------------
    // Part 3: música local
    // ---------------------------------------------------------------------

    @Test
    fun localMusicMetadataMappingAndPlaylistIntegration() {
        assertTrue(LocalMusicMapper.isSupportedFile("/music/a.mp3"))
        assertTrue(LocalMusicMapper.isSupportedFile("b.FLAC"))
        assertTrue(LocalMusicMapper.isSupportedFile("c.m4a"))
        assertTrue(LocalMusicMapper.isSupportedFile("d.ogg"))
        assertTrue(LocalMusicMapper.isSupportedFile("e.wav"))
        assertFalse(LocalMusicMapper.isSupportedFile("f.txt"))
        assertEquals("flac", LocalMusicMapper.formatFromMimeType("audio/flac"))
        assertEquals("Artist" to "Title", LocalMusicMapper.splitArtistTitle("Artist - Title.mp3"))
        assertEquals("Title", LocalMusicMapper.displayTitle("<unknown>", "Artist - Title.mp3"))
        assertEquals("Artist", LocalMusicMapper.displayArtist("unknown", "Artist - Title.mp3"))
        assertEquals("Álbum desconocido", LocalMusicMapper.displayAlbum(null))
        assertTrue(LocalMusicMapper.estimatedBitrateKbps(10_000_000L, 250_000L) > 0)

        val info = LocalTrackInfo(
            id = 7L,
            title = "Canción local",
            artist = "Artista local",
            album = "Álbum local",
            durationMs = 180_000L,
            uriString = "content://media/external/audio/media/7",
            path = "/storage/emulated/0/Music/local.flac",
            size = 8_000_000L,
            format = "flac"
        )
        val metadata = LocalMusicMapper.toTrackMetadata(info)
        assertEquals("7", metadata.id)
        assertEquals("Música local", metadata.source)
        assertEquals("local", metadata.realSourceName)
        assertTrue(metadata.isDownloadable)
        assertFalse(metadata.isPreview)
        assertEquals("flac", metadata.format)
        assertEquals(info.uriString, metadata.streamUrl)
        assertTrue(metadata.bitrateKbps > 0)

        val uri = TestUri("content://media/external/audio/media/7")
        val model = LocalMusicMapper.toMediaModel(info, uri, null)
        assertEquals("Música local", model.source)
        assertEquals("local", model.realSourceName)
        assertTrue(model.isDownloadable)
        assertEquals("flac", model.audioFormat)
        assertTrue(LocalMusicMapper.isLocalTrack(model))
        assertEquals(LocalMusicMapper.stableIdForUri(info.uriString), LocalMusicMapper.stableIdForUri(info.uriString))
        assertTrue(LocalMusicMapper.stableIdForUri(info.uriString) > 0L)

        val ctx = TempTestContext(temp.root)
        val playlistManager = PlaylistManager(ctx)
        val playlist = playlistManager.createPlaylist("Locales")
        assertTrue(playlistManager.addSongToPlaylist(playlist.id, model.id))
        assertEquals(listOf(model.id), playlistManager.getPlaylists().first { it.id == playlist.id }.songIds)
        playlistManager.recordPlay(model.id)
        assertEquals(1, playlistManager.getPlayCount(model.id))
        assertTrue(playlistManager.getRecentlyPlayedIds().contains(model.id))
        val favorites = FavoritesManager(ctx)
        assertTrue(favorites.toggleFavorite(model.id))
        assertTrue(favorites.isFavorite(model.id))
        val downloaded = CuadernoReglasLogic.descargadas(listOf(model), emptyList())
        assertEquals(listOf(model.id), downloaded.map { it.id })
    }

    // ---------------------------------------------------------------------
    // Part 4: pulido de reproducción
    // ---------------------------------------------------------------------

    @Test
    fun crossfadeGaplessAndReplayGainLogic() {
        assertEquals(0, PlaybackPolishLogic.normalizeCrossfadeSeconds(-2))
        assertEquals(3, PlaybackPolishLogic.normalizeCrossfadeSeconds(9))
        assertEquals(2, PlaybackPolishLogic.normalizeCrossfadeSeconds(2))
        assertTrue(PlaybackPolishLogic.shouldUseGapless(0))
        assertFalse(PlaybackPolishLogic.shouldUseGapless(1))

        assertTrue(PlaybackPolishLogic.shouldApplyCrossfade(1, 200_000L, false, true, true, false))
        assertFalse(PlaybackPolishLogic.shouldApplyCrossfade(0, 200_000L, false, true, true, false))
        assertFalse(PlaybackPolishLogic.shouldApplyCrossfade(1, 10_000L, false, true, true, false))
        assertFalse(PlaybackPolishLogic.shouldApplyCrossfade(1, 200_000L, true, true, true, false))
        assertFalse(PlaybackPolishLogic.shouldApplyCrossfade(1, 200_000L, false, false, true, false))
        assertFalse(PlaybackPolishLogic.shouldApplyCrossfade(1, 200_000L, false, true, true, true))

        val factor = PlaybackPolishLogic.effectiveVolumeFactor(0.8f, 0.5f, 0.9f, false)
        assertEquals(0.36f, factor, 0.001f)
        assertEquals(1f, PlaybackPolishLogic.effectiveVolumeFactor(0.8f, 0.5f, 0.9f, true), 0.0001f)
        assertEquals(1f, PlaybackPolishLogic.effectiveVolumeFactor(Float.NaN, 2f, 1f), 0.0001f)

        assertEquals(-3.5f, PlaybackPolishLogic.parseReplayGainDb("-3.5 dB")!!, 0.001f)
        assertEquals(2.1f, PlaybackPolishLogic.parseReplayGainDb("+2.1dB")!!, 0.001f)
        assertEquals(-4.25f, PlaybackPolishLogic.parseReplayGainDb("-4,25")!!, 0.001f)
        assertNull(PlaybackPolishLogic.parseReplayGainDb("abc"))
        assertNull(PlaybackPolishLogic.parseReplayGainDb(null))
        assertEquals(15f, PlaybackPolishLogic.parseReplayGainDb("+99 dB")!!, 0.001f)

        val half = PlaybackPolishLogic.replayGainLinearGain(-6.0206f, enabled = true)
        assertEquals(0.5f, half, 0.01f)
        assertEquals(1f, PlaybackPolishLogic.replayGainLinearGain(null, enabled = true), 0.0001f)
        assertEquals(1f, PlaybackPolishLogic.replayGainLinearGain(-6.0206f, enabled = false), 0.0001f)
        assertEquals(PlaybackPolishLogic.MIN_LINEAR_GAIN, PlaybackPolishLogic.replayGainLinearGain(-40f, enabled = true), 0.0001f)

        val db = PlaybackPolishLogic.replayGainDbFromTags(mapOf("REPLAYGAIN_TRACK_GAIN" to "-2.0 dB"))
        assertEquals(-2.0f, db!!, 0.001f)
        assertNull(PlaybackPolishLogic.replayGainDbFromTags(emptyMap()))

        val ctx = TempTestContext(temp.root)
        val pm = PlaylistManager(ctx)
        assertEquals(1, pm.getCrossfadeSeconds())
        pm.setCrossfadeSeconds(8)
        assertEquals(3, pm.getCrossfadeSeconds())
        pm.setCrossfadeSeconds(-1)
        assertEquals(0, pm.getCrossfadeSeconds())
        pm.setCrossfadeSeconds(2)
        assertEquals(2, pm.getCrossfadeSeconds())

        val vorbis = "REPLAYGAIN_TRACK_GAIN=-3.5 dB\nREPLAYGAIN_ALBUM_GAIN=-2,0 dB".toByteArray(Charsets.ISO_8859_1)
        val tags = ReplayGainTags.parseBytes(vorbis)
        assertEquals("-3.5 dB", tags["replaygain_track_gain"])
        val id3 = "TXXX\u0000replaygain_album_gain\u0000+1.2 dB".toByteArray(Charsets.ISO_8859_1)
        assertEquals("+1.2 dB", ReplayGainTags.parseBytes(id3)["replaygain_album_gain"])
        assertTrue(ReplayGainTags.parseBytes("sin etiquetas".toByteArray()).isEmpty())
        assertTrue(ReplayGainTags.parseBytes(ByteArray(0)).isEmpty())
    }

    // ---------------------------------------------------------------------
    // Part 5: enriquecimiento
    // ---------------------------------------------------------------------

    @Test
    fun enrichmentLogicProvidersScoringAndCache() {
        assertTrue(TrackEnrichmentLogic.isEligibleSource("Audius", "audius"))
        assertTrue(TrackEnrichmentLogic.isEligibleSource("Música local", "local"))
        assertTrue(TrackEnrichmentLogic.isEligibleSource("ccMixter", "ccmixter"))
        assertFalse(TrackEnrichmentLogic.isEligibleSource("YouTube", "youtube"))

        assertTrue(TrackEnrichmentLogic.needsEnrichment("Song", "Artist", "Album", null, "Audius", "audius"))
        assertFalse(TrackEnrichmentLogic.needsEnrichment("Song", "Artist", "Album", "file:///cover.jpg", "Audius", "audius"))
        assertTrue(TrackEnrichmentLogic.needsEnrichment("Song", "Artista desconocido", "Álbum desconocido", "file:///c.jpg", "local", "local"))
        assertFalse(TrackEnrichmentLogic.needsEnrichment("Song", "Artist", "Album", null, "YouTube", "youtube"))

        assertFalse(TrackEnrichmentLogic.allowNetwork(online = false, dataSaver = false))
        assertFalse(TrackEnrichmentLogic.allowNetwork(online = true, dataSaver = true))
        assertTrue(TrackEnrichmentLogic.allowNetwork(online = true, dataSaver = true, force = true))
        assertTrue(TrackEnrichmentLogic.allowNetwork(online = true, dataSaver = false))

        assertEquals(
            TrackEnrichmentLogic.fingerprint("Song", "Artist", "Album"),
            TrackEnrichmentLogic.fingerprint("  song  ", "ARTIST", "album")
        )
        assertTrue(
            TrackEnrichmentLogic.fingerprint("A", "B") != TrackEnrichmentLogic.fingerprint("C", "D")
        )

        val itunes = TrackEnrichmentLogic.parseItunesResults(
            """{"results":[{"trackName":"Canción","artistName":"Artista","collectionName":"Álbum","artworkUrl100":"https://x/100x100bb.jpg"}]}"""
        )
        assertEquals(1, itunes.size)
        assertEquals("https://x/600x600bb.jpg", itunes.first().artworkUrl)
        assertEquals("itunes", itunes.first().provider)

        val deezer = TrackEnrichmentLogic.parseDeezerResults(
            """{"data":[{"title":"Canción","artist":{"name":"Artista"},"album":{"title":"Álbum","cover_xl":"https://d/cover.jpg"}}]}"""
        )
        assertEquals("https://d/cover.jpg", deezer.first().artworkUrl)
        assertEquals("deezer", deezer.first().provider)

        val mb = TrackEnrichmentLogic.parseMusicBrainzResults(
            """{"recordings":[{"title":"Canción","artist-credit":[{"name":"Artista"}],"releases":[{"id":"rel-1","title":"Álbum"}]}]}"""
        )
        assertEquals("https://coverartarchive.org/release/rel-1/front-500", mb.first().artworkUrl)
        assertEquals("musicbrainz", mb.first().provider)

        val best = TrackEnrichmentLogic.pickBest(itunes + deezer, "Cancion", "Artista")
        assertNotNull(best)
        assertTrue(TrackEnrichmentLogic.score(itunes.first(), "Canción", "Artista") >= TrackEnrichmentLogic.MIN_MATCH_SCORE)
        assertNull(TrackEnrichmentLogic.pickBest(itunes, "Otra totalmente distinta", "Nadie"))

        val entry = TrackEnrichment(
            fingerprint = "fp",
            title = "Canción",
            artist = "Artista",
            artworkUrl = "https://x/cover.jpg",
            provider = "itunes",
            updatedAt = 1000L
        )
        assertEquals(entry, TrackEnrichmentLogic.decodeCacheEntry(TrackEnrichmentLogic.encodeCacheEntry(entry)))
        assertTrue(TrackEnrichmentLogic.isCacheFresh(entry, 2000L))
        assertFalse(TrackEnrichmentLogic.isCacheFresh(entry, 1000L + TrackEnrichmentLogic.POSITIVE_TTL_MS + 1L))
        val negative = entry.copy(negative = true, provider = "none", artworkUrl = "")
        assertTrue(TrackEnrichmentLogic.isCacheFresh(negative, 1000L + TrackEnrichmentLogic.NEGATIVE_TTL_MS - 1L))
        assertFalse(TrackEnrichmentLogic.isCacheFresh(negative, 1000L + TrackEnrichmentLogic.NEGATIVE_TTL_MS + 1L))

        val prefs = InMemorySharedPreferences()
        val artDir = temp.newFolder("enrichment_art")
        val repo = TrackEnrichmentRepository(
            context = TempTestContext(temp.root),
            prefs = prefs,
            artworkDir = artDir,
            nowProvider = { 5000L }
        )
        val fp = TrackEnrichmentLogic.fingerprint("Canción", "Artista", "Álbum")
        prefs.edit().putString(
            "cache_$fp",
            TrackEnrichmentLogic.encodeCacheEntry(entry.copy(fingerprint = fp, updatedAt = 4000L))
        ).apply()
        val cached = runBlocking {
            repo.enrich("Canción", "Artista", "Álbum", online = false, dataSaver = false)
        }
        assertEquals(fp, cached?.fingerprint)
        val uncached = runBlocking {
            repo.enrich("Otra", "Nadie", "", online = false, dataSaver = false)
        }
        assertNull(uncached)
    }

    // ---------------------------------------------------------------------
    // Part 6: backup / restore / M3U
    // ---------------------------------------------------------------------

    private fun sampleSnapshot(): BackupSnapshot = BackupSnapshot(
        version = 1,
        timestamp = 987654L,
        favorites = setOf(1L, 2L, 3L),
        judged = setOf(2L, 3L, 4L),
        playlists = listOf(
            BackupPlaylist("p1", "Kira", listOf(1L, 2L), 111L),
            BackupPlaylist("p2", "L", emptyList(), 222L)
        ),
        history = listOf(3L, 1L),
        playCounts = mapOf(1L to 5, 2L to 1),
        settings = BackupSettings(
            fadePlayback = false,
            hideShortAudioSec = 15,
            hapticEnabled = true,
            visualizerSensitivity = 1.25f,
            themeAccent = "MYSTIC_OBSIDIAN",
            crossfadeSeconds = 2,
            replayGainEnabled = false,
            lModeEnabled = true,
            shinigamiEyes = true,
            sleepMode = "MIN_15",
            sleepRemainingMs = 600000L,
            eqEnabled = true,
            eqSpatial8d = true,
            eqBass = 300,
            eqVirtualizer = 250,
            eqLoudness = 100,
            eqPresetIndex = -1,
            eqBands = listOf(1.5f, -2.25f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 3.0f)
        ),
        queue = BackupQueue(
            entries = listOf(
                BackupQueueEntry(7L, "content://track/7", "Título", "Artista", "Álbum", "file://art.jpg", 12345L)
            ),
            currentIndex = 0,
            positionMs = 42L,
            wasPlaying = true
        )
    )

    @Test
    fun backupJsonZipAndM3uRoundTrip() {
        val snapshot = sampleSnapshot()
        val json = BackupCodec.encode(snapshot)
        assertEquals(snapshot, BackupCodec.decode(json))

        // Importación parcial segura: una sección corrupta no invalida las demás.
        val partial = """
            {
              "version": 1,
              "favorites": [10, 20],
              "playlists": [{"id":"bad","songs":"no-array"}],
              "settings": {"l_mode_enabled": true},
              "queue": {"entries":[{"id":1,"uri":""}]}
            }
        """.trimIndent()
        val decodedPartial = BackupCodec.decode(partial)
        assertNotNull(decodedPartial)
        assertEquals(setOf(10L, 20L), decodedPartial!!.favorites)
        assertTrue(decodedPartial.playlists.isEmpty())
        assertEquals(true, decodedPartial.settings.lModeEnabled)
        assertNull(decodedPartial.queue)
        assertNull(BackupCodec.decode("versión 2"))
        assertNull(BackupCodec.decode("""{"version":2,"favorites":[1]}"""))

        val zip = BackupCodec.encodeZip(snapshot)
        assertTrue(BackupCodec.isZip(zip))
        assertEquals(snapshot, BackupCodec.decodeZip(zip))
        assertNull(BackupCodec.decodeZip(byteArrayOf(1, 2, 3)))

        val tracks = mapOf(
            1L to BackupM3uTrackInfo("Uno", "Artista A", 61_000L, "/music/uno.mp3"),
            2L to BackupM3uTrackInfo("Dos", "Artista B", 120_000L, "/music/dos.flac")
        )
        val m3u = BackupCodec.encodeM3u(snapshot.playlists, tracks)
        val parsed = BackupCodec.parseM3u(m3u)
        assertEquals(2, parsed.size)
        assertEquals("Kira", parsed.first().name)
        assertEquals(2, parsed.first().entries.size)
        assertEquals(1L, parsed.first().entries.first().trackId)
        assertEquals("/music/uno.mp3", parsed.first().entries.first().location)
        assertEquals("Uno", parsed.first().entries.first().title)
        assertEquals(61L, parsed.first().entries.first().durationSec)
        val fromM3u = BackupCodec.snapshotFromM3u(parsed, 1000L)
        assertEquals(listOf(1L, 2L), fromM3u.playlists.first().songIds)

        val plain = "#EXTM3U\n#EXTINF:10,Art - Song\ncontent://x\n"
        val parsedPlain = BackupCodec.parseM3u(plain)
        assertEquals(1, parsedPlain.size)
        assertEquals("content://x", parsedPlain.first().entries.first().location)
        assertNull(parsedPlain.first().entries.first().trackId)
        assertTrue(BackupCodec.parseM3u("").isEmpty())
    }

    @Test
    fun backupManagerRestoresJsonZipAndM3uPartiallySafely() = runBlocking {
        val ctx = TempTestContext(temp.root)
        val manager = BackupManager(ctx)
        val snapshot = sampleSnapshot().copy(
            settings = sampleSnapshot().settings.copy(eqPresetIndex = 0, eqBands = emptyList())
        )
        val jsonResult = manager.importBackupBytes(BackupCodec.encode(snapshot).toByteArray(Charsets.UTF_8))
        assertTrue(jsonResult.isSuccess)
        val summary = jsonResult.getOrThrow()
        assertEquals(2, summary.playlists)
        assertEquals(3, summary.favorites)
        assertEquals(1, summary.queueSongs)
        assertTrue(summary.historyEntries > 0)

        val pm = PlaylistManager(ctx)
        val kira = pm.getPlaylists().first { it.name == "Kira" }
        assertEquals(listOf(1L, 2L), kira.songIds)
        assertTrue(FavoritesManager(ctx).isFavorite(1L))
        assertTrue(FavoritesManager(ctx).isJudged(4L))
        assertEquals(5, pm.getPlayCount(1L))
        assertEquals(listOf(3L, 1L), pm.getRecentlyPlayedIds().take(2))
        assertEquals(2, pm.getCrossfadeSeconds())
        assertFalse(pm.isReplayGainEnabled())
        val settings = SettingsManager.getInstance(ctx)
        assertTrue(settings.lModeEnabled)
        assertEquals(true, settings.shinigamiEyesPreference)
        val sleepPrefs = ctx.getSharedPreferences("dave_sleep_timer", 0)
        assertEquals("MIN_15", sleepPrefs.getString("mode", null))
        assertTrue(sleepPrefs.getLong("deadline_ms", 0L) > System.currentTimeMillis())
        assertEquals(1, QueueStore(ctx).load()?.entries?.size)

        val zipSnapshot = BackupSnapshot(
            timestamp = 2L,
            playlists = listOf(BackupPlaylist("z1", "ZIP Lista", listOf(99L))),
            settings = BackupSettings(crossfadeSeconds = 1)
        )
        val zipResult = manager.importBackupBytes(BackupCodec.encodeZip(zipSnapshot))
        assertTrue(zipResult.isSuccess)
        assertEquals(1, zipResult.getOrThrow().playlists)
        assertTrue(pm.getPlaylists().any { it.name == "ZIP Lista" && 99L in it.songIds })

        val m3u = "#EXTM3U\n#PLAYLIST:M3U Test\n#DAVE-ID:77\n#EXTINF:10,Art - Song\ncontent://x\n"
        val m3uResult = manager.importBackupBytes(m3u.toByteArray(Charsets.UTF_8))
        assertTrue(m3uResult.isSuccess)
        assertEquals(1, m3uResult.getOrThrow().playlists)
        assertEquals(1, m3uResult.getOrThrow().tracksMatched)
        assertTrue(pm.getPlaylists().any { it.name == "M3U Test" && 77L in it.songIds })

        assertTrue(manager.importBackupBytes(ByteArray(0)).isFailure)
        assertTrue(manager.importBackupBytes("no es copia".toByteArray()).isFailure)
    }

    // ---------------------------------------------------------------------
    // Part 7: QR + mirror del actualizador
    // ---------------------------------------------------------------------

    @Test
    fun qrPayloadFormattingAndParsing() {
        assertEquals("dave://track/42", QrPayloads.trackDeepLink(42L))
        assertEquals(QrDeepLink.Track(42L), QrPayloads.parse("dave://track/42"))
        assertEquals(QrDeepLink.Track(42L), QrPayloads.parse("dave://track/42?from=qr"))
        assertNull(QrPayloads.parse("dave://track/0"))
        assertNull(QrPayloads.parse("dave://track/abc"))

        val playlistLink = QrPayloads.playlistDeepLink("lista kira/1")
        assertTrue(playlistLink.startsWith("dave://playlist/"))
        assertEquals(QrDeepLink.Playlist("lista kira/1"), QrPayloads.parse(playlistLink))

        assertEquals(QrPayloads.RELEASES_LATEST_URL, QrPayloads.appUpdateQrPayload())
        assertEquals(QrDeepLink.ExternalUrl(QrPayloads.RELEASES_LATEST_URL), QrPayloads.parse(QrPayloads.RELEASES_LATEST_URL))
        assertNull(QrPayloads.parse("texto libre"))
        assertNull(QrPayloads.parse(""))

        val share = QrPayloads.trackShareText(5L, "Canción", "Artista", "Álbum")
        assertTrue(share.contains("Canción"))
        assertTrue(share.contains("dave://track/5"))
        assertEquals("dave://track/5", QrPayloads.trackQrPayload(5L, "Canción", "Artista"))
        assertTrue(QrPayloads.trackQrPayload(0L, "Canción", "Artista").contains("Canción"))
        assertTrue(QrPayloads.playlistShareText("p1", "Kira").contains("dave://playlist/p1"))
        assertTrue(QrPayloads.appShareText().contains(QrPayloads.RELEASES_LATEST_URL))
    }

    @Test
    fun updaterMirrorsAndRateLimitFallbackSelection() {
        val urls = updaterVersionJsonUrls()
        assertEquals(
            listOf(
                RAW_GITHUB_VERSION_JSON,
                GITHUB_PAGES_VERSION_JSON,
                RELEASE_VERSION_JSON,
                LEGACY_RAW_VERSION_JSON
            ),
            urls
        )
        assertEquals(urls.size, urls.distinct().size)
        assertTrue(urls.any { it.contains("davidchaparro780-wq.github.io/D4ve/version.json") })
        assertEquals(
            listOf("a", "b"),
            updaterVersionJsonUrls("a", "b", "", "a")
        )

        assertTrue(isGitHubRateLimited(429, null, null))
        assertTrue(isGitHubRateLimited(403, "0", null))
        assertTrue(isGitHubRateLimited(403, null, "60"))
        assertFalse(isGitHubRateLimited(403, "5", null))
        assertFalse(isGitHubRateLimited(200, "0", null))
        assertFalse(isGitHubRateLimited(404, null, null))

        assertEquals(urls[1], nextUntriedMirror(urls, setOf(urls[0])))
        assertEquals(urls[0], nextUntriedMirror(urls, emptySet()))
        assertEquals("b", nextUntriedMirror(listOf("a", "b"), setOf("a")))
        assertNull(nextUntriedMirror(urls, urls.toSet()))

        val payload = parseVersionJsonPayload(
            """{"versionCode":272,"versionName":"7.4.0","downloadUrl":"https://github.com/davidchaparro780-wq/D4ve/releases/download/v7.4.0/app-release.apk","changelog":"Notas","fileSizeMb":9.1,"sha256":"${"a".repeat(64)}"}"""
        )
        assertNotNull(payload)
        assertEquals("7.4.0", payload!!.versionName)
        assertEquals(272L, payload.versionCode)
        assertEquals("a".repeat(64), payload.sha256)
        assertTrue(isVersionJsonNewer(payload, "7.3.0", 271L))
        assertFalse(isVersionJsonNewer(payload, "7.4.0", 272L))
        assertFalse(isVersionJsonNewer(payload.copy(versionCode = 0L, versionName = "7.3.0"), "7.3.0", 271L))
        assertNull(parseVersionJsonPayload("{}"))
        assertNull(parseVersionJsonPayload("no json"))
        assertNull(parseVersionJsonPayload(null))
    }
}
