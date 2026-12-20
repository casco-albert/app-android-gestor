package com.example.myapplication

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument

/**
 * Helper para tablas en PDF de varias páginas (A4: 595 x 842).
 * Llama a [dibujarEncabezado] al inicio de cada página (devuelve la y donde
 * empiezan las filas), numera las páginas y abre una nueva cuando la fila no entra.
 */
class PdfPaginador(
    private val document: PdfDocument,
    private val dibujarEncabezado: (canvas: Canvas, yInicial: Float) -> Float
) {
    companion object {
        const val ANCHO = 595
        const val ALTO = 842
        const val MARGEN_SUP = 40f
        const val LIMITE_INF = 790f  // deja espacio para el pie de página
    }

    private var page: PdfDocument.Page? = null
    private var numeroPagina = 0
    private val paintPie = Paint().apply { textSize = 9f }

    lateinit var canvas: Canvas
        private set
    var y: Float = MARGEN_SUP

    /** Asegura que haya [alto] puntos libres; si no, abre una página nueva. */
    fun reservar(alto: Float) {
        if (page == null || y + alto > LIMITE_INF) nuevaPagina()
    }

    private fun nuevaPagina() {
        page?.let { cerrarPagina(it) }
        numeroPagina++
        val p = document.startPage(PdfDocument.PageInfo.Builder(ANCHO, ALTO, numeroPagina).create())
        page = p
        canvas = p.canvas
        y = dibujarEncabezado(canvas, MARGEN_SUP)
    }

    private fun cerrarPagina(p: PdfDocument.Page) {
        // PdfDocument no permite volver a una página cerrada, así que el total
        // de páginas no se conoce al dibujar: solo se imprime el número.
        canvas.drawText("Página $numeroPagina", ANCHO - 90f, ALTO - 25f, paintPie)
        document.finishPage(p)
    }

    /** Cierra la última página. Llamar una sola vez antes de writeTo(). */
    fun finalizar() {
        if (page == null) nuevaPagina() // lista vacía: al menos una página con encabezado
        page?.let { cerrarPagina(it) }
        page = null
    }
}
