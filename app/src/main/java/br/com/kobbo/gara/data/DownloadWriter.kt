package br.com.kobbo.gara.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream

/** Grava um download na pasta Downloads do aparelho e devolve o endereço do arquivo e o tamanho. */
object DownloadWriter {

    fun write(context: Context, name: String, mime: String?, input: InputStream): Pair<Uri, Long> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeToMediaStore(context, name, mime, input)
        } else {
            writeToAppFolder(context, name, input)
        }

    private fun writeToMediaStore(context: Context, name: String, mime: String?, input: InputStream): Pair<Uri, Long> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) error("MediaStore.Downloads precisa do Android 10")
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            if (mime != null) put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("Não foi possível criar o arquivo")
        try {
            val size = resolver.openOutputStream(uri)!!.use { out -> input.use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            return uri to size
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    // Android 8 e 9: pasta Download do próprio app, sem pedir permissão de armazenamento.
    private fun writeToAppFolder(context: Context, name: String, input: InputStream): Pair<Uri, Long> {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        dir.mkdirs()
        val file = uniqueFile(dir, name)
        val size = file.outputStream().use { out -> input.use { it.copyTo(out) } }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file) to size
    }

    private fun uniqueFile(dir: File, name: String): File {
        var file = File(dir, name)
        var n = 1
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        while (file.exists()) {
            file = File(dir, "$base ($n)$ext")
            n++
        }
        return file
    }
}
