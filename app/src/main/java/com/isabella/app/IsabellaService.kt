package com.isabella.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.TelecomManager
import android.telephony.SmsManager
import java.util.Locale

class IsabellaService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speaking = false
    private var awaiting = false
    private var pending: (() -> Unit)? = null
    private val history = ArrayList<Pair<String, String>>()
    private val wake = Regex("\\b(isabella|isabela|isabel)\\b[,.:]?\\s*(.*)", RegexOption.IGNORE_CASE)
    private val loc: Locale get() = if (Locale.getDefault().language == "es") Locale.getDefault() else Locale("es", "ES")
    private val am: AudioManager get() = getSystemService(AudioManager::class.java)
    private val unlock = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            summarize(true)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int = START_STICKY

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("isabella", "Isabella", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "isabella")
            .setContentTitle("Isabella te escucha")
            .setContentText("Di «Isabella» y pídeme algo")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(1, n)
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelf()
            return
        }
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                tts?.setLanguage(loc)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) {
                        main.post { speaking = false; listen() }
                    }
                    override fun onError(id: String?) {
                        main.post { speaking = false; listen() }
                    }
                })
                ttsReady = true
            }
        }
        registerReceiver(unlock, IntentFilter(Intent.ACTION_USER_PRESENT))
        listen()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        try { unregisterReceiver(unlock) } catch (_: Exception) {}
        sr?.destroy()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun listen() {
        if (speaking) return
        sr?.destroy()
        sr = SpeechRecognizer.createSpeechRecognizer(this)
        sr?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(r: Bundle?) {
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                onHeard(t)
            }
            override fun onError(e: Int) {
                if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    stopSelf()
                    return
                }
                main.postDelayed({ listen() }, if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1500L else 400L)
            }
            override fun onReadyForSpeech(p: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        sr?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, loc.toLanguageTag())
        })
    }

    private fun onHeard(t: String) {
        pending?.let { act ->
            pending = null
            val words = t.lowercase(Locale.ROOT).split(" ").map { it.trim(',', '.') }
            if (words.any { it in setOf("sí", "si", "envía", "envíalo", "envialo", "dale", "claro", "vale", "ok") }) act() else say("Cancelado")
            return
        }
        val m = wake.find(t)
        val cmd = when {
            m != null -> m.groupValues[2].trim()
            awaiting -> t.trim()
            else -> {
                listen()
                return
            }
        }
        awaiting = false
        if (cmd.isEmpty()) {
            awaiting = true
            main.postDelayed({ awaiting = false }, 10000L)
            say("Dime")
        } else {
            handle(cmd)
        }
    }

    private fun say(t: String) {
        val clean = t.replace(Regex("[*#`_]"), "").trim()
        if (!ttsReady || clean.isEmpty()) {
            listen()
            return
        }
        speaking = true
        sr?.cancel()
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "isa")
    }

    private fun confirm(q: String, act: () -> Unit) {
        pending = act
        say(q)
    }

    private fun handle(cmd: String) {
        val c = cmd.lowercase(Locale.ROOT).replace(Regex("[¿?¡!.,;]"), "").trim()
        val pct = Regex("(\\d{1,3})\\s*(%|por ciento)").find(c)?.groupValues?.get(1)?.toIntOrNull()
        val mCall = Regex("^(llama|llamar|marca)\\s+(a|al)\\s+(.+)$").find(c)
        val mSms = Regex("^(manda|envía|envia|mándale|envíale)\\s+(un\\s+)?(mensaje|sms)\\s+a\\s+(.+?)\\s+(que dice|que diga|diciendo|que)\\s+(.+)$").find(c)
        val mOpen = Regex("^(abre|abrir)\\s+(.+)$").find(c)
        val mReply = Regex("^(responde|respóndele|contesta|contéstale)\\s+(que\\s+)?(.+)$").find(c)
        val isCall = "llamada" in c
        when {
            "volumen" in c && pct != null -> { volumeTo(pct); say("Listo") }
            "volumen" in c && ("sube" in c || "subir" in c || "alto" in c) -> { vol(AudioManager.ADJUST_RAISE); say("Listo") }
            "volumen" in c && ("baja" in c || "bajar" in c || "bajo" in c) -> { vol(AudioManager.ADJUST_LOWER); say("Listo") }
            "linterna" in c -> {
                val ok = torch("apaga" !in c && "apagar" !in c)
                say(if (ok) "Listo" else "No pude controlar la linterna")
            }
            isCall && ("contesta" in c || "responde" in c || "contestar" in c) ->
                say(try { tm().acceptRingingCall(); "Contestada" } catch (_: Exception) { "No pude contestar" })
            "cuelga" in c || "colgar" in c || "termina la llamada" in c ->
                say(try { if (tm().endCall()) "Llamada terminada" else "No hay ninguna llamada" } catch (_: Exception) { "No pude colgar" })
            mCall != null -> place(mCall.groupValues[3])
            mSms != null -> {
                val who = mSms.groupValues[4]
                val msg = mSms.groupValues[6]
                confirm("Le envío a $who: $msg. ¿Lo envío?") { sendSms(who, msg) }
            }
            mOpen != null -> openApp(mOpen.groupValues[2])
            mReply != null -> {
                val msg = mReply.groupValues[3]
                confirm("Respondo: $msg. ¿Lo envío?") {
                    say(if (NotifService.reply(this, msg)) "Respondido" else "No hay ningún mensaje al que responder")
                }
            }
            "notificaciones" in c || "resumen" in c -> summarize(false)
            else -> ask(cmd)
        }
    }

    private fun ask(q: String) {
        val h = history.toList()
        Thread {
            val a = try {
                Brain.ask(this, q, h)
            } catch (_: Exception) {
                "No pude conectarme. Revisa tu clave y tu internet."
            }
            main.post {
                history.add(q to a)
                while (history.size > 6) history.removeAt(0)
                say(a)
            }
        }.start()
    }

    private fun summarize(auto: Boolean) {
        val list = synchronized(NotifService.items) {
            NotifService.items.toList().also { NotifService.items.clear() }
        }
        if (list.isEmpty()) {
            if (!auto) say("No tienes notificaciones nuevas")
            return
        }
        Thread {
            val a = try {
                Brain.ask(
                    this,
                    "Resume en pocas frases lo importante de estas notificaciones que llegaron mientras no mirabas el móvil:\n" + list.joinToString("\n"),
                    emptyList(),
                    false
                )
            } catch (_: Exception) {
                "Tienes ${list.size} notificaciones nuevas."
            }
            main.post { say(a) }
        }.start()
    }

    private fun tm(): TelecomManager = getSystemService(TelecomManager::class.java)

    private fun vol(dir: Int) = am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)

    private fun volumeTo(p: Int) {
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        am.setStreamVolume(AudioManager.STREAM_MUSIC, max * p.coerceIn(0, 100) / 100, AudioManager.FLAG_SHOW_UI)
    }

    private fun torch(on: Boolean): Boolean = try {
        val cm = getSystemService(CameraManager::class.java)
        val id = cm.cameraIdList.first { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        cm.setTorchMode(id, on)
        true
    } catch (_: Exception) {
        false
    }

    private fun phoneOf(name: String): String? {
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%$name%"),
            null
        )?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    private fun place(name: String) {
        val number = phoneOf(name)
        if (number == null) {
            say("No encuentro a $name en tus contactos")
            return
        }
        try {
            tm().placeCall(Uri.fromParts("tel", number, null), Bundle())
            say("Llamando a $name")
        } catch (_: SecurityException) {
            say("Me falta el permiso de llamadas")
        }
    }

    private fun sendSms(name: String, text: String) {
        val number = phoneOf(name)
        if (number == null) {
            say("No encuentro a $name en tus contactos")
            return
        }
        try {
            val sms = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            sms.sendTextMessage(number, null, text, null, null)
            say("Mensaje enviado a $name")
        } catch (_: Exception) {
            say("No pude enviar el mensaje")
        }
    }

    private fun openApp(name: String) {
        val pm = packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hit = pm.queryIntentActivities(q, 0).firstOrNull { it.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(name) }
        val launch = hit?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
        if (hit == null || launch == null) {
            say("No encuentro esa aplicación")
            return
        }
        try {
            startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            say("Abriendo ${hit.loadLabel(pm)}")
        } catch (_: Exception) {
            say("No pude abrirla")
        }
    }
}
