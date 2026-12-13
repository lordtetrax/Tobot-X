package com.tobot.x.ui

import android.app.Activity
import android.content.Intent
import com.tobot.x.ai.Brain
import com.tobot.x.core.Hsv

/** Her giriş noktasının ortak kapısı: çekirdeğin rengi seçilmediyse ilk açılış (renk seçimi) ekranına yönlendirir. */
object Gate {
    /** true: yönlendirildi; çağıran ekran kendini kapatıp dönmelidir. */
    fun needsColor(activity: Activity): Boolean {
        Brain.init(activity)
        if (Hsv.isSet(Brain.coreFile.load().color)) return false
        activity.startActivity(Intent(activity, ColorActivity::class.java).putExtra(ColorActivity.EXTRA_FIRST, true))
        return true
    }
}
