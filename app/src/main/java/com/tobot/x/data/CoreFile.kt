package com.tobot.x.data

import android.content.Context
import com.tobot.x.core.CoreData
import com.tobot.x.core.CoreJson
import java.io.File

/**
 * X'in taşınabilir çekirdeği: tek bir JSON dosyası, telefonda. Yazma önce geçici dosyaya yapılır,
 * sonra yerine taşınır; bozuk dosya silinmez, yedeklenip yeni çekirdek açılır.
 */
class CoreFile(context: Context) {
    private val dir: File = context.filesDir
    private val file = File(dir, "x-core.json")
    private var cache: CoreData? = null

    @Synchronized
    fun load(): CoreData {
        cache?.let { return it }
        var loaded: CoreData? = null
        if (file.exists()) {
            loaded = try {
                CoreJson.fromJson(file.readText())
            } catch (e: Exception) {
                null
            }
            if (loaded == null) file.renameTo(File(dir, "x-core.bozuk.${System.currentTimeMillis()}.json"))
        }
        val data = loaded ?: CoreData.create(System.currentTimeMillis()).also { write(it) }
        cache = data
        return data
    }

    @Synchronized
    fun update(change: (CoreData) -> CoreData): CoreData {
        val next = change(load())
        write(next)
        cache = next
        return next
    }

    /** Çekirdeği olduğu gibi başka bir çekirdekle değiştirir (içe aktarma). */
    @Synchronized
    fun replace(data: CoreData) {
        write(data)
        cache = data
    }

    private fun write(data: CoreData) {
        val temp = File(dir, "x-core.json.tmp")
        temp.writeText(CoreJson.toJson(data))
        if (!temp.renameTo(file)) {
            file.writeText(CoreJson.toJson(data))
            temp.delete()
        }
    }
}
