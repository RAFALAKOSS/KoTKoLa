package pl.kotkola

import android.app.Activity
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.math.max

class SettingsActivity : Activity() {

    private val pickCode = 11

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val scroll = ScrollView(this)
        scroll.addView(root)
        setContentView(scroll)

        root.addView(TextView(this).apply {
            text = "KoT KoLa"
            textSize = 26f
        })
        root.addView(TextView(this).apply {
            text = "Kola chodzi po Twoim ekranie jako animowana tapeta. " +
                "Ustaw ją przyciskiem poniżej (wybierz ekran główny i/lub blokady)."
            setPadding(0, pad / 2, 0, pad)
        })

        fun seek(label: String, key: String, min: Int, max: Int, def: Int) {
            val tv = TextView(this)
            tv.text = "$label: ${prefs.getInt(key, def)}"
            tv.setPadding(0, pad / 2, 0, 0)
            root.addView(tv)
            val sb = SeekBar(this)
            sb.max = max - min
            sb.progress = prefs.getInt(key, def) - min
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    prefs.edit().putInt(key, p + min).apply()
                    tv.text = "$label: ${p + min}"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
            root.addView(sb)
        }

        seek("Rozmiar Koli (% szerokości ekranu)", "size", 8, 45, 20)
        seek("Prędkość", "speed", 1, 10, 4)
        seek("Wysokość chodzenia (% od góry)", "ground", 40, 98, 86)

        fun button(label: String, onClick: () -> Unit) {
            root.addView(Button(this).apply {
                text = label
                setOnClickListener { onClick() }
            })
        }

        root.addView(TextView(this).apply {
            text = "Tło (tapeta jest animowana, więc tło trzeba wybrać tutaj):"
            setPadding(0, pad, 0, 0)
        })
        button("Wybierz zdjęcie na tło") {
            val i = Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
            startActivityForResult(Intent.createChooser(i, "Wybierz tło"), pickCode)
        }
        button("Przywróć domyślne tło") {
            File(filesDir, "bg.jpg").delete()
            prefs.edit().putInt("bgv", prefs.getInt("bgv", 0) + 1).apply()
            Toast.makeText(this, "Domyślne tło przywrócone", Toast.LENGTH_SHORT).show()
        }

        root.addView(TextView(this).apply { setPadding(0, pad, 0, 0) })
        button("Ustaw jako tapetę") {
            val i = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(this, KolaWallpaperService::class.java)
            )
            try {
                startActivity(i)
            } catch (e: Exception) {
                startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickCode || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            saveBackground(uri)
            val prefs = getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
            prefs.edit().putInt("bgv", prefs.getInt("bgv", 0) + 1).apply()
            Toast.makeText(this, "Tło zapisane", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Nie udało się wczytać zdjęcia", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveBackground(uri: Uri) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 2600) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: throw IllegalStateException("brak obrazu")

        val orientation = contentResolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg != 0f) {
            val m = Matrix().apply { postRotate(deg) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        File(filesDir, "bg.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }
}
