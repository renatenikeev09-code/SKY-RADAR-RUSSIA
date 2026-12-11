package com.example.soundmeter

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.log10

class MainActivity : Activity() {
    private val bg = Color.rgb(9, 13, 11)
    private val panel = Color.rgb(19, 26, 22)
    private val green = Color.rgb(183, 255, 90)
    private val muted = Color.rgb(139, 154, 143)
    private val handler = Handler(Looper.getMainLooper())
    private var recorder: MediaRecorder? = null
    private var running = false
    private var currentDb = 0.0
    private var peakDb = 0.0
    private var startedAt = 0L
    private val samples = ArrayList<Float>()
    private lateinit var valueText: TextView
    private lateinit var captionText: TextView
    private lateinit var peakText: TextView
    private lateinit var durationText: TextView
    private lateinit var meter: MeterView
    private lateinit var startButton: Button
    private lateinit var historyText: TextView

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val amp = try { recorder?.maxAmplitude ?: 0 } catch (_: Exception) { 0 }
            val normalized = max(0.0001, amp.toDouble() / 32767.0)
            val dbfs = 20.0 * log10(normalized)
            val estimate = (35.0 + (dbfs + 60.0) * 0.78).coerceIn(25.0, 115.0)
            currentDb = currentDb * 0.55 + estimate * 0.45
            peakDb = max(peakDb, currentDb)
            samples.add(currentDb.toFloat())
            if (samples.size > 48) samples.removeAt(0)
            valueText.text = String.format(Locale.US, "%.1f", currentDb)
            captionText.text = caption(currentDb)
            peakText.text = String.format(Locale.US, "ПИК СЕССИИ\n%.1f dB", peakDb)
            durationText.text = "ВРЕМЯ\n${elapsed()}"
            meter.level = currentDb.toFloat()
            meter.samples = samples.toList()
            meter.invalidate()
            handler.postDelayed(this, 160)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        buildUi()
        refreshHistory()
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(bg)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(20))
            setBackgroundColor(bg)
        }
        scroll.addView(root)
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = TextView(this).apply {
            text = "SOUND\nMETER"; setTextColor(Color.WHITE); textSize = 17f
            letterSpacing = .12f; typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val live = TextView(this).apply {
            text = "● LIVE AUDIO"; setTextColor(green); textSize = 11f; letterSpacing = .08f
            gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(28, 43, 26))
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(live)
        root.addView(header)
        root.addView(TextView(this).apply {
            text = "Насколько тут шумно?"; setTextColor(Color.WHITE); textSize = 24f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(24), 0, dp(3))
        })
        root.addView(TextView(this).apply {
            text = "Измеряем окружающий звук в реальном времени"
            setTextColor(muted); textSize = 13f
        })

        val meterCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(14), dp(14), dp(14), dp(10)); setBackgroundColor(panel)
        }
        meter = MeterView(this)
        meterCard.addView(meter, LinearLayout.LayoutParams(-1, dp(220)))
        valueText = TextView(this).apply {
            text = "--.-"; setTextColor(Color.WHITE); textSize = 48f
            includeFontPadding = false
            minHeight = dp(68)
            setPadding(0, dp(5), 0, dp(8))
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        meterCard.addView(valueText)
        meterCard.addView(TextView(this).apply {
            text = "ДЕЦИБЕЛЫ · dB (ОЦЕНКА)"; setTextColor(muted); textSize = 10f
            letterSpacing = .14f; gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(10))
        })
        captionText = TextView(this).apply {
            text = "Нажми «Старт», чтобы начать"; setTextColor(green); textSize = 16f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        meterCard.addView(captionText)
        root.addView(meterCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(14), 0, dp(14))
        }
        peakText = statBlock("ПИК СЕССИИ", "--.- dB")
        durationText = statBlock("ВРЕМЯ", "00:00")
        stats.addView(peakText, LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(durationText, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(stats)

        startButton = Button(this).apply {
            text = "НАЧАТЬ ИЗМЕРЕНИЕ"; isAllCaps = false; textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD; setTextColor(bg)
            backgroundTintList = android.content.res.ColorStateList.valueOf(green)
            minHeight = dp(54)
            setOnClickListener { if (running) stopMeasure() else startMeasure() }
        }
        root.addView(startButton, LinearLayout.LayoutParams(-1, dp(56)))
        root.addView(TextView(this).apply {
            text = "ПОСЛЕДНИЕ ИЗМЕРЕНИЯ"; setTextColor(muted); textSize = 10f
            letterSpacing = .12f; setPadding(0, dp(15), 0, dp(5))
        })
        historyText = TextView(this).apply {
            setTextColor(Color.LTGRAY); textSize = 12f; text = "Пока пусто"; maxLines = 2
        }
        root.addView(historyText)
        root.addView(TextView(this).apply {
            text = "Показания приблизительные и зависят от микрофона телефона. Это не профессиональный шумомер."
            setTextColor(Color.rgb(103, 116, 106)); textSize = 10f
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0)
        })
        setContentView(scroll)
    }

    private fun statBlock(label: String, initial: String): TextView = TextView(this).apply {
        text = "$label\n$initial"; setTextColor(Color.WHITE); textSize = 14f
        typeface = android.graphics.Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        setPadding(dp(8), dp(10), dp(8), dp(10)); setBackgroundColor(panel)
    }

    private fun startMeasure() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 71); return
        }
        try {
            recorder = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this)
                else @Suppress("DEPRECATION") MediaRecorder()
            recorder?.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                setOutputFile("${cacheDir.absolutePath}/sound_meter_tmp.3gp")
                prepare(); start()
            }
            running = true; peakDb = 0.0; currentDb = 0.0
            samples.clear(); startedAt = System.currentTimeMillis()
            startButton.text = "ОСТАНОВИТЬ"
            handler.post(tick)
        } catch (_: Exception) {
            releaseRecorder()
            Toast.makeText(this, "Не удалось запустить микрофон", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopMeasure() {
        if (!running) return
        running = false; handler.removeCallbacks(tick); releaseRecorder()
        startButton.text = "НАЧАТЬ ИЗМЕРЕНИЕ"
        val prefs = getSharedPreferences("history", Context.MODE_PRIVATE)
        val old = prefs.getString("items", "") ?: ""
        val stamp = SimpleDateFormat("dd.MM HH:mm", Locale("ru")).format(Date())
        val line = "$stamp · ${String.format(Locale.US, "%.1f", peakDb)} dB"
        prefs.edit().putString("items", (listOf(line) + old.split("\n").filter { it.isNotBlank() }).take(3).joinToString("\n")).apply()
        refreshHistory()
        captionText.text = "Замер завершён. Ты пережил этот шум."
    }

    private fun releaseRecorder() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
    }
    private fun refreshHistory() {
        historyText.text = getSharedPreferences("history", Context.MODE_PRIVATE).getString("items", "Пока пусто")
    }
    private fun elapsed(): String {
        val s = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }
    private fun caption(db: Double): String = when {
        db < 30 -> "🤫 Тише мышки"
        db < 40 -> "🐈 Котик крадётся"
        db < 50 -> "🗣️ Спокойный разговор"
        db < 60 -> "📢 Уже заметно громко"
        db < 70 -> "🛵 Мопед прогревается"
        db < 80 -> "🏍️ Мотоцикл завёлся"
        db < 90 -> "🚀 Турбина пошла!"
        db < 100 -> "💥 Тут уже шумновато!"
        db < 110 -> "🧨 СОСЕДИ ВСЁ СЛЫШАТ"
        else -> "🔊 УШИ, ВЫ ДЕРЖИТЕСЬ?"
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 71 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startMeasure()
        else Toast.makeText(this, "Без доступа к микрофону измерение не работает", Toast.LENGTH_SHORT).show()
    }
    override fun onDestroy() {
        running = false; handler.removeCallbacks(tick); releaseRecorder(); super.onDestroy()
    }
}

private class MeterView(context: Context) : View(context) {
    var level = 0f
    var samples: List<Float> = emptyList()
    private val track = Paint(3).apply {
        style = Paint.Style.STROKE; strokeWidth = 17f; strokeCap = Paint.Cap.ROUND
        color = Color.rgb(42, 53, 44)
    }
    private val arc = Paint(3).apply {
        style = Paint.Style.STROKE; strokeWidth = 17f; strokeCap = Paint.Cap.ROUND
    }
    private val label = Paint(3).apply {
        color = Color.rgb(139, 154, 143); textSize = 30f; textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val graph = Paint(3).apply {
        color = Color.rgb(183, 255, 90); style = Paint.Style.STROKE
        strokeWidth = 4f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val cx = width / 2f; val cy = height * .48f
        val r = min(width * .32f, height * .38f)
        c.drawArc(RectF(cx-r, cy-r, cx+r, cy+r), 135f, 270f, false, track)
        val fraction = ((level - 25f) / 90f).coerceIn(0f, 1f)
        arc.color = when {
            fraction < .45f -> Color.rgb(183, 255, 90)
            fraction < .72f -> Color.rgb(255, 195, 74)
            else -> Color.rgb(255, 91, 91)
        }
        c.drawArc(RectF(cx-r, cy-r, cx+r, cy+r), 135f, 270f * fraction, false, arc)
        c.drawText("LIVE LEVEL", cx, cy + r + 42f, label)
        val top = height - 12f; val left = 20f; val right = width - 20f; val h = 45f
        if (samples.size > 1) {
            val path = android.graphics.Path()
            samples.forEachIndexed { i, v ->
                val x = left + (right-left) * i / (samples.size-1).toFloat()
                val y = top - ((v-25f)/90f).coerceIn(0f, 1f) * h
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            c.drawPath(path, graph)
        }
    }
}
