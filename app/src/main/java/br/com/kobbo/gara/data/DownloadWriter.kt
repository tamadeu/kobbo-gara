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
import java.io.OutputStream

/** Grava um download na pasta Downloads do aparelho e devolve o endereço do arquivo e o tamanho. */
object DownloadWriter {

    /** @param onProgress chamado com o total de bytes já gravados. */
    fun write(
        context: Context,
        name: String,
        mime: String?,
        input: InputStream,
        onProgress: (Long) -> Unit = {},
    ): Pair<Uri, Long> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeToMediaStore(context, name, mime, input, onProgress)
        } else {
            writeToAppFolder(context, name, input, onProgress)
        }

    private fun copy(input: InputStream, out: OutputStream, onProgress: (Long) -> Unit): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            total += read
            onProgress(total)
        }
        return total
    }

    private fun writeToMediaStore(
        context: Context,
        name: String,
        mime: String?,
        input: InputStream,
        onProgress: (Long) -> Unit,
    ): Pair<Uri, Long> {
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
            val size = resolver.openOutputStream(uri)!!.use { out -> input.use { copy(it, out, onProgress) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            return uri to size
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    // Android 8 e 9: pasta Download do próprio app, sem pedir permissão de armazenamento.
    private fun writeToAppFolder(
        context: Context,
        name: String,
        input: InputStream,
        onProgress: (Long) -> Unit,
    ): Pair<Uri, Long> {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        dir.mkdirs()
        val file = uniqueFile(dir, name)
        val size = file.outputStream().use { out -> input.use { copy(it, out, onProgress) } }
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
