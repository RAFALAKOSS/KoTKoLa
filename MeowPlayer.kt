package pl.kotkola

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlin.random.Random

/**
 * Odtwarza losowe miauknięcie Koli (res/raw/kola_miau_1..4).
 *
 * Poprzednia wersja używała SoundPool z USAGE_GAME + CONTENT_TYPE_SONIFICATION.
 * Na części telefonów taki strumień jest wyciszany razem z dźwiękami systemowymi /
 * powiadomieniami, a SoundPool dodatkowo milczy, gdy play() wywoła się przed
 * zakończeniem asynchronicznego load(). MediaPlayer gra od razu, na głośności
 * multimediów (USAGE_MEDIA), i sam zwalnia zasoby po zakończeniu odtwarzania.
 */
object MeowPlayer {
    private val meows = intArrayOf(
        R.raw.kola_miau_1, R.raw.kola_miau_2, R.raw.kola_miau_3, R.raw.kola_miau_4
    )
    private var last = -1
    private var player: MediaPlayer? = null

    @Synchronized
    fun meow(context: Context) {
        var i = Random.nextInt(meows.size)
        if (meows.size > 1 && i == last) {
            i = (i + 1 + Random.nextInt(meows.size - 1)) % meows.size
        }
        last = i
        try {
            player?.release()
            player = MediaPlayer.create(
                context.applicationContext,
                meows[i],
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
                0
            )?.apply {
                setOnCompletionListener { mp ->
                    mp.release()
                    synchronized(MeowPlayer) { if (player === mp) player = null }
                }
                setOnErrorListener { mp, _, _ ->
                    mp.release()
                    synchronized(MeowPlayer) { if (player === mp) player = null }
                    true
                }
                start()
            }
        } catch (_: Exception) {
            // brak dźwięku nie może wywalić tapety
            try { player?.release() } catch (_: Exception) {}
            player = null
        }
    }

    @Synchronized
    fun release() {
        try { player?.release() } catch (_: Exception) {}
        player = null
    }
}
