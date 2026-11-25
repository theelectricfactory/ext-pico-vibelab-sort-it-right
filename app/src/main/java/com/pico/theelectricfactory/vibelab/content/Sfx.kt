package com.pico.theelectricfactory.vibelab.content

import android.animation.ValueAnimator
import android.content.Context
import android.view.animation.AccelerateInterpolator
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.math.Vector3

/**
 * Every sound the game plays, by the file it loads from `app/src/main/assets/audio/` (`<name>.wav`,
 * `.flac`, `.ogg` or `.mp3`); to change one, drop in a file with the same name.
 *
 * [spatial] sounds belong to a thing in the room — an item, a bin, the pile — and are heard from
 * where it is; the rest (the interface, the clock, the results) are heard in the head.
 */
internal enum class Sound(val file: String, val spatial: Boolean = false) {
    Tap("ui_tap"),
    ChapterCard("chapter_card"),
    FactOpen("fact_open", spatial = true),
    ItemSpawn("item_spawn", spatial = true),
    ItemGrab("item_grab", spatial = true),
    BinCorrect("bin_correct", spatial = true),
    BinWrong("bin_wrong", spatial = true),
    ItemLost("item_lost", spatial = true),
    Streak("streak"),
    TimerTick("timer_tick"),
    Go("go"),
    LevelPass("level_pass"),
    LevelMissed("level_missed"),
    BinOpen("bin_open", spatial = true),
    BecomesReveal("becomes_reveal", spatial = true),
    BecomesEmpty("becomes_empty", spatial = true),

    /** Reuse it's magic: one note per bin, up the white keys, each from its own bin. */
    Gliss1("gliss_1", spatial = true),
    Gliss2("gliss_2", spatial = true),
    Gliss3("gliss_3", spatial = true),
    Gliss4("gliss_4", spatial = true),
    Gliss5("gliss_5", spatial = true),
    Gliss6("gliss_6", spatial = true),
    Gliss7("gliss_7", spatial = true),
    GlissEnd("gliss_end");

    companion object {
        val GLISS = listOf(Gliss1, Gliss2, Gliss3, Gliss4, Gliss5, Gliss6, Gliss7)
    }
}

/**
 * Plays the game's sounds.
 *
 * - Interface sounds go through a [SoundPool] (short, low-latency clips).
 * - Spatial sounds go through the SDK's spatial audio: one emitter entity per sound, carrying an
 *   [ObjectAudioComponent] (mono only), moved to where the sound happens and played there. One per
 *   sound keeps the number of audio players far under the SDK's limit of 40 per app. Until the
 *   emitters are attached ([attach]), spatial sounds fall back to the [SoundPool].
 * - The background music loops through a [MediaPlayer], heard in the head; [musicEnabled] turns
 *   it, and only it, off. [effectsEnabled] turns every other sound off, interface and spatial alike.
 *
 * A file that is missing is simply silent. Call [release] when the stage goes.
 */
internal class Sfx(private val context: Context) {
    var musicEnabled: Boolean = true
        set(value) {
            field = value
            if (value) startMusic() else stopMusic()
        }

    var effectsEnabled: Boolean = true

    private val pool =
        SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()

    private val loaded: Map<Sound, Int> =
        Sound.entries.mapNotNull { sound ->
            val path = find(sound.file) ?: return@mapNotNull null
            runCatching { context.assets.openFd(path).use { sound to pool.load(it, 1) } }
                .onFailure { Log.w(TAG, "could not load $path", it) }
                .getOrNull()
        }.toMap()

    /** The spatial emitters and their players, once [attach]ed to the scene. */
    private val emitters = mutableMapOf<Sound, Pair<Entity, AudioPlayerController>>()

    private var player: MediaPlayer? = null
    private var musicWanted = false

    init {
        val missing = Sound.entries.filter { it !in loaded }.map { it.file }
        if (missing.isNotEmpty()) Log.w(TAG, "missing, silent: $missing")
    }

    /** Creates the spatial emitters under [parent]. Main thread, once the scene exists. */
    fun attach(parent: Entity) {
        for (sound in Sound.entries.filter { it.spatial }) {
            val path = find(sound.file) ?: continue
            // The SDK wants an `asset://` URI here, not a bare asset path.
            val resource =
                runCatching { AudioResource.load(sound.file, "asset://$path", LoadType.FROM_ASSETS) }
                    .onFailure { Log.w(TAG, "spatial ${sound.file} not loaded: ${it.message}") }
                    .getOrNull() ?: continue
            val emitter = Entity().apply {
                setName("sfx_${sound.file}")
                // The component goes on before the audio is prepared, as the SDK requires.
                components.set(ObjectAudioComponent(volume = 1f))
            }
            parent.addChild(emitter)
            val player = runCatching { emitter.prepareAudio(resource) }.getOrNull()
            if (player == null || !player.valid) {
                Log.w(TAG, "spatial ${sound.file}: no player")
                continue
            }
            emitters[sound] = emitter to player
        }
    }

    /** Plays [sound]; spatial ones from [at] in the room, when given. */
    fun play(sound: Sound, volume: Float = 1f, at: Vector3? = null) {
        if (!effectsEnabled) return
        val emitter = if (sound.spatial && at != null) emitters[sound] else null
        if (emitter != null) {
            val (entity, player) = emitter
            entity.place(at!!)
            // From the top every time, even if the last one is still ringing.
            runCatching {
                player.stop()
                player.play()
            }.onFailure { Log.w(TAG, "spatial ${sound.file} failed", it) }
            return
        }
        loaded[sound]?.let { pool.play(it, volume, volume, 1, 0, 1f) }
    }

    /** Starts the background loop, if it is wanted and on. */
    fun music() {
        musicWanted = true
        if (musicEnabled) startMusic()
    }

    private var hurrying = false

    /**
     * The last ten seconds of a timed level: the music speeds up and climbs a little, so the clock
     * is heard and not only seen. Off again as the round ends.
     */
    fun hurry(on: Boolean) {
        if (on == hurrying) return
        hurrying = on
        applyTempo()
    }

    /** Only on a playing player: on a paused one, setting the speed would start it. */
    private fun applyTempo() {
        val p = player?.takeIf { it.isPlaying } ?: return
        runCatching {
            p.playbackParams = p.playbackParams.setSpeed(if (hurrying) HURRY_SPEED else 1f).setPitch(if (hurrying) HURRY_PITCH else 1f)
        }.onFailure { Log.w(TAG, "could not change the music's tempo", it) }
    }

    /** The app is in the background: no music, even if it finishes preparing meanwhile. */
    private var paused = false

    /** Whether the player has finished preparing (it is prepared off the main thread). */
    private var prepared = false

    fun pause() {
        paused = true
        player?.takeIf { it.isPlaying }?.pause()
    }

    fun resume() {
        paused = false
        if (musicEnabled && musicWanted) startMusic()
    }

    fun release() {
        stopMusic()
        pool.release()
    }

    /**
     * Plays the loop: resumes the player if there is one, or makes one. The file is prepared off the
     * main thread, so the first seconds of the app (the title's intro) never wait on it.
     */
    private fun startMusic() {
        if (!musicWanted || paused) return
        player?.let { p ->
            if (prepared && !p.isPlaying) {
                fadeIn(p)
                applyTempo()
            }
            return
        }
        val path = find(MUSIC) ?: return
        prepared = false
        player =
            runCatching {
                context.assets.openFd(path).use { fd ->
                    MediaPlayer().apply {
                        setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                        isLooping = true
                        setVolume(MUSIC_VOLUME, MUSIC_VOLUME)
                        setOnPreparedListener { mp ->
                            if (player !== mp) return@setOnPreparedListener
                            prepared = true
                            if (musicWanted && musicEnabled && !paused) {
                                fadeIn(mp)
                                applyTempo()
                            }
                        }
                        prepareAsync()
                    }
                }
            }.onFailure { Log.w(TAG, "could not play $path", it) }.getOrNull()
    }

    private var fade: ValueAnimator? = null

    /**
     * Starts [p] from silence and brings it up to [MUSIC_VOLUME] over [MUSIC_FADE_MS], so the music
     * arrives (at launch, on resume, when switched on) instead of cutting in.
     */
    private fun fadeIn(p: MediaPlayer) {
        fade?.cancel()
        runCatching { p.setVolume(0f, 0f) }
        p.start()
        fade =
            ValueAnimator.ofFloat(0f, MUSIC_VOLUME).apply {
                duration = MUSIC_FADE_MS
                // Volume is perceived logarithmically: a squared ramp sounds even rather than sudden.
                interpolator = AccelerateInterpolator()
                addUpdateListener { a ->
                    val v = a.animatedValue as Float
                    if (player === p) runCatching { p.setVolume(v, v) }
                }
                start()
            }
    }

    private fun stopMusic() {
        fade?.cancel()
        fade = null
        player?.release()
        player = null
        prepared = false
    }

    private fun find(name: String): String? {
        val files = runCatching { context.assets.list(DIR)?.toSet() }.getOrNull() ?: return null
        // FLAC for the music: lossless and gapless when MediaPlayer loops it (MP3 leaves a gap).
        return listOf("$name.wav", "$name.flac", "$name.ogg", "$name.mp3").firstOrNull { it in files }?.let { "$DIR/$it" }
    }

    private companion object {
        const val TAG = "Sfx"
        const val DIR = "audio"
        const val MUSIC = "music_loop"
        /** Keeps the music loop behind the effects. */
        const val MUSIC_VOLUME = 0.22f
        const val MUSIC_FADE_MS = 1800L
        const val HURRY_SPEED = 1.18f
        const val HURRY_PITCH = 1.08f
    }
}
