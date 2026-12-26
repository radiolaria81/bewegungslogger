package de.radiolaria.bewegungslogger

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

/**
 * Schreibt Datensätze stundenweise in interne Dateien und kopiert abgeschlossene
 * Stunden in den gewählten Ordner. Eine exportierte Datei wird nie wieder verändert.
 * Dateiname mit UTC-Versatz, damit die doppelte Stunde bei der Zeitumstellung eindeutig bleibt:
 *   bewegung_2026-10-17_14+0200.jsonl
 */
class Recorder(private val ctx: Context) {

    val dir = File(ctx.filesDir, "pending").apply { mkdirs() }
    private val nameFmt = SimpleDateFormat("yyyy-MM-dd_HHZ", Locale.US)

    fun fileNameFor(ms: Long) = "bewegung_" + nameFmt.format(Date(ms)) + ".jsonl"

    /** Stundendateien (.jsonl) und abgeschlossene Kalibrier-Aufzeichnungen (.csv). */
    private fun exportierbar(f: File) = f.name.endsWith(".jsonl") || f.name.endsWith(".csv")

    fun append(nowMs: Long, line: String) {
        File(dir, fileNameFor(nowMs)).appendText(line + "\n")
    }

    fun pendingCount(nowMs: Long): Int {
        val cur = fileNameFor(nowMs)
        return dir.listFiles()?.count { exportierbar(it) && it.name != cur } ?: 0
    }

    /**
     * Sofort-Export: Die laufende Stunde wird als Teildatei abgeschlossen
     * (bewegung_..._HH+0200_teil-HHmmss.jsonl; mit Sekunden, sonst gälte die zweite Teildatei derselben Minute als schon exportiert) und mit allen abgeschlossenen Stunden exportiert.
     * Spätere Datensätze derselben Stunde landen in der normalen Stundendatei.
     */
    fun exportNow(nowMs: Long): Int {
        val cur = File(dir, fileNameFor(nowMs))
        if (cur.exists() && Prefs.treeUri(ctx) != null) {
            val base = cur.name.removeSuffix(".jsonl") + "_teil-" + SimpleDateFormat("HHmmss", Locale.US).format(Date(nowMs))
            var target = File(dir, "$base.jsonl")
            var i = 2
            while (target.exists()) target = File(dir, "$base-${i++}.jsonl")
            cur.renameTo(target)
        }
        return exportCompleted(nowMs)
    }

    /**
     * Exportiert alle abgeschlossenen Stunden.
     * @return Anzahl exportierter Dateien; -1 = kein Ordner gewählt.
     */
    fun exportCompleted(nowMs: Long): Int {
        val tree = Prefs.treeUri(ctx) ?: return -1
        val cur = fileNameFor(nowMs)
        val files = dir.listFiles()
            ?.filter { exportierbar(it) && it.name != cur }
            ?.sortedBy { it.name }
            ?: return 0
        if (files.isEmpty()) return 0

        val cr = ctx.contentResolver
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, parentId)
        val existing = childNames(tree, parentId)
        var count = 0
        for (f in files) {
            if (f.name !in existing) {
                // octet-stream, damit der Anbieter keine Endung anhängt
                val doc: Uri = DocumentsContract.createDocument(cr, parent, "application/octet-stream", f.name)
                    ?: break
                try {
                    val out = cr.openOutputStream(doc) ?: throw IllegalStateException("kein Ausgabestrom")
                    out.use { o -> f.inputStream().use { it.copyTo(o) } }
                } catch (e: Exception) {
                    // Halbe Datei nicht liegen lassen, beim nächsten Mal erneut versuchen
                    runCatching { DocumentsContract.deleteDocument(cr, doc) }
                    throw e
                }
            }
            f.delete()
            count++
        }
        return count
    }

    /**
     * Löscht im Zielordner eigene Dateien, die älter als Aufraeumen.AUFBEWAHREN_TAGE sind.
     * @return Anzahl gelöschter Dateien
     */
    fun alteLoeschen(heute: LocalDate): Int {
        val tree = Prefs.treeUri(ctx) ?: return 0
        val cr = ctx.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val alt = ArrayList<Uri>()
        cr.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (Aufraeumen.istAlt(name, heute)) alt += DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        return alt.count { runCatching { DocumentsContract.deleteDocument(cr, it) }.getOrDefault(false) }
    }

    private fun childNames(tree: Uri, parentId: String): Set<String> {
        val out = HashSet<String>()
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        ctx.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> while (c.moveToNext()) out += c.getString(0) }
        return out
    }
}
