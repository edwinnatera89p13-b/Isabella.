package com.isabella.assistant

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("isabella_settings", MODE_PRIVATE) }
    private lateinit var transcript: LinearLayout
    private lateinit var transcriptScroll: ScrollView
    private lateinit var messageInput: EditText
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var apiKey = ""
    private var apiEndpoint = DEFAULT_ENDPOINT
    private var userRules = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        apiEndpoint = prefs.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT
        userRules = prefs.getString(KEY_RULES, "") ?: ""
        tts = TextToSpeech(this, this)
        buildScreen()
        addMessage("Hola, soy Isabella. Toca Hablar o escribe para empezar. Configura tu servicio de IA en ⚙.", false)
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(14))
            setBackgroundColor(Color.rgb(246, 247, 249))
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(TextView(this).apply {
            text = "Isabella"
            textSize = 29f
            setTextColor(Color.rgb(43, 48, 57))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        heading.addView(makeButton("⚙") { showSettings() })
        root.addView(heading)
        root.addView(TextView(this).apply {
            text = "Tu asistente personal"
            textSize = 14f
            setTextColor(Color.rgb(112, 119, 130))
            setPadding(0, 0, 0, dp(10))
        })

        transcriptScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.WHITE)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        transcript = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        transcriptScroll.addView(transcript)
        root.addView(transcriptScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        messageInput = EditText(this).apply {
            hint = "Escribe a Isabella..."
            textSize = 16f
            setSingleLine(false)
            maxLines = 3
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(4))
        }
        composer.addView(messageInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        composer.addView(makeButton("Enviar") { sendMessage() })
        root.addView(composer)

        val rowOne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowOne.addView(makeButton("Hablar") { startVoiceInput() }, equalButtonParams())
        rowOne.addView(makeButton("Buscar web") { searchWeb() }, equalButtonParams())
        root.addView(rowOne)
        val rowTwo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowTwo.addView(makeButton("Mensaje") { pickContact() }, equalButtonParams())
        rowTwo.addView(makeButton("Volumen −") { changeVolume(AudioManager.ADJUST_LOWER) }, equalButtonParams())
        rowTwo.addView(makeButton("Volumen +") { changeVolume(AudioManager.ADJUST_RAISE) }, equalButtonParams())
        root.addView(rowTwo)
        setContentView(root)
    }

    private fun makeButton(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 13f
        isAllCaps = false
        setTextColor(Color.rgb(54, 62, 74))
        setOnClickListener { onClick() }
    }

    private fun equalButtonParams() = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
        setMargins(dp(2), dp(2), dp(2), dp(2))
    }

    private fun addMessage(text: String, fromUser: Boolean) {
        val bubble = TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(if (fromUser) Color.WHITE else Color.rgb(48, 53, 62))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(if (fromUser) Color.rgb(104, 119, 145) else Color.rgb(242, 243, 246))
        }
        val line = LinearLayout(this).apply {
            gravity = if (fromUser) Gravity.END else Gravity.START
            setPadding(0, dp(4), 0, dp(4))
            addView(bubble, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                this.width = (resources.displayMetrics.widthPixels * 0.76f).toInt()
            })
        }
        transcript.addView(line)
        transcriptScroll.post { transcriptScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun sendMessage() {
        val prompt = messageInput.text.toString().trim()
        if (prompt.isEmpty()) return
        messageInput.setText("")
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(messageInput.windowToken, 0)
        addMessage(prompt, true)
        if (apiKey.isBlank()) {
            addMessage("Configura tu clave de API en ⚙ para recibir respuestas de IA. La clave solo se conserva en memoria mientras la app está abierta.", false)
            return
        }
        val waiting = TextView(this).apply {
            text = "Isabella está pensando..."
            textSize = 14f
            setTextColor(Color.GRAY)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        transcript.addView(waiting)
        worker.execute {
            try {
                val answer = askAssistant(prompt)
                runOnUiThread {
                    transcript.removeView(waiting)
                    addMessage(answer, false)
                    if (ttsReady) tts?.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "isabella-answer")
                }
            } catch (error: Exception) {
                runOnUiThread {
                    transcript.removeView(waiting)
                    addMessage("No pude obtener una respuesta: ${error.message ?: "revisa tu conexión y la configuración de API"}", false)
                }
            }
        }
    }

    private fun askAssistant(prompt: String): String {
        val url = URL(apiEndpoint)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 45000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            val messages = JSONArray()
            val rules = userRules.trim()
            val systemPrompt = if (rules.isEmpty()) {
                "Eres Isabella, una asistente amable. Responde en el idioma del usuario. No afirmes haber realizado acciones que no puedes ejecutar."
            } else {
                "Eres Isabella, una asistente amable. Responde en el idioma del usuario y sigue estas reglas del usuario: $rules. No afirmes haber realizado acciones que no puedes ejecutar."
            }
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
            messages.put(JSONObject().put("role", "user").put("content", prompt))
            val requestBody = JSONObject().put("model", "gpt-4o-mini").put("messages", messages)
            connection.outputStream.use { it.write(requestBody.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IOException("el servicio respondió HTTP $status")
            return JSONObject(body).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content").trim()
        } finally {
            connection.disconnect()
        }
    }

    private fun showSettings() {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), 0)
        }
        val endpointField = EditText(this).apply {
            hint = "URL compatible con OpenAI"
            setSingleLine(true)
            setText(apiEndpoint)
        }
        val keyField = EditText(this).apply {
            hint = "Clave API (no se guarda)"
            setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val rulesField = EditText(this).apply {
            hint = "Reglas que Isabella debe recordar"
            minLines = 2
            maxLines = 4
            setText(userRules)
        }
        fields.addView(endpointField)
        fields.addView(keyField)
        fields.addView(rulesField)
        AlertDialog.Builder(this)
            .setTitle("Configuración de Isabella")
            .setMessage("Usa un endpoint de chat completions compatible con OpenAI. La clave se mantiene solo en memoria; vuelve a introducirla al abrir la app.")
            .setView(fields)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar") { _, _ ->
                val endpoint = endpointField.text.toString().trim()
                if (!endpoint.startsWith("https://")) {
                    Toast.makeText(this, "El endpoint debe comenzar con https://", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                apiEndpoint = endpoint
                apiKey = keyField.text.toString().trim()
                userRules = rulesField.text.toString().trim()
                prefs.edit().putString(KEY_ENDPOINT, apiEndpoint).putString(KEY_RULES, userRules).apply()
                Toast.makeText(this, "Configuración guardada", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun startVoiceInput() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla con Isabella")
        }
        try {
            startActivityForResult(intent, REQUEST_VOICE)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No hay un servicio de reconocimiento de voz instalado", Toast.LENGTH_LONG).show()
        }
    }

    private fun searchWeb() {
        val query = messageInput.text.toString().trim()
        if (query.isEmpty()) {
            Toast.makeText(this, "Escribe qué quieres buscar en la web", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(query)}")))
    }

    private fun pickContact() {
        val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        try {
            startActivityForResult(intent, REQUEST_CONTACT)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No se encontró un selector de contactos", Toast.LENGTH_LONG).show()
        }
    }

    private fun openMessageForContact(data: Intent?) {
        val contactUri = data?.data ?: return
        var phone: String? = null
        val cursor: Cursor? = contentResolver.query(contactUri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)
        cursor?.use {
            if (it.moveToFirst()) phone = it.getString(0)
        }
        if (phone.isNullOrBlank()) {
            Toast.makeText(this, "El contacto no tiene un número disponible", Toast.LENGTH_LONG).show()
            return
        }
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(phone)}"))
            .putExtra("sms_body", messageInput.text.toString())
        try {
            startActivity(smsIntent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No hay una app de mensajes instalada", Toast.LENGTH_LONG).show()
        }
    }

    private fun changeVolume(direction: Int) {
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            REQUEST_VOICE -> {
                val spoken = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    messageInput.setText(spoken)
                    sendMessage()
                }
            }
            REQUEST_CONTACT -> openMessageForContact(data)
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) tts?.language = Locale.getDefault()
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
        private const val KEY_ENDPOINT = "api_endpoint"
        private const val KEY_RULES = "assistant_rules"
        private const val REQUEST_VOICE = 1001
        private const val REQUEST_CONTACT = 1002
    }
}
