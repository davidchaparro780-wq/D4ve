package com.auraplayer

import com.auraplayer.data.repository.AdaptiveMediaPair
import com.auraplayer.data.repository.YouTubeMusicRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeExtractorTest {

    @Test
    fun repositoryUsesMaintainedNewPipeAndWorkingInnerTubeClients() {
        assertEquals("v0.27.1", YouTubeMusicRepository.CURRENT_NEWPIPE_VERSION)
        assertEquals("20.10.38", YouTubeMusicRepository.ANDROID_CLIENT_VERSION)
        assertEquals("20.10.4", YouTubeMusicRepository.IOS_CLIENT_VERSION)
        assertTrue(YouTubeMusicRepository.WEB_CLIENT_VERSION.startsWith("2.2026"))
    }

    @Test
    fun newPipeExtractorInitializesWithoutErrors() {
        YouTubeMusicRepository.initNewPipe()
        val repo = YouTubeMusicRepository()
        assertNotNull(repo)
    }

    @Test
    fun adaptiveMediaPairHoldsVideoAndAudioUrls() {
        val pair = AdaptiveMediaPair(
            videoUrl = "https://example.com/v.mp4",
            audioUrl = "https://example.com/a.m4a",
            userAgent = YouTubeMusicRepository.ANDROID_USER_AGENT,
            qualityLabel = "720p"
        )
        assertTrue(pair.videoUrl.endsWith(".mp4"))
        assertTrue(pair.audioUrl.endsWith(".m4a"))
        assertEquals("720p", pair.qualityLabel)
    }
}
