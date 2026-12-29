package dev.jdtech.jellyfin.presentation.player

import android.app.Dialog
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.DialogFragment
import androidx.media3.common.C
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.player.local.presentation.PlayerViewModel
import dev.jdtech.jellyfin.settings.domain.AppPreferences

class PlaybackOptionsDialogFragment(
    private val viewModel: PlayerViewModel,
    private val appPreferences: AppPreferences,
    private val playerView: PlayerView,
    private val onLock: () -> Unit,
) : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val items =
            arrayOf(
                getString(CoreR.string.playback_quality),
                getString(CoreR.string.select_subtitle_track),
                getString(CoreR.string.select_audio_track),
                getString(CoreR.string.select_playback_speed),
                getString(CoreR.string.playback_stats),
                getString(CoreR.string.playback_resize),
                getString(CoreR.string.playback_lock),
                getString(CoreR.string.auto_quality),
            )
        return MaterialAlertDialogBuilder(requireActivity())
            .setTitle(getString(CoreR.string.playback_options))
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showQualityDialog()
                    1 ->
                        TrackSelectionDialogFragment(C.TRACK_TYPE_TEXT, viewModel)
                            .show(parentFragmentManager, "trackselectiondialog")
                    2 ->
                        TrackSelectionDialogFragment(C.TRACK_TYPE_AUDIO, viewModel)
                            .show(parentFragmentManager, "trackselectiondialog")
                    3 ->
                        SpeedSelectionDialogFragment(viewModel)
                            .show(parentFragmentManager, "speedselectiondialog")
                    4 ->
                        MaterialAlertDialogBuilder(requireActivity())
                            .setTitle(getString(CoreR.string.playback_stats))
                            .setMessage(viewModel.playbackStats())
                            .setPositiveButton(android.R.string.ok, null)
                            .show()
                    5 -> {
                        playerView.resizeMode =
                            if (playerView.resizeMode == AspectRatioFrameLayout.RESIZE_MODE_FIT) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                    }
                    6 -> onLock()
                    7 -> {
                        val enabled = !appPreferences.getValue(appPreferences.autoQuality)
                        viewModel.setAutoQualityEnabled(enabled)
                    }
                }
            }
            .create()
    }

    private fun showQualityDialog() {
        val labels =
            arrayOf(
                getString(CoreR.string.playback_quality_auto),
                getString(CoreR.string.playback_quality_original),
                "1080p",
                "720p",
                "480p",
            )
        val bitrates = arrayOf<Int?>(null, null, 8_000_000, 4_000_000, 1_500_000)
        MaterialAlertDialogBuilder(requireActivity())
            .setTitle(getString(CoreR.string.playback_quality))
            .setItems(labels) { _, which -> viewModel.applyPlaybackQuality(bitrates[which]) }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        activity?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}
