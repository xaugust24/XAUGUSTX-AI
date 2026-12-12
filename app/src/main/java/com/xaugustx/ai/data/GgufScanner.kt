package com.xaugustx.ai.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** Un .gguf de MediaStore con su Uri (para vias del sistema al moverlo). */
data class MediaStoreHit(
    val file: File,
    val uri: Uri?,
)

/** Resultado de una consulta a MediaStore: hallazgos y, si degrada, el motivo. */
data class MediaStoreScan(
    val hits: List<MediaStoreHit> = emptyList(),
    val degradedReason: String? = null,
)

/**
 * Fuentes de autodeteccion de .gguf (sin permisos amplios):
 * 1. La carpeta privada de modelos de la app (`files/models`) y la carpeta
 *    externa PROPIA de la app (`getExternalFilesDir`): ninguna necesita
 *    permiso en Android moderno (son del propio espacio de la app).
 * 2. MediaStore.Files del volumen externo buscando `%.gguf`: solo aflora
 *    lo que el sistema tiene indexado y accesible para la app. Con
 *    almacenamiento con ambito (scoped storage) lo demas NO es visible:
 *    para eso esta el importador SAF manual. Nunca se pide
 *    MANAGE_EXTERNAL_STORAGE.
 */
object GgufScanner {

    private const val MAX_OWN_FILES = 500

    /** .gguf de las carpetas propias, sin duplicados por ruta canonica. */
    fun ownFolderFiles(context: Context): List<Pair<File, DiscoveryOrigin>> {
        val seen = LinkedHashMap<String, Pair<File, DiscoveryOrigin>>()
        fun add(file: File, origin: DiscoveryOrigin) {
            if (seen.size >= MAX_OWN_FILES) return
            if (!file.isFile || file.length() <= 0L || !GgufDiscovery.isGgufName(file.name)) return
            val key = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
            seen.putIfAbsent(key, file to origin)
        }

        // (a) Privada: solo el primer nivel de files/models (ahi viven los instalados).
        val privateDir = File(context.filesDir, "models")
        privateDir.listFiles()?.forEach { add(it, DiscoveryOrigin.OWN_PRIVATE) }

        // (a) Externa propia: Android/data/<pkg>/files/** con profundidad limitada.
        val externalRoots = runCatching { context.getExternalFilesDirs(null) }
            .getOrDefault(emptyArray())
        for (root in externalRoots) {
            if (root == null) continue
            runCatching {
                root.walkTopDown()
                    .maxDepth(3)
                    .filter { it.isFile }
                    .forEach { add(it, DiscoveryOrigin.OWN_EXTERNAL) }
            }
        }
        return seen.values.toList()
    }

    /**
     * .gguf indexados por MediaStore. Si la consulta no es posible
     * (permiso denegado en API <= 32, SecurityException en API 33+,
     * proveedor no disponible...) devuelve lista vacia + motivo legible
     * para mostrar en la UI; las carpetas propias y el SAF siguen.
     */
    fun mediaStoreFiles(context: Context): MediaStoreScan {
        return try {
            val collection = if (Build.VERSION.SDK_INT >= 29) {
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                // Uri historica de la coleccion externa de archivos (pre-API 29).
                Uri.parse("content://media/external/file")
            }
            val useRelativePath = Build.VERSION.SDK_INT >= 29
            val projection = if (useRelativePath) {
                arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.SIZE,
                    MediaStore.Files.FileColumns.RELATIVE_PATH,
                )
            } else {
                @Suppress("DEPRECATION")
                arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.SIZE,
                    MediaStore.Files.FileColumns.DATA,
                )
            }
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
            val hits = mutableListOf<MediaStoreHit>()
            context.contentResolver.query(
                collection,
                projection,
                selection,
                arrayOf("%.gguf"),
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val relIdx = if (useRelativePath) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataIdx = if (!useRelativePath) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                } else -1
                val storageRoot = Environment.getExternalStorageDirectory()
                while (cursor.moveToNext()) {
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    if (name.isNullOrBlank() || !GgufDiscovery.isGgufName(name)) continue
                    val absolutePath = if (useRelativePath) {
                        val rel = if (relIdx >= 0) cursor.getString(relIdx) ?: "" else ""
                        File(storageRoot, rel).absolutePath + File.separator + name
                    } else if (dataIdx >= 0) {
                        cursor.getString(dataIdx) ?: continue
                    } else continue
                    val f = File(absolutePath)
                    if (f.isFile && f.length() > 0L) {
                        val uri = if (idIdx >= 0) {
                            runCatching { ContentUris.withAppendedId(collection, cursor.getLong(idIdx)) }.getOrNull()
                        } else null
                        hits += MediaStoreHit(f, uri)
                    }
                }
            } ?: return MediaStoreScan(degradedReason = "MediaStore no devolvio resultados legibles")
            MediaStoreScan(hits)
        } catch (e: SecurityException) {
            MediaStoreScan(
                degradedReason = "sin permiso de lectura para MediaStore (${e.message ?: "SecurityException"})"
            )
        } catch (e: Exception) {
            MediaStoreScan(
                degradedReason = "MediaStore no disponible (${e.javaClass.simpleName}: ${e.message})"
            )
        }
    }
}
