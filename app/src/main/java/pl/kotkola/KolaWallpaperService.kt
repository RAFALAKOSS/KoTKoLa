package pl.kotkola

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.MotionEvent
import android.view.SurfaceHolder
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

object Prefs {
    const val NAME = "kola"
}

/** Animowana tapeta: Kola chodzi, siada, lezy i spi. Dziala na ekranie glownym i (zalezy od telefonu) na blokadzie. */
class KolaWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = KolaEngine()

    inner class KolaEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val prefs: SharedPreferences = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> loadPrefs() }

        private val side = BitmapFactory.decodeResource(resources, R.drawable.kola_side)
        private val front = BitmapFactory.decodeResource(resources, R.drawable.kola_front)
        private val lie = BitmapFactory.decodeResource(resources, R.drawable.kola_lie)
        private val sleepBmp = BitmapFactory.decodeResource(resources, R.drawable.kola_sleep)

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val textFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFE9A8.toInt(); typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        private val textStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 7f
            typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }

        private var w = 0
        private var h = 0
        private var visible = false
        private var last = 0L

        // ustawienia
        private var sizePct = 20
        private var speed = 4
        private var groundPct = 86
        private var bgVersion = -1
        private var bgRaw: Bitmap? = null
        private var bgScaled: Bitmap? = null
        private var gradient: Paint? = null

        // Kola
        private var x = 0f
        private var dir = 1
        private var state = "walk"
        private var timer = 5f
        private var phase = 0f
        private var lift = 0f
        private var hopT = -1f
        private var zz = 0f
        private var pose = "side"
        private var face = 1
        private var angle = 0f
        private var bubble = ""
        private var bubbleUntil = 0L
        private val rect = RectF()

        // miauknięcia Koli (res/raw), losowane przy dotknięciu
        private val sounds = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            ).build()
        private val meows = listOf(R.raw.kola_miau_1, R.raw.kola_miau_2, R.raw.kola_miau_3, R.raw.kola_miau_4)
            .map { sounds.load(this@KolaWallpaperService, it, 1) }
        private var lastMeow = -1

        private fun meow() {
            var i = Random.nextInt(meows.size)
            if (meows.size > 1 && i == lastMeow) i = (i + 1 + Random.nextInt(meows.size - 1)) % meows.size
            lastMeow = i
            val rate = 0.94f + Random.nextFloat() * 0.12f
            sounds.play(meows[i], 1f, 1f, 1, 0, rate)
        }

        private val frame = object : Runnable {
            override fun run() {
                if (!visible) return
                step()
                draw()
                handler.postDelayed(this, 33)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(true)
            prefs.registerOnSharedPreferenceChangeListener(listener)
        }

        override fun onDestroy() {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            handler.removeCallbacks(frame)
            sounds.release()
            super.onDestroy()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            w = width
            h = height
            if (x == 0f) x = w / 2f
            gradient = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF2B2F4A.toInt(), 0xFF0F1220.toInt(), Shader.TileMode.CLAMP)
            }
            loadPrefs()
            scaleBg()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onVisibilityChanged(v: Boolean) {
            visible = v
            handler.removeCallbacks(frame)
            if (v) {
                loadPrefs()
                last = SystemClock.uptimeMillis()
                handler.post(frame)
            }
        }

        override fun onTouchEvent(e: MotionEvent) {
            if (e.action == MotionEvent.ACTION_DOWN) {
                val r = RectF(rect)
                r.inset(-h * 0.03f, -h * 0.03f)
                if (r.contains(e.x, e.y)) {
                    if (state == "sleep") {
                        say("Mrrr?")
                        meow()
                        go("sit", 3f, 6f)
                    } else {
                        say(listOf("Miau!", "Mrrr", "Mrau?", "Pogłaszcz mnie").random())
                        meow()
                        hopT = 0f
                    }
                }
            }
            super.onTouchEvent(e)
        }

        // ---------------------------------------------------------------- ustawienia i tlo
        private fun loadPrefs() {
            sizePct = prefs.getInt("size", 20)
            speed = prefs.getInt("speed", 4)
            groundPct = prefs.getInt("ground", 86)
            val v = prefs.getInt("bgv", 0)
            if (v != bgVersion) {
                bgVersion = v
                val f = File(filesDir, "bg.jpg")
                bgRaw = if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
                scaleBg()
            }
        }

        private fun scaleBg() {
            val raw = bgRaw
            if (raw == null || w == 0 || h == 0) {
                bgScaled = null
                return
            }
            val s = max(w / raw.width.toFloat(), h / raw.height.toFloat())
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val m = Matrix()
            m.postScale(s, s)
            m.postTranslate((w - raw.width * s) / 2f, (h - raw.height * s) / 2f)
            c.drawBitmap(raw, m, paint)
            bgScaled = out
        }

        // ---------------------------------------------------------------- zachowanie
        private fun say(t: String, seconds: Float = 2f) {
            bubble = t
            bubbleUntil = SystemClock.uptimeMillis() + (seconds * 1000).toLong()
        }

        private fun go(s: String, lo: Float, hi: Float) {
            state = s
            timer = lo + Random.nextFloat() * (hi - lo)
            angle = 0f
            lift = 0f
        }

        private fun baseH(): Float = w * sizePct / 100f

        private fun step() {
            val now = SystemClock.uptimeMillis()
            val dt = ((now - last) / 1000f).coerceIn(0f, 0.1f)
            last = now
            if (w == 0) return
            if (bubbleUntil != 0L && now > bubbleUntil) {
                bubble = ""
                bubbleUntil = 0L
            }
            val bh = baseH()

            if (hopT >= 0f) {
                hopT += dt / 0.55f
                val k = hopT.coerceAtMost(1f)
                lift = 4f * k * (1f - k) * bh * 0.45f
                if (hopT >= 1f) {
                    hopT = -1f
                    lift = 0f
                }
            }

            timer -= dt
            val margin = bh * 0.7f
            when (state) {
                "walk" -> {
                    x += dir * w * 0.032f * speed * dt
                    if (x < margin) dir = 1
                    if (x > w - margin) dir = -1
                    phase += dt * (4f + speed * 1.3f)
                    pose = "side"; face = dir
                    angle = (sin(phase) * 3f)
                    if (hopT < 0f) lift = abs(sin(phase)) * bh * 0.03f
                    if (timer <= 0f) {
                        val n = listOf("sit", "sit", "look", "lie", "groom", "groom", "sleep").random()
                        if (n == "sleep") go(n, 12f, 28f) else go(n, 3f, 9f)
                    }
                }
                "sit" -> {
                    pose = "side"; face = dir
                    if (timer <= 0f) { go("walk", 5f, 14f); dir = if (Random.nextBoolean()) 1 else -1; if (Random.nextFloat() < 0.4f) hopT = 0f }
                }
                "look" -> { pose = "front"; if (timer <= 0f) go("walk", 5f, 14f) }
                "groom" -> {
                    phase += dt * 6f
                    pose = "side"; face = dir
                    angle = sin(phase) * 2f
                    if (timer <= 0f) go("walk", 5f, 14f)
                }
                "lie" -> { pose = "lie"; face = dir; if (timer <= 0f) go("walk", 5f, 14f) }
                "sleep" -> {
                    pose = "sleep"
                    zz += dt
                    bubble = "z".repeat(1 + (zz * 1.2f).toInt() % 3) + "Z"
                    bubbleUntil = 0L
                    if (timer <= 0f) { bubble = ""; go("sit", 2f, 4f) }
                }
                else -> go("walk", 5f, 10f)
            }
        }

        // ---------------------------------------------------------------- rysowanie
        private fun draw() {
            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = holder.lockCanvas()
                if (c != null) render(c)
            } catch (_: Exception) {
            } finally {
                if (c != null) {
                    try { holder.unlockCanvasAndPost(c) } catch (_: Exception) {}
                }
            }
        }

        private fun render(c: Canvas) {
            val bg = bgScaled
            if (bg != null) c.drawBitmap(bg, 0f, 0f, null)
            else c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), gradient ?: paint)

            val ground = h * groundPct / 100f
            val bh = baseH()
            val bmp: Bitmap
            val native: Int
            val hf: Float
            when (pose) {
                "front" -> { bmp = front; native = 0; hf = 0.80f }
                "lie" -> { bmp = lie; native = -1; hf = 0.82f }
                "sleep" -> { bmp = sleepBmp; native = 0; hf = 0.85f }
                else -> { bmp = side; native = 1; hf = 1.0f }
            }
            val hgt = bh * hf
            val wd = bmp.width * hgt / bmp.height
            rect.set(x - wd / 2f, ground - lift - hgt, x + wd / 2f, ground - lift)

            c.save()
            c.rotate(angle, x, ground)
            if (native != 0 && face != 0 && face != native) c.scale(-1f, 1f, x, ground)
            c.drawBitmap(bmp, null, rect, paint)
            c.restore()

            if (bubble.isNotEmpty()) {
                val size = bh * 0.2f
                textFill.textSize = size
                textStroke.textSize = size
                textStroke.strokeWidth = size * 0.12f
                c.drawText(bubble, x, rect.top - size * 0.4f, textStroke)
                c.drawText(bubble, x, rect.top - size * 0.4f, textFill)
            }
        }
    }
}
