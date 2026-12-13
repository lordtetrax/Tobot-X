package com.tobot.x.ui

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tobot.x.R
import com.tobot.x.ai.Brain
import com.tobot.x.ai.PermissionAsk
import com.tobot.x.core.ChatDays
import com.tobot.x.core.ChatMsg
import com.tobot.x.core.Core
import com.tobot.x.core.ModelPick
import com.tobot.x.core.Role
import com.tobot.x.core.ShareFmt
import com.tobot.x.core.Tier
import com.tobot.x.data.CrashLog

/**
 * Yazılı sohbet ekranı. Sohbetin adı günün tarihidir; eski günler arşivden açılıp sürdürülebilir.
 * Koyu, sade, yuvarlak köşeli; her şey Brain'den gelen olaylarla çizilir.
 */
class ChatActivity : Activity(), Brain.Listener {
    private lateinit var scroll: ScrollView
    private lateinit var list: LinearLayout
    private lateinit var input: EditText
    private lateinit var send: ImageView
    private lateinit var helmet: HelmetView
    private lateinit var subtitle: TextView
    private lateinit var shareRow: LinearLayout
    private lateinit var shareLabel: TextView

    /** Akmakta olan X cevabının görünümü. */
    private var live: TextView? = null

    /** Canlı görünümde cevap yerine durum yazısı ("model deneniyor") gösteriliyor mu? */
    private var statusShown = false

    /** Boş sohbet görünümü. */
    private var empty: View? = null

    /** Sohbetin sonunda duran, yeni mesajla kalkan görünümler: hızlı cevap düğmeleri, anahtar kartı, eylem satırı. */
    private val tail = ArrayList<View>()

    /** Ekranda çizilmiş mesajlar (aynı mesaj iki kez çizilmesin). */
    private val shown = HashSet<Long>()
    private var busy = false

    /** Ekranda çizilen günün anahtarı. */
    private var shownDay = ""

    /** Başka bir uygulamadan paylaşılıp henüz gönderilmemiş metin. */
    private var pendingShare: String? = null

    /** İzin istenen araç için son izin isteği. */
    private var lastAsk: PermissionAsk? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        if (Gate.needsColor(this)) {
            finish()
            return
        }
        setContentView(buildUi())
        handle(intent, true)
        updateSend()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent, false)
        if (this::list.isInitialized) render()
    }

    /** Açan niyete göre günü seçer: arşivden gelen gün, paylaşılan metin ya da bugün. */
    private fun handle(intent: Intent?, created: Boolean) {
        val day = intent?.getStringExtra(EXTRA_DAY)
        Brain.openDay(day)
        if (intent?.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) setShared(text)
        }
        val wantsKeyboard = intent?.getBooleanExtra(EXTRA_KEYBOARD, false) == true || intent?.action == Intent.ACTION_ASSIST
        if (wantsKeyboard && this::input.isInitialized) {
            input.post {
                input.requestFocus()
                getSystemService(InputMethodManager::class.java)?.showSoftInput(input, 0)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!this::list.isInitialized) return
        Brain.addListener(this)
        busy = Brain.busy
        render()
        updateSend()
        Brain.maintain()
    }

    override fun onStop() {
        Brain.removeListener(this)
        super.onStop()
    }

    // ---- Kurulum ----

    private fun buildUi(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(getColor(R.color.bg))
        root.applySystemInsets()

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(6), dp(4), dp(12), dp(4))
        val back = ImageView(this)
        back.setImageResource(R.drawable.ic_back)
        back.setBackgroundResource(R.drawable.bg_icon)
        back.setPadding(dp(10), dp(10), dp(10), dp(10))
        back.contentDescription = "Geri"
        back.setOnClickListener { finish() }
        bar.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)))
        helmet = HelmetView(this)
        bar.addView(helmet, LinearLayout.LayoutParams(dp(46), dp(46)))
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        val title = TextView(this)
        title.text = Core.NAME
        title.setTextColor(getColor(R.color.text))
        title.textSize = 18f
        title.setTypeface(title.typeface, Typeface.BOLD)
        titles.addView(title, LinearLayout.LayoutParams(WRAP, WRAP))
        subtitle = TextView(this)
        subtitle.setTextColor(getColor(R.color.muted))
        subtitle.textSize = 13f
        titles.addView(subtitle, LinearLayout.LayoutParams(WRAP, WRAP))
        val titleParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        titleParams.marginStart = dp(10)
        bar.addView(titles, titleParams)
        root.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))

        scroll = ScrollView(this)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(dp(16), dp(8), dp(16), dp(16))
        scroll.addView(list, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        shareRow = LinearLayout(this)
        shareRow.orientation = LinearLayout.HORIZONTAL
        shareRow.gravity = Gravity.CENTER_VERTICAL
        shareRow.setBackgroundResource(R.drawable.bg_chip)
        shareRow.setPadding(dp(14), dp(8), dp(6), dp(8))
        shareLabel = TextView(this)
        shareLabel.setTextColor(getColor(R.color.soft))
        shareLabel.textSize = 13f
        shareLabel.maxLines = 1
        shareRow.addView(shareLabel, LinearLayout.LayoutParams(0, WRAP, 1f))
        val clear = TextView(this)
        clear.text = "✕"
        clear.gravity = Gravity.CENTER
        clear.setTextColor(getColor(R.color.soft))
        clear.setOnClickListener { setShared(null) }
        shareRow.addView(clear, LinearLayout.LayoutParams(dp(40), dp(32)))
        shareRow.visibility = View.GONE
        val shareParams = LinearLayout.LayoutParams(MATCH, WRAP)
        shareParams.setMargins(dp(12), dp(4), dp(12), 0)
        root.addView(shareRow, shareParams)

        val inputBar = LinearLayout(this)
        inputBar.orientation = LinearLayout.HORIZONTAL
        inputBar.gravity = Gravity.BOTTOM
        inputBar.setPadding(dp(12), dp(6), dp(12), dp(10))
        input = EditText(this)
        input.hint = "X'e yaz"
        input.setHintTextColor(getColor(R.color.muted))
        input.setTextColor(getColor(R.color.text))
        input.textSize = 16f
        input.maxLines = 6
        input.setBackgroundResource(R.drawable.bg_input)
        input.setPadding(dp(18), dp(12), dp(18), dp(12))
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateSend()
            }
        })
        inputBar.addView(input, LinearLayout.LayoutParams(0, WRAP, 1f))
        send = ImageView(this)
        send.setBackgroundResource(R.drawable.bg_send)
        send.setPadding(dp(12), dp(12), dp(12), dp(12))
        send.setOnClickListener { onSend() }
        val sendParams = LinearLayout.LayoutParams(dp(48), dp(48))
        sendParams.marginStart = dp(8)
        inputBar.addView(send, sendParams)
        root.addView(inputBar, LinearLayout.LayoutParams(MATCH, WRAP))
        return root
    }

    private fun setShared(text: String?) {
        pendingShare = text?.trim()?.ifEmpty { null }
        val shared = pendingShare
        if (shared == null) {
            shareRow.visibility = View.GONE
        } else {
            shareLabel.text = ShareFmt.brief(shared)
            shareRow.visibility = View.VISIBLE
        }
        updateSend()
    }

    private fun onSend() {
        // Brain.busy doğrudan okunur: ekrana "meşgul" haberi gelmeden basılan düğme yazılanı kaybettirmesin.
        if (busy || Brain.busy) {
            Brain.stop()
            return
        }
        val typed = input.text.toString().trim()
        val shared = pendingShare
        if (typed.isEmpty() && shared == null) return
        // Gece yarısı geçtiyse yeni güne geçilir; ekran önce yenilenir.
        if (shownDay != Brain.activeDay()) render()
        input.setText("")
        setShared(null)
        Brain.submit(if (shared != null) ShareFmt.compose(shared, typed) else typed)
    }

    private fun updateSend() {
        val active = busy || input.text.toString().isNotBlank() || pendingShare != null
        send.setImageResource(if (busy) R.drawable.ic_stop else R.drawable.ic_send)
        send.contentDescription = if (busy) "Durdur" else "Gönder"
        send.alpha = if (active) 1f else 0.35f
    }

    // ---- Çizim ----

    private fun lp(top: Int, start: Int = 0, end: Int = 0): LinearLayout.LayoutParams {
        val params = LinearLayout.LayoutParams(MATCH, WRAP)
        params.topMargin = dp(top)
        params.marginStart = dp(start)
        params.marginEnd = dp(end)
        return params
    }

    /** Sohbeti kayıttan baştan çizer. */
    private fun render() {
        list.removeAllViews()
        tail.clear()
        shown.clear()
        live = null
        empty = null
        statusShown = false
        shownDay = Brain.activeDay()
        val today = Brain.today()
        subtitle.text = ChatDays.label(shownDay) + if (shownDay == today) " · bugün" else ""
        helmet.mode = if (Brain.busy) HelmetView.Mode.THINKING else HelmetView.Mode.IDLE
        val messages = Brain.chat.recent(shownDay, 60)
        if (messages.isEmpty() && !Brain.busy) showEmpty()
        for (msg in messages) {
            shown.add(msg.time)
            addMessage(msg)
        }
        val last = messages.lastOrNull()
        if (Brain.busy) {
            startLive()
            if (Brain.partial.isNotEmpty()) {
                live?.setMarkdown(Brain.partial)
                helmet.mode = HelmetView.Mode.SPEAKING
            }
        } else {
            if (last != null && last.role == Role.X) showActions(last)
            if (!Brain.hasKey()) showKeyCard()
            if (CrashLog.read(this) != null) showCrashHint()
        }
        scrollToBottom(true)
    }

    private fun showCrashHint() {
        val hint = textButton("Önceki çalışmada bir hata kaydedildi. Ayrıntı için dokun.") {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        addTail(hint, 14)
    }

    private fun addMessage(msg: ChatMsg) {
        when (msg.role) {
            Role.USER -> addUser(msg.text)
            Role.X -> addX(msg.text)
            Role.NOTE -> addNote(msg.text)
        }
    }

    private fun addUser(text: String) {
        val row = LinearLayout(this)
        row.gravity = Gravity.END
        val bubble = LinearLayout(this)
        bubble.orientation = LinearLayout.VERTICAL
        bubble.setBackgroundResource(R.drawable.bg_user)
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10))
        val parsed = ShareFmt.parse(text)
        if (parsed != null) {
            val chip = TextView(this)
            chip.text = ShareFmt.brief(parsed.shared)
            chip.setTextColor(getColor(R.color.muted))
            chip.textSize = 13f
            chip.maxLines = 1
            bubble.addView(chip, LinearLayout.LayoutParams(WRAP, WRAP))
        }
        val body = if (parsed != null) parsed.instruction else text
        if (body.isNotBlank()) {
            val view = TextView(this)
            view.text = body
            view.setTextColor(getColor(R.color.text))
            view.textSize = 16f
            view.setTextIsSelectable(true)
            val params = LinearLayout.LayoutParams(WRAP, WRAP)
            if (parsed != null) params.topMargin = dp(6)
            bubble.addView(view, params)
        }
        row.addView(bubble, LinearLayout.LayoutParams(WRAP, WRAP))
        list.addView(row, lp(14, start = 56))
    }

    private fun xView(): TextView {
        val view = TextView(this)
        view.setTextColor(getColor(R.color.text))
        view.textSize = 16f
        view.setLineSpacing(dp(3).toFloat(), 1f)
        return view
    }

    private fun addX(text: String) {
        val view = xView()
        view.setMarkdown(text)
        view.setTextIsSelectable(true)
        list.addView(view, lp(14))
    }

    private fun addNote(text: String) {
        val view = TextView(this)
        view.text = text
        view.setTextColor(getColor(R.color.muted))
        view.textSize = 13f
        view.setLineSpacing(dp(2).toFloat(), 1f)
        view.setPadding(dp(2), 0, dp(2), 0)
        list.addView(view, lp(10))
    }

    private fun showEmpty() {
        val hint = TextView(this)
        hint.text = "Bir şey yaz."
        hint.gravity = Gravity.CENTER
        hint.setTextColor(getColor(R.color.muted))
        hint.textSize = 15f
        list.addView(hint, lp(120))
        empty = hint
    }

    private fun removeEmpty() {
        empty?.let { list.removeView(it) }
        empty = null
    }

    private fun addTail(view: View, top: Int) {
        list.addView(view, lp(top))
        tail.add(view)
    }

    private fun clearTail() {
        tail.forEach { list.removeView(it) }
        tail.clear()
    }

    private fun startLive() {
        val view = xView()
        view.text = "…"
        list.addView(view, lp(14))
        live = view
        statusShown = false
    }

    private fun textButton(label: String, onClick: () -> Unit): TextView {
        val view = TextView(this)
        view.text = label
        view.setTextColor(getColor(R.color.soft))
        view.textSize = 13f
        view.setPadding(dp(2), dp(8), dp(16), dp(8))
        view.setOnClickListener { onClick() }
        return view
    }

    private fun showActions(msg: ChatMsg) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.addView(textButton("Kopyala") { copyToClipboard(msg.text) }, LinearLayout.LayoutParams(WRAP, WRAP))
        if (canAskStrong(msg)) {
            row.addView(textButton("Güçlü modelle tekrar sor") { Brain.askStrong() }, LinearLayout.LayoutParams(WRAP, WRAP))
        }
        addTail(row, 2)
    }

    private fun canAskStrong(msg: ChatMsg): Boolean {
        if (msg.model.isEmpty() || msg.model == "groq" || Brain.settings.mode == "strong") return false
        val strong = ModelPick.pick(Tier.STRONG, Brain.settings.models(), Brain.settings.strongModel)
        return strong != null && strong != msg.model
    }

    private fun showChips(options: List<String>, retry: Boolean) {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (label in options) {
            val chip = TextView(this)
            chip.text = label
            chip.setTextColor(getColor(R.color.text))
            chip.textSize = 14f
            chip.setBackgroundResource(R.drawable.bg_chip)
            chip.setPadding(dp(14), dp(9), dp(14), dp(9))
            chip.setOnClickListener { if (retry) Brain.retry() else Brain.submit(label) }
            val params = LinearLayout.LayoutParams(WRAP, WRAP)
            params.marginEnd = dp(8)
            row.addView(chip, params)
        }
        addTail(row, 12)
    }

    private fun showPermission(ask: PermissionAsk) {
        lastAsk = ask
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val chip = TextView(this)
        chip.text = "İzin ver: ${ask.label}"
        chip.setTextColor(getColor(R.color.text))
        chip.textSize = 14f
        chip.setBackgroundResource(R.drawable.bg_chip)
        chip.setPadding(dp(14), dp(9), dp(14), dp(9))
        chip.setOnClickListener { requestPermissions(ask.permissions.toTypedArray(), REQ_PERMISSION) }
        row.addView(chip, LinearLayout.LayoutParams(WRAP, WRAP))
        addTail(row, 12)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_PERMISSION) return
        val granted = grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        clearTail()
        if (granted) {
            addNote("İzin verildi; isteğini yeniden deniyorum.")
            Brain.redo()
        } else {
            addNote("${lastAsk?.label ?: "İzin"} verilmedi. Ayarlardan uygulama iznini açabilirsin.")
        }
    }

    private fun showKeyCard() {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setBackgroundResource(R.drawable.bg_card)
        card.setPadding(dp(16), dp(16), dp(16), dp(16))
        val text = TextView(this)
        text.text = Core.KEY_MISSING
        text.setTextColor(getColor(R.color.text))
        text.textSize = 15f
        card.addView(text, LinearLayout.LayoutParams(MATCH, WRAP))
        card.addView(cardButton("Anahtarı gir") {
            showKeyDialog(this, Core.KEY_GEMINI, "Gemini API anahtarı") { onKeySaved() }
        }, lp(12))
        card.addView(cardButton("Anahtar nasıl alınır?") { showKeyHelp(this) }, lp(8))
        addTail(card, 14)
    }

    private fun cardButton(label: String, onClick: () -> Unit): TextView {
        val view = TextView(this)
        view.text = label
        view.gravity = Gravity.CENTER
        view.setTextColor(getColor(R.color.text))
        view.textSize = 15f
        view.setBackgroundResource(R.drawable.bg_button)
        view.minimumHeight = dp(46)
        view.setOnClickListener { onClick() }
        return view
    }

    private fun onKeySaved() {
        clearTail()
        addNote("Anahtar kaydedildi.")
        // Anahtar yokken yazılan son mesaj cevapsız kaldıysa şimdi cevaplanır.
        val last = Brain.chat.recent(Brain.activeDay(), 1).lastOrNull()
        if (last != null && last.role == Role.USER) Brain.retry()
    }

    private fun nearBottom(): Boolean = list.height - (scroll.scrollY + scroll.height) < dp(120)

    private fun scrollToBottom(force: Boolean = false) {
        if (!force && !nearBottom()) return
        scroll.post { scroll.scrollTo(0, list.height) }
    }

    // ---- Brain.Listener (ana iş parçacığında) ----

    override fun onMessage(msg: ChatMsg) {
        if (!shown.add(msg.time)) return
        removeEmpty()
        clearTail()
        addMessage(msg)
        scrollToBottom()
    }

    override fun onReload() {
        render()
    }

    override fun onStreamStart() {
        removeEmpty()
        clearTail()
        if (live == null) startLive()
        scrollToBottom()
    }

    override fun onStream(text: String) {
        val view = live ?: return
        if (text.isEmpty()) {
            view.text = "…"
            return
        }
        if (statusShown) {
            statusShown = false
            view.setTextColor(getColor(R.color.text))
        }
        helmet.mode = HelmetView.Mode.SPEAKING
        helmet.pulse()
        view.setMarkdown(text)
        scrollToBottom()
    }

    override fun onStatus(text: String) {
        val view = live ?: return
        // Cevap akmaya başladıysa durum yazısı artık gösterilmez.
        if (Brain.partial.isNotEmpty()) return
        statusShown = true
        view.setTextColor(getColor(R.color.muted))
        view.text = text
    }

    override fun onStreamEnd(msg: ChatMsg?) {
        val view = live
        live = null
        statusShown = false
        helmet.mode = HelmetView.Mode.IDLE
        if (msg == null) {
            if (view != null) list.removeView(view)
            return
        }
        shown.add(msg.time)
        if (view != null) {
            view.setTextColor(getColor(R.color.text))
            view.setMarkdown(msg.text)
            view.setTextIsSelectable(true)
        } else {
            addX(msg.text)
        }
        showActions(msg)
        scrollToBottom()
    }

    override fun onChips(options: List<String>, retry: Boolean) {
        clearTail()
        showChips(options, retry)
        scrollToBottom()
    }

    override fun onNeedKey() {
        clearTail()
        showKeyCard()
        scrollToBottom()
    }

    override fun onPermission(ask: PermissionAsk) {
        showPermission(ask)
        scrollToBottom()
    }

    override fun onBusy(busy: Boolean) {
        this.busy = busy
        helmet.mode = if (busy) HelmetView.Mode.THINKING else HelmetView.Mode.IDLE
        updateSend()
    }

    companion object {
        /** Açılacak günün anahtarı ("2026-12-09"); yoksa bugün. */
        const val EXTRA_DAY = "day"

        /** true: klavye hemen açılır (ana ekrandaki klavye simgesi). */
        const val EXTRA_KEYBOARD = "keyboard"
        private const val REQ_PERMISSION = 41
    }
}
