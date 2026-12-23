package io.github.hankhali.mytv.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import io.github.hankhali.mytv.data.prefs.PlayerSettings
import okhttp3.OkHttpClient

object PlayerFactory {

    /**
     * [headers] is asked for the request headers (User-Agent included) every time the player
     * opens a connection, so each channel can send what its server needs.
     */
    @OptIn(UnstableApi::class)
    fun create(context: Context, client: OkHttpClient, headers: () -> Map<String, String>, settings: PlayerSettings): ExoPlayer {
        // OkHttp follows http -> https redirects, which many providers use for their stream servers.
        // No User-Agent is set here: it comes from [headers], so it is never sent twice.
        val dataSources = ResolvingDataSource.Factory(OkHttpDataSource.Factory(client)) { spec ->
            spec.withAdditionalHeaders(headers())
        }

        // Live MPEG-TS from IPTV providers often lacks the markers ExoPlayer expects by default.
        val extractors = DefaultExtractorsFactory().setTsExtractorFlags(
            DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS,
        )

        val buffer = settings.buffer
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(buffer.minMs, buffer.maxMs, buffer.playMs, buffer.rebufferMs)
            .build()

        // Falls back to another decoder when the first one fails, which helps on cheap boxes.
        val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)

        val player = ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSources, extractors))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .build()

        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().apply {
            settings.audioLanguage?.let { setPreferredAudioLanguage(it) }
            settings.subtitleLanguage?.let { setPreferredTextLanguage(it) }
            // Subtitles start off; the person turns them on from the Subtitles button.
            setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        }.build()
        return player
    }
}
