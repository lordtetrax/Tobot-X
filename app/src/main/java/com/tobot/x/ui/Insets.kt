package com.tobot.x.ui

import android.view.View
import android.view.WindowInsets

/** Android 15+ kenardan kenara görünümde içeriği çubukların ve klavyenin dışında tutar. */
fun View.applySystemInsets() {
    setOnApplyWindowInsetsListener { view, insets ->
        val i = insets.getInsets(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
        )
        view.setPadding(i.left, i.top, i.right, i.bottom)
        insets
    }
}
