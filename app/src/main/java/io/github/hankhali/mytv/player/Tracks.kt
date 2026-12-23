package io.github.hankhali.mytv.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import java.util.Locale

/** One audio or subtitle choice in the player's track menu. */
data class TrackOption(val label: String, val group: Tracks.Group, val trackIndex: Int, val selected: Boolean)

/** All playable tracks of one type (C.TRACK_TYPE_AUDIO or C.TRACK_TYPE_TEXT). */
fun buildTrackOptions(tracks: Tracks, type: Int): List<TrackOption> {
    val options = mutableListOf<TrackOption>()
    for (group in tracks.groups) {
        if (group.type != type) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            options += TrackOption(
                label = trackLabel(group.getTrackFormat(i), type, options.size + 1),
                group = group,
                trackIndex = i,
                selected = group.isTrackSelected(i),
            )
        }
    }
    return options
}

/** Picks a track, or turns the track type off when [option] is null (used for "Subtitles: Off"). */
@OptIn(UnstableApi::class)
fun Player.selectTrack(type: Int, option: TrackOption?) {
    val builder = trackSelectionParameters.buildUpon()
    if (option == null) {
        builder.clearOverridesOfType(type).setTrackTypeDisabled(type, true)
    } else {
        builder.setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(option.group.mediaTrackGroup, option.trackIndex))
    }
    trackSelectionParameters = builder.build()
}

private fun trackLabel(format: Format, type: Int, number: Int): String {
    val parts = mutableListOf<String>()
    format.label?.takeIf { it.isNotBlank() }?.let { parts += it }
    val code = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
    if (code != null) {
        val name = Locale.forLanguageTag(code).displayLanguage.takeIf { it.isNotBlank() } ?: code
        if (parts.none { it.equals(name, ignoreCase = true) }) parts += name
    }
    if (type == C.TRACK_TYPE_AUDIO) {
        when (format.channelCount) {
            1 -> parts += "Mono"
            2 -> parts += "Stereo"
            6 -> parts += "5.1"
            8 -> parts += "7.1"
        }
    }
    return if (parts.isEmpty()) "Track $number" else parts.joinToString(" · ")
}
