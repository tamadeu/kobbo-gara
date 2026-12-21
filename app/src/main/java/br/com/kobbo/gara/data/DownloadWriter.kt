package br.com.kobbo.gara.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream

/**
 * Arquivos de download. O arquivo é criado antes de começar e gravado em partes, para que
 * um download pausado continue de onde parou.
 *
 * Android 10 ou mais novo: pasta Downloads do aparelho (MediaStore).
 * Android 8 e 9: pasta Download do próprio app, sem pedir permissão de armazenamento.
 */
object DownloadWriter {

    /** Cria o arquivo vazio e devolve o endereço dele. */
    fun create(context: Context, name: String, mime: String?): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                if (mime != null) put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Não foi possível criar o arquivo")
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            dir.mkdirs()
            val file = uniqueFile(dir, name).apply { createNewFile() }
            FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        }

    /**
     * Grava [input] no arquivo. Com [start] maior que zero, continua a partir dali (modo de
     * acréscimo); com zero, recomeça do início. Devolve o total de bytes do arquivo.
     * [onProgress] recebe o total gravado até o momento e pode lançar exceção para parar.
     */
    fun write(context: Context, uri: Uri, input: InputStream, start: Long, onProgress: (Long) -> Unit): Long {
        val mode = if (start > 0) "wa" else "wt"
        val out = context.contentResolver.openOutputStream(uri, mode) ?: error("Não foi possível abrir o arquivo")
        var total = start
        out.use {
            input.use {
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    total += read
                    onProgress(total)
                }
            }
        }
        return total
    }

    /** Download completo: o arquivo aparece para os outros apps. */
    fun finish(context: Context, uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                null,
                null,
            )
        }
    }

    fun delete(context: Context, uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    fun sizeOf(context: Context, uri: Uri): Long = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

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
