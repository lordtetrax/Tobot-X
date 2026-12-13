package com.tobot.x.core

import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Zihin çekirdeği zip dosyası: manifest.json + core.json + okunur bir açıklama.
 * Ham sohbet geçmişi ve API anahtarı dosyaya girmez.
 */
object CoreZip {
    const val MANIFEST = "manifest.json"
    const val CORE = "core.json"
    const val README = "OKU.txt"

    /** Zip'ten okunacak her dosyanın en fazla boyutu (zip bombasına karşı). */
    private const val MAX_ENTRY = 3_000_000

    fun fileName(core: CoreData, day: String): String = "x-zihin-cekirdegi-$day.zip"

    fun pack(core: CoreData, now: Long): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val manifest = JSONObject().put("format", Core.ZIP_FORMAT).put("version", Core.ZIP_VERSION)
                .put("app", Core.NAME).put("coreId", core.id).put("exported", now)
            put(zip, MANIFEST, manifest.toString())
            put(zip, CORE, CoreJson.toJson(core))
            put(
                zip, README,
                "Bu dosya ${core.name} adlı Tobot'un Zihin Çekirdeğidir (${core.id}).\n" +
                    "İçinde hafıza, kişilik, özetler ve çekirdeğin rengi vardır.\n" +
                    "Ham sohbetler ve API anahtarı dosyaya girmez.\n" +
                    "Geri yüklemek için X > Ayarlar > Zihin Çekirdeği > Zihin Çekirdeğini yükle.\n",
            )
        }
        return out.toByteArray()
    }

    private fun put(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    /** Geçerli bir zihin çekirdeği zip'inden çekirdeği okur; değilse null. */
    fun unpack(bytes: ByteArray): CoreData? {
        return try {
            var manifest: String? = null
            var core: String? = null
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    if (entry.isDirectory || (name != MANIFEST && name != CORE)) continue
                    val text = readCapped(zip) ?: return null
                    if (name == MANIFEST) manifest = text else core = text
                }
            }
            val head = JSONObject(manifest ?: return null)
            if (head.optString("format") != Core.ZIP_FORMAT) return null
            if (head.optInt("version") > Core.ZIP_VERSION) return null
            CoreJson.fromJson(core ?: return null)
        } catch (e: Exception) {
            null
        }
    }

    private fun readCapped(zip: ZipInputStream): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = zip.read(buffer)
            if (count < 0) break
            out.write(buffer, 0, count)
            if (out.size() > MAX_ENTRY) return null
        }
        return out.toString("UTF-8")
    }
}
