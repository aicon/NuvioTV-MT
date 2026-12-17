package com.nuvio.tv.ui.screens.player

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.nuvio.tv.core.party.PartyRepository
import com.nuvio.tv.core.party.PartyUiState
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.core.addon.AddonPlayerEventDispatcher
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPlayPauseTest {
    @Test
    fun `play pause clears ExoPlayer play intent while rebuffering`() {
        val controller = controllerWithExoPlayer(playWhenReady = true)

        controller.onEvent(PlayerEvent.OnPlayPause, showPlaybackControls = false)

        assertFalse(requireNotNull(controller._exoPlayer).playWhenReady)
        verify { controller.userPausedManually = true }
    }

    @Test
    fun `play pause restores ExoPlayer play intent when paused while buffering`() {
        val controller = controllerWithExoPlayer(playWhenReady = false)

        controller.onEvent(PlayerEvent.OnPlayPause, showPlaybackControls = false)

        assertTrue(requireNotNull(controller._exoPlayer).playWhenReady)
    }

    @Test
    fun `dedicated play preserves active ExoPlayer play intent during a rebuffer`() {
        val controller = controllerWithExoPlayer(playWhenReady = true)

        controller.onEvent(PlayerEvent.OnSetPlaybackPaused(paused = false), showPlaybackControls = false)

        assertTrue(requireNotNull(controller._exoPlayer).playWhenReady)
        verify(exactly = 0) { controller.userPausedManually = true }
    }

    @Test
    fun `dedicated pause clears ExoPlayer play intent during a rebuffer`() {
        val controller = controllerWithExoPlayer(playWhenReady = true)

        controller.onEvent(PlayerEvent.OnSetPlaybackPaused(paused = true), showPlaybackControls = false)

        assertFalse(requireNotNull(controller._exoPlayer).playWhenReady)
        verify { controller.userPausedManually = true }
    }

    @Test
    fun `manual pause during a rebuffer leaves MediaTrail to the Exo listener`() {
        verifyExoPlayPauseDoesNotEmitMediaTrail(Player.STATE_BUFFERING, hasRenderedFirstFrame = true)
    }

    @Test
    fun `manual pause before the first frame does not emit MediaTrail from the play pause handler`() {
        verifyExoPlayPauseDoesNotEmitMediaTrail(Player.STATE_BUFFERING, hasRenderedFirstFrame = false)
    }

    @Test
    fun `manual pause while playing leaves MediaTrail to the Exo listener`() {
        verifyExoPlayPauseDoesNotEmitMediaTrail(Player.STATE_READY, hasRenderedFirstFrame = true)
    }

    private fun verifyExoPlayPauseDoesNotEmitMediaTrail(
        playbackState: Int,
        hasRenderedFirstFrame: Boolean,
    ) {
        val controller = controllerWithExoPlayer(playWhenReady = true, playbackState = playbackState)
        val dispatcher = mockk<AddonPlayerEventDispatcher>(relaxed = true)
        every { controller.hasRenderedFirstFrame } returns hasRenderedFirstFrame
        every { controller.addonPlayerEventDispatcher } returns dispatcher
        every { controller.addonPlayerEventsEnabled } returns true
        every { controller._playbackTimeline } returns MutableStateFlow(PlaybackTimelineState(isLive = true))

        controller.onEvent(PlayerEvent.OnPlayPause, showPlaybackControls = false)

        verify(exactly = 0) {
            dispatcher.emit(any(), any(), any(), any(), any(), any())
        }
    }

    private fun controllerWithExoPlayer(
        playWhenReady: Boolean,
        playbackState: Int = Player.STATE_BUFFERING,
    ): PlayerRuntimeController {
        var playIntent = playWhenReady
        val player = mockk<ExoPlayer>(relaxed = true)
        every { player.playbackState } returns playbackState
        every { player.isPlaying } answers { playbackState == Player.STATE_READY && playIntent }
        every { player.playWhenReady } answers { playIntent }
        every { player.pause() } answers { playIntent = false }
        every { player.play() } answers { playIntent = true }

        val party = mockk<PartyRepository>()
        every { party.state } returns MutableStateFlow(PartyUiState())
        every { party.playback } returns MutableStateFlow(null)
        val controller = mockk<PlayerRuntimeController>(relaxed = true)
        every { controller.currentInternalPlayerEngine } returns InternalPlayerEngine.EXOPLAYER
        every { controller._exoPlayer } returns player
        every { controller._uiState } returns MutableStateFlow(PlayerUiState())
        every { controller.party } returns party

        return controller
    }
}
