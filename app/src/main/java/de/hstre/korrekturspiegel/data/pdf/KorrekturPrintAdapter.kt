package de.hstre.korrekturspiegel.data.pdf

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.pdf.PrintedPdfDocument
import de.hstre.korrekturspiegel.domain.model.OcrPage
import de.hstre.korrekturspiegel.domain.pdf.PrintGeometry
import java.io.FileOutputStream

/**
 * Anbindung an das Android-Druckgeruest.
 *
 * Wichtig: die Seitenraender kommen vom Drucksystem, nicht von uns. In
 * [onLayout] liefert Android die tatsaechlichen [PrintAttributes]; daraus wird
 * die Geometrie gebildet und das Layout **neu** berechnet. Nur so stimmen die
 * Zeilenbaender auch dann, wenn der Nutzer im Druckdialog andere Raender oder
 * ein anderes Format waehlt.
 */
class KorrekturPrintAdapter(
    private val context: Context,
    private val page: OcrPage,
    private val corrections: Map<String, String> = emptyMap(),
    private val footerText: String? = null,
    private val writer: KorrekturPdfWriter = KorrekturPdfWriter(),
    private val documentName: String = DEFAULT_DOCUMENT_NAME,
) : PrintDocumentAdapter() {

    private var printAttributes: PrintAttributes? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        printAttributes = newAttributes

        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }

        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()
        // Der Inhalt aendert sich nie zwischen zwei Aufrufen, deshalb true nur,
        // wenn sich die Attribute geaendert haben.
        callback.onLayoutFinished(info, oldAttributes != newAttributes)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val attributes = printAttributes
        if (attributes == null) {
            callback.onWriteFailed("Die Druckeinstellungen sind nicht bekannt.")
            return
        }

        val document = PrintedPdfDocument(context, attributes)
        try {
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }

            // Masse und Inhaltsbereich kommen vom Drucksystem, nicht von uns.
            val content = document.pageContentRect
            val geometry = PrintGeometry(
                pageWidthPt = document.pageWidth.toFloat(),
                pageHeightPt = document.pageHeight.toFloat(),
                contentLeftPt = content.left.toFloat(),
                contentTopPt = content.top.toFloat(),
                contentRightPt = content.right.toFloat(),
                contentBottomPt = content.bottom.toFloat(),
            )
            val pdfPage = document.startPage(0)
            val layout = writer.layout(
                page = page,
                geometry = geometry,
                corrections = corrections,
                footerText = footerText,
            )
            PdfPageRenderer().draw(pdfPage.canvas, layout)
            document.finishPage(pdfPage)

            FileOutputStream(destination.fileDescriptor).use { document.writeTo(it) }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (error: Exception) {
            callback.onWriteFailed(error.message ?: "Das PDF konnte nicht erzeugt werden.")
        } finally {
            document.close()
        }
    }

    companion object {
        const val DEFAULT_DOCUMENT_NAME = "Korrekturspiegel"
    }
}
