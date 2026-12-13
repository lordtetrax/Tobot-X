package com.tobot.x.assist

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import com.tobot.x.ui.ChatActivity

/**
 * Varsayılan dijital asistan olunca sistem asistan hareketini (güç tuşuna basılı tutma, köşeden kaydırma vb.)
 * bu hizmete yönlendirir; X yazılı sohbeti klavye açık olarak başlatır. (Sesli iletişim 0.5'te gelecek.)
 */
class XAssistService : VoiceInteractionService() {
    companion object {
        fun isDefault(context: Context): Boolean =
            VoiceInteractionService.isActiveService(context, ComponentName(context, XAssistService::class.java))
    }
}

class XSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = XSession(this)
}

class XSession(private val host: Context) : VoiceInteractionSession(host) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val intent = Intent(host, ChatActivity::class.java).putExtra(ChatActivity.EXTRA_KEYBOARD, true)
        try {
            startAssistantActivity(intent)
        } catch (e: Exception) {
            // Asistan görevinde açılamadıysa olağan yoldan dene; o da olmazsa oturum sessizce kapanır.
            try {
                host.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (again: Exception) {
            }
        }
        hide()
    }
}

/** Asistan olarak seçilebilmek için gerekli; asıl tanıma telefonun kendi servisiyle yapılır. */
class XRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        listener?.error(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
    }

    override fun onCancel(listener: Callback?) {}

    override fun onStopListening(listener: Callback?) {}
}
