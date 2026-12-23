package inc.`fun`.joyride

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.widget.TextView

/** Listens for "Neyra" only while the phone is unlocked and the switch is on. */
class NeyraWake(private val s: AccessibilityService) : RecognitionListener {
    private val main = Handler(Looper.getMainLooper())
    private var ear: SpeechRecognizer? = null
    private val listen = Runnable { begin() }
    private val name = Regex("(neyra|naira|nayra|নেয়রা|নায়রা|নাইরা|নেইরা)", RegexOption.IGNORE_CASE)

    fun start() = again(1000)
    fun stop() { main.removeCallbacks(listen); ear?.destroy(); ear = null }
    private fun again(ms: Long) { main.removeCallbacks(listen); main.postDelayed(listen, ms) }

    private fun begin() {
        val on = s.getSharedPreferences("neyra", 0).getBoolean("wake", false)
        if (!on || !s.getSystemService(PowerManager::class.java)!!.isInteractive ||
            s.getSystemService(KeyguardManager::class.java)!!.isKeyguardLocked ||
            s.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
            ear?.destroy(); ear = null
            return again(3000)
        }
        if (!SpeechRecognizer.isRecognitionAvailable(s)) return again(30000)
        val e = ear ?: SpeechRecognizer.createSpeechRecognizer(s).also { it.setRecognitionListener(this); ear = it }
        e.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD"))
    }

    override fun onResults(results: Bundle) {
        val said = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
        // Only speech that starts with her name is meant for her.
        val hit = name.find(said)?.takeIf { it.range.first == 0 }
        if (hit != null && !said.contains("বলছি")) {
            NeyraActivity.pending = said.substring(hit.range.last + 1).trim()
            s.startActivity(Intent(s, NeyraActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        again(500)
    }
    override fun onError(error: Int) { ear?.destroy(); ear = null; again(1500) }
    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}
}

/** A pointer or caption drawn over other apps. It never takes touches. */
object NeyraPointer {
    fun show(s: AccessibilityService, message: String, x: Int? = null, y: Int? = null) {
        Handler(Looper.getMainLooper()).post {
            val view = TextView(s).apply {
                text = message; textSize = if (x == null) 16f else 30f
                setTextColor(Color.WHITE); setPadding(24, 12, 24, 12)
                if (x == null) setBackgroundColor(0xDD101014.toInt())
            }
            val place = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT)
            if (x == null) { place.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; place.y = 200 }
            else { place.gravity = Gravity.TOP or Gravity.START; place.x = x; place.y = y ?: 0 }
            val windows = s.getSystemService(WindowManager::class.java)!!
            windows.addView(view, place)
            view.postDelayed({ if (view.isAttachedToWindow) windows.removeView(view) }, if (x == null) 5000L else 900L)
        }
    }
}
