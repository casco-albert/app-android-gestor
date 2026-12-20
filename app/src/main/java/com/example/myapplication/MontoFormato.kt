package com.example.myapplication

import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Formato de montos en guaraníes (separador de miles "."), compartido por las pantallas de cobro. */
object MontoFormato {

    private val miles = DecimalFormat("#,###", DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = '.'
    })

    /** 150000.0 -> "150.000" */
    fun formatear(monto: Double): String = miles.format(monto)

    /** 150000.0 -> "Gs. 150.000" */
    fun gs(monto: Double): String = "Gs. ${formatear(monto)}"

    /** Lee "150.000" de un EditText como 150000.0; null si está vacío o no es número. */
    fun leer(editText: EditText): Double? =
        editText.text.toString().replace("[^\\d]".toRegex(), "").toDoubleOrNull()

    /**
     * Formatea con miles mientras se escribe. Llamar UNA sola vez por EditText
     * (por ejemplo en onCreateViewHolder, no en onBindViewHolder).
     */
    fun aplicarFormatoMiles(editText: EditText) {
        editText.addTextChangedListener(object : TextWatcher {
            private var actual = ""
            override fun afterTextChanged(s: Editable?) {
                val texto = s.toString()
                if (texto == actual) return
                val limpio = texto.replace("[^\\d]".toRegex(), "")
                actual = if (limpio.isEmpty()) "" else miles.format(limpio.toLong())
                editText.removeTextChangedListener(this)
                editText.setText(actual)
                editText.setSelection(actual.length)
                editText.addTextChangedListener(this)
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    /** El backend guarda fechas como timestamp Unix en segundos ("1734700000"). */
    fun fecha(valor: String): String = try {
        if (valor.isNotEmpty() && valor.all { it.isDigit() }) {
            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(valor.toLong() * 1000))
        } else valor
    } catch (e: Exception) {
        valor
    }
}
