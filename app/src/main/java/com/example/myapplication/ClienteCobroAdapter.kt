package com.example.myapplication

import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.example.myapplication.ui.RetrofitClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * Lista de clientes con deuda para registrar cobros.
 *
 * Los saldos llegan ya cargados desde el fragment ([saldosIniciales]); un saldo null
 * significa que no se pudo consultar, y ese cliente no se puede cobrar hasta recargar.
 * [onCambio] avisa al fragment del total adeudado y la cantidad de clientes, para el resumen.
 */
class ClienteCobroAdapter(
    clientes: List<Cliente>,
    saldosIniciales: Map<Int, Double?>,
    private val onCambio: (totalDeuda: Double, cantidadClientes: Int) -> Unit
) : RecyclerView.Adapter<ClienteCobroAdapter.ViewHolder>() {

    private val saldos = saldosIniciales.toMutableMap()

    // Clientes con saldo pendiente (o desconocido); los de saldo 0 no se muestran
    private val listaOriginal = clientes
        .filter { saldos[it.id]?.let { s -> s > 0 } ?: true }
        .toMutableList()
    private val visibles = mutableListOf<Cliente>()

    private val expandidos = mutableSetOf<Int>()
    private val enProceso = mutableSetOf<Int>()   // evita registrar el mismo cobro dos veces
    private var filtro = ""
    private lateinit var appContext: Context

    init {
        ordenarYFiltrar()
    }

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvNombre      : TextView     = view.findViewById(R.id.tvNombreCliente)
        val tvDeuda       : TextView     = view.findViewById(R.id.tvDeudaCliente)
        val ivFlecha      : ImageView    = view.findViewById(R.id.ivFlecha)
        val layoutHeader  : LinearLayout = view.findViewById(R.id.layoutClienteHeader)
        val layoutCobro   : LinearLayout = view.findViewById(R.id.layoutCobro)
        val etMonto       : EditText     = view.findViewById(R.id.etMontoCobro)
        val btnCobrarTodo : Button       = view.findViewById(R.id.btnCobrarTodo)
        val btnCobrar     : ImageButton  = view.findViewById(R.id.btnCobrar)
        var clienteId     : Int          = -1   // cliente mostrado, para limpiar el monto al reciclar
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        appContext = recyclerView.context.applicationContext
    }

    override fun getItemCount() = visibles.size

    // ── Listeners una sola vez por vista (no en cada bind) ─────
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_cliente_cobro, parent, false)
        val holder = ViewHolder(view)

        MontoFormato.aplicarFormatoMiles(holder.etMonto)

        holder.layoutHeader.setOnClickListener {
            val cliente = clienteDe(holder) ?: return@setOnClickListener
            if (!expandidos.remove(cliente.id)) expandidos.add(cliente.id)
            holder.etMonto.setText("")
            holder.etMonto.error = null
            notifyItemChanged(holder.bindingAdapterPosition)
        }

        holder.btnCobrarTodo.setOnClickListener {
            val cliente = clienteDe(holder) ?: return@setOnClickListener
            val saldo = saldos[cliente.id] ?: return@setOnClickListener
            holder.etMonto.setText(saldo.toLong().toString())   // el formateador agrega los puntos
            holder.etMonto.error = null
        }

        holder.btnCobrar.setOnClickListener {
            val cliente = clienteDe(holder) ?: return@setOnClickListener
            validarYConfirmar(holder, cliente)
        }

        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val cliente = visibles[position]
        val expandido = expandidos.contains(cliente.id)
        val procesando = enProceso.contains(cliente.id)

        if (holder.clienteId != cliente.id) {
            holder.etMonto.setText("")
            holder.etMonto.error = null
            holder.clienteId = cliente.id
        }

        holder.tvNombre.text = cliente.nom
        mostrarSaldo(holder.tvDeuda, saldos[cliente.id], procesando)

        holder.layoutCobro.visibility = if (expandido) View.VISIBLE else View.GONE
        holder.ivFlecha.rotation = if (expandido) 180f else 0f

        holder.btnCobrar.isEnabled = !procesando
        holder.btnCobrar.alpha = if (procesando) 0.4f else 1f
        holder.btnCobrarTodo.isEnabled = !procesando && saldos[cliente.id] != null
    }

    private fun clienteDe(holder: ViewHolder): Cliente? {
        val pos = holder.bindingAdapterPosition
        return if (pos == RecyclerView.NO_POSITION) null else visibles[pos]
    }

    private fun mostrarSaldo(tv: TextView, saldo: Double?, procesando: Boolean) {
        when {
            procesando -> {
                tv.text = "Procesando..."
                tv.setTextColor(Color.GRAY)
            }
            saldo == null -> {
                tv.text = "Saldo no disponible"
                tv.setTextColor(Color.GRAY)
            }
            else -> {
                tv.text = MontoFormato.gs(saldo)
                tv.setTextColor(
                    when {
                        saldo <= 0     -> Color.parseColor("#2E7D32")
                        saldo > 999000 -> Color.parseColor("#D32F2F")
                        else           -> Color.parseColor("#E65100")
                    }
                )
            }
        }
    }

    // ── Validación y confirmación ──────────────────────────────

    private fun validarYConfirmar(holder: ViewHolder, cliente: Cliente) {
        val deudaActual = saldos[cliente.id]
        if (deudaActual == null) {
            holder.etMonto.error = "No se pudo cargar el saldo. Deslizá hacia abajo para recargar"
            return
        }

        val monto = MontoFormato.leer(holder.etMonto)
        when {
            monto == null -> {
                holder.etMonto.error = "Ingresá un monto"
                return
            }
            monto <= 0 -> {
                holder.etMonto.error = "Monto inválido"
                return
            }
            monto > deudaActual -> {
                holder.etMonto.error = "Supera la deuda pendiente"
                return
            }
        }

        AlertDialog.Builder(holder.itemView.context)
            .setTitle("Confirmar cobro")
            .setMessage(
                "Cliente: ${cliente.nom}\n" +
                        "Monto a cobrar: ${MontoFormato.gs(monto!!)}\n" +
                        "Deuda pendiente: ${MontoFormato.gs(deudaActual)}\n" +
                        "Saldo después del cobro: ${MontoFormato.gs(deudaActual - monto)}\n\n" +
                        "¿Confirmás el cobro?"
            )
            .setPositiveButton("Confirmar") { _, _ -> registrarCobro(cliente.id, monto) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ── API: registrar cobro ───────────────────────────────────

    private fun registrarCobro(cliId: Int, monto: Double) {
        if (!enProceso.add(cliId)) return   // ya hay un cobro en curso para este cliente
        notificarCliente(cliId)

        RetrofitClient.api
            .registrarCobro(CobroRequest(cli_id = cliId, monto = monto))
            .enqueue(object : Callback<ApiResponse<CobroResponse>> {
                override fun onResponse(
                    call: Call<ApiResponse<CobroResponse>>,
                    response: Response<ApiResponse<CobroResponse>>
                ) {
                    if (response.isSuccessful && response.body()?.success == true) {
                        toast("Cobro registrado ✓")
                        expandidos.remove(cliId)
                        recargarSaldo(cliId)
                    } else {
                        enProceso.remove(cliId)
                        notificarCliente(cliId)
                        toast(ApiErrores.mensaje(response, "Error al registrar cobro"))
                    }
                }

                override fun onFailure(call: Call<ApiResponse<CobroResponse>>, t: Throwable) {
                    enProceso.remove(cliId)
                    notificarCliente(cliId)
                    toast("Sin conexión: ${t.message}")
                }
            })
    }

    /** Vuelve a pedir el saldo real al backend después de un cobro. */
    private fun recargarSaldo(cliId: Int) {
        RetrofitClient.api
            .getSaldoCliente(cliId)
            .enqueue(object : Callback<SaldoResponse> {
                override fun onResponse(call: Call<SaldoResponse>, response: Response<SaldoResponse>) {
                    terminar(if (response.isSuccessful) response.body()?.saldo else null)
                }
                override fun onFailure(call: Call<SaldoResponse>, t: Throwable) {
                    terminar(null)
                }

                private fun terminar(nuevoSaldo: Double?) {
                    enProceso.remove(cliId)
                    saldos[cliId] = nuevoSaldo
                    if (nuevoSaldo != null && nuevoSaldo <= 0) {
                        // Deuda saldada: sale de la lista (también de la lista sin filtrar)
                        listaOriginal.removeAll { it.id == cliId }
                        toast("Deuda saldada ✓")
                    }
                    ordenarYFiltrar()
                }
            })
    }

    // ── Filtro y orden ─────────────────────────────────────────

    fun filtrar(texto: String) {
        filtro = texto
        ordenarYFiltrar()
    }

    fun totalDeuda(): Double = listaOriginal.sumOf { saldos[it.id] ?: 0.0 }

    private fun ordenarYFiltrar() {
        listaOriginal.sortByDescending { saldos[it.id] ?: 0.0 }
        visibles.clear()
        visibles.addAll(listaOriginal.filter { it.nom.contains(filtro, ignoreCase = true) })
        notifyDataSetChanged()
        onCambio(totalDeuda(), listaOriginal.size)
    }

    private fun notificarCliente(cliId: Int) {
        val idx = visibles.indexOfFirst { it.id == cliId }
        if (idx != -1) notifyItemChanged(idx)
    }

    private fun toast(msg: String) {
        if (::appContext.isInitialized) Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
    }
}
