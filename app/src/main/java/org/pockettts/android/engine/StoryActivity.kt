package org.pockettts.android.engine

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.*
import java.io.File
import java.util.concurrent.Executors
import java.util.UUID

/** Book library and cast, backed by the bundled Pocket TTS service. */
class StoryActivity : Activity() {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("storycast", MODE_PRIVATE) }
    private var passages = emptyList<Passage>()
    private var bookId = ""
    private var position = 0
    private var playing = false
    private var request: String? = null
    private var ready = false
    private var dead = false
    private var tts: TextToSpeech? = null
    private val library get() = File(filesDir, "books").apply { mkdirs() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        tts = TextToSpeech(this, { result -> main.post {
            if (!dead) { ready = result == TextToSpeech.SUCCESS; render() }
        } }, packageName)
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) { main.post {
                if (!dead && playing && id == request) {
                    position++; savePosition(); render(); speakNext()
                }
            } }
            @Deprecated("Android callback")
            override fun onError(id: String?) { main.post {
                if (!dead && id == request) { pause(); status.text = "Speech failed. Check the installed model and voice in Voice studio." }
            } }
        })
        render()
        val last = prefs.getString("lastBook", null)
        if (last != null && File(library, last).isFile) load(File(library, last))
    }

    private fun button(label: String, action: () -> Unit) {
        content.addView(Button(this).apply { text = label; setOnClickListener { action() } })
    }
    private fun label(value: String, size: Float = 16f) {
        content.addView(TextView(this).apply { text = value; textSize = size; setPadding(0, 14, 0, 8) })
    }
    private fun render() {
        if (dead) return
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        val scroll = ScrollView(this).apply { addView(content) }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); insets
        }
        setContentView(scroll)
        label("StoryCast", 32f)
        label("Your books. Your cast. Offline.")
        button("Import EPUB or TXT") {
            pause()
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/epub+zip", "text/plain"))
            }, 100)
        }
        button("Voice studio · models and voice cloning") { pause(); startActivity(Intent(this, MainActivity::class.java)) }
        label("Import a Pocket TTS model ZIP in Voice studio, then import WAV recordings to clone voices. After setup, books and synthesis work entirely offline. No account or usage quota.")
        label("Library", 23f)
        library.listFiles().orEmpty().filter { it.extension == "txt" }.sortedBy { it.name }.forEach { file ->
            button(prefs.getString("title.${file.name}", file.name) ?: file.name) { load(file) }
        }
        if (passages.isNotEmpty()) {
            label(prefs.getString("title.$bookId", "Book") ?: "Book", 23f)
            label("Cast · tap to assign a voice", 20f)
            (listOf("Narrator") + passages.map { it.speaker }).distinct().forEach { speaker ->
                val selection = prefs.getString("voice.$bookId.$speaker", null)
                button("$speaker · ${selection?.substringAfter("::") ?: "default voice"}") { chooseVoice(speaker) }
            }
            label("Attribution uses English speech tags and straight/curly double quotes. Ambiguous speakers are labelled Dialogue. Tap a passage below to correct its speaker.")
            button(if (playing) "Pause" else "Play / resume") { if (playing) { pause(); render() } else { playing = true; render(); speakNext() } }
            button("Restart book") { pause(); position = 0; savePosition(); render() }
            val seek = SeekBar(this).apply {
                max = (passages.size - 1).coerceAtLeast(0); progress = position.coerceAtMost(max)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar?, value: Int, user: Boolean) { if (user) { pause(); position = value; savePosition() } }
                    override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar?) { render() }
                })
            }
            content.addView(seek)
            passages.drop(position).take(8).forEachIndexed { offset, passage ->
                button("${passage.speaker}: ${passage.text.take(180)}") { editSpeaker(position + offset) }
            }
        }
        status = TextView(this).apply { text = "${if (ready) "Pocket TTS ready" else "Starting Pocket TTS"} · ${position.coerceAtMost(passages.size)} / ${passages.size}" }
        content.addView(status)
    }

    private fun chooseVoice(speaker: String) {
        val voices = ModelPackRepository.list(this).flatMap { pack -> pack.voices.map { pack to it } }
        if (voices.isEmpty()) { status.text = "Import a model and WAV voice in Voice studio first."; return }
        AlertDialog.Builder(this).setTitle("Voice for $speaker")
            .setItems(voices.map { "${it.first.displayName} · ${it.second.displayName}" }.toTypedArray()) { _, index ->
                pause()
                val (pack, voice) = voices[index]
                prefs.edit().putString("voice.$bookId.$speaker", ModelPackRepository.voiceName(pack, voice)).apply()
                render()
            }.setNegativeButton("Cancel", null).show()
    }
    private fun editSpeaker(index: Int) {
        val input = EditText(this).apply { setText(passages[index].speaker); hint = "Character name or Narrator" }
        AlertDialog.Builder(this).setTitle("Correct speaker").setView(input).setPositiveButton("Save") { _, _ ->
            val name = input.text.toString().trim().take(80)
            if (name.isNotEmpty()) {
                pause(); prefs.edit().putString("speaker.$bookId.$index", name).apply()
                passages = passages.toMutableList().apply { set(index, get(index).copy(speaker = name)) }; render()
            }
        }.setNegativeButton("Cancel", null).show()
    }
    private fun load(file: File) {
        pause(); status.text = "Opening book…"
        worker.execute { runCatching { DialogueDetector.detect(file.readText()) }.fold({ detected -> main.post {
            if (!dead) {
                bookId = file.name
                passages = detected.mapIndexed { i, p -> p.copy(speaker = prefs.getString("speaker.$bookId.$i", p.speaker) ?: p.speaker) }
                position = prefs.getInt("position.$bookId", 0).coerceIn(0, passages.size)
                prefs.edit().putString("lastBook", bookId).apply(); render()
            }
        } }, { e -> main.post { if (!dead) status.text = e.message } }) }
    }
    @Deprecated("Activity result API")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        val uri = data?.data ?: return
        if (code != 100 || result != RESULT_OK) return
        status.text = "Importing book…"
        worker.execute { runCatching {
            val title = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else "Book"
            } ?: "Book"
            val text = requireNotNull(contentResolver.openInputStream(uri)).use {
                if (title.endsWith(".epub", true) || contentResolver.getType(uri) == "application/epub+zip") BookParser.epub(it) else BookParser.txt(it)
            }
            require(text.isNotBlank()) { "Book has no text" }
            val file = File(library, "${UUID.randomUUID()}.txt")
            file.writeText(text)
            prefs.edit().putString("title.${file.name}", title).apply()
            file
        }.fold({ file -> main.post { if (!dead) load(file) } }, { e -> main.post { if (!dead) status.text = "Import failed: ${e.message}" } }) }
    }
    private fun speakNext() {
        if (!playing || dead) return
        if (!ready) { playing = false; status.text = "Pocket TTS is still starting"; return }
        if (position >= passages.size) { pause(); render(); status.text = "Book finished"; return }
        val passage = passages[position]
        val configured = prefs.getString("voice.$bookId.${passage.speaker}", null)
            ?: prefs.getString("voice.$bookId.Narrator", null)
        val resolved = ModelPackRepository.resolveVoice(this, configured)
        if (resolved == null || (configured != null && ModelPackRepository.findVoiceByName(this, configured) == null)) {
            pause(); status.text = "Voice missing. Import a model and assign voices in the cast."; return
        }
        val name = ModelPackRepository.voiceName(resolved.first, resolved.second)
        val voice = tts?.voices?.firstOrNull { it.name == name }
        if (voice == null || tts?.setVoice(voice) != TextToSpeech.SUCCESS) {
            pause(); status.text = "Voice unavailable. Reopen StoryCast after importing voices."; return
        }
        request = UUID.randomUUID().toString()
        status.text = "${passage.speaker} · ${position + 1}/${passages.size}"
        if (tts?.speak(passage.text, TextToSpeech.QUEUE_FLUSH, Bundle(), request) != TextToSpeech.SUCCESS) {
            pause(); status.text = "Could not start speech"
        }
    }
    private fun savePosition() { if (bookId.isNotBlank()) prefs.edit().putInt("position.$bookId", position).apply() }
    private fun pause() { playing = false; request = null; tts?.stop(); savePosition() }
    override fun onResume() { super.onResume(); if (::content.isInitialized) render() }
    override fun onStop() { pause(); super.onStop() }
    override fun onDestroy() { dead = true; pause(); tts?.shutdown(); worker.shutdownNow(); super.onDestroy() }
}

