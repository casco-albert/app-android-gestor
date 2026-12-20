package com.example.myapplication

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import java.io.OutputStreamWriter
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.*
import java.text.DecimalFormatSymbols
object ExportUtils {

    // =========================
    // 🔹 Funciones de formateo
    // =========================
    private fun formatearFecha(fecha: String): String {
        return try {
            if (fecha.all { it.isDigit() }) {
                val timestamp = fecha.toLong()
                val formato = SimpleDateFormat("dd/MM", Locale.getDefault())
                formato.format(Date(timestamp * 1000))  // ← * 1000
            } else {
                val formatoEntrada = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val formatoSalida = SimpleDateFormat("dd/MM", Locale.getDefault())
                formatoSalida.format(formatoEntrada.parse(fecha)!!)
            }
        } catch (e: Exception) {
            fecha
        }
    }
    val symbols = DecimalFormatSymbols(Locale("es", "PY")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    private fun formatearNumero(numero: Double): String {
        val formato = DecimalFormat("#,###.0", symbols)
        return formato.format(numero)
    }

    fun exportarCSVDeuda(context: Context, lista: List<DeudaCliente>) {

        val fileName = "deudas_${System.currentTimeMillis()}.csv"

        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }

        val uri = resolver.insert(MediaStore.Files.getContentUri("external"), contentValues)

        uri?.let {
            resolver.openOutputStream(it)?.use { output ->

                val writer = OutputStreamWriter(output)

                // Encabezado CORREGIDO
                writer.append("Cliente;Fecha;Cantidad;Saldo Anterior;Pagos;Total\n")

                for (item in lista) {
                    // CSV — línea del for
                    writer.append(
                        "${item.cliente};" +
                                "${formatearFecha(item.deuFecha)};" +
                                "${item.deuCantidad};" +          //
                                "${formatearNumero(item.saldoAnterior)};" +
                                "${formatearNumero(item.montoCobro)};" +
                                "${formatearNumero(item.totalDeuda)}\n"
                    )
                }
                writer.flush()
                writer.close()

                Toast.makeText(context, "CSV guardado en Descargas", Toast.LENGTH_LONG).show()
                compartirArchivo(context, it)
            }
        }
    }
    // =========================
    // ✅ EXPORTAR PDF
    // =========================
    fun exportarPDFDeuda(context: Context, lista: List<DeudaCliente>) {

        val fileName = "deudas_${System.currentTimeMillis()}.pdf"

        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }

        val uri = resolver.insert(MediaStore.Files.getContentUri("external"), contentValues)

        uri?.let {

            val outputStream = resolver.openOutputStream(it)
            val document = PdfDocument()

            val paintTitulo = Paint().apply { textSize = 16f; isFakeBoldText = true }
            val paintBold = Paint().apply { textSize = 10f; isFakeBoldText = true }
            val paint = Paint().apply { textSize = 10f }

            // Título y encabezados, repetidos en cada página
            val pag = PdfPaginador(document) { canvas, yInicial ->
                var y = yInicial
                canvas.drawText("Reporte de Deudas", 40f, y, paintTitulo)
                y += 30f
                canvas.drawText("Cliente", 40f, y, paintBold)
                canvas.drawText("Fecha", 150f, y, paintBold)
                canvas.drawText("Cantidad", 230f, y, paintBold)
                canvas.drawText("Saldo Ant.", 300f, y, paintBold)
                canvas.drawText("Pagos", 380f, y, paintBold)
                canvas.drawText("Total", 460f, y, paintBold)
                y + 20f
            }

            // Datos
            for (item in lista) {
                pag.reservar(20f)
                pag.canvas.drawText(item.cliente, 40f, pag.y, paint)
                pag.canvas.drawText(formatearFecha(item.deuFecha), 150f, pag.y, paint)
                pag.canvas.drawText(item.deuCantidad.toString(), 230f, pag.y, paint)
                pag.canvas.drawText(formatearNumero(item.saldoAnterior), 300f, pag.y, paint)
                pag.canvas.drawText(formatearNumero(item.totalDeuda), 460f, pag.y, paint)
                pag.y += 20f
            }

            pag.finalizar()
            document.writeTo(outputStream)
            document.close()
            outputStream?.close()

            Toast.makeText(context, "PDF guardado en Descargas", Toast.LENGTH_LONG).show()
            compartirArchivo(context, it)
        }
    } // =========================
    // ✅ COMPARTIR ARCHIVO
    // =========================
    private fun compartirArchivo(context: Context, uri: Uri) {

        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "*/*"
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        context.startActivity(
            Intent.createChooser(intent, "Compartir archivo")
        )
    }
}