package com.example.myapplication

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.myapplication.ui.RetrofitClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * Deudas manuales: cargar a un cliente una deuda sin pedido (deuda vieja, saldo inicial)
 * y eliminarla si se cargó por error. El backend solo deja eliminar la última deuda del
 * cliente y si todavía no tiene cobros.
 */
class DeudaManualFragment : Fragment() {

    private lateinit var spCliente: Spinner
    private lateinit var etMonto: EditText
    private lateinit var etConcepto: EditText
    private lateinit var btnAgregar: Button
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var tvVacio: TextView

    private val adapter = DeudaManualAdapter { confirmarEliminar(it) }
    private var clientes = listOf<Cliente>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_deuda_manual, container, false)

        spCliente  = view.findViewById(R.id.spClienteDeuda)
        etMonto    = view.findViewById(R.id.etMontoDeuda)
        etConcepto = view.findViewById(R.id.etConceptoDeuda)
        btnAgregar = view.findViewById(R.id.btnAgregarDeuda)
        swipe      = view.findViewById(R.id.swipeDeudasManuales)
        tvVacio    = view.findViewById(R.id.tvSinDeudasManuales)

        view.findViewById<RecyclerView>(R.id.rvDeudasManuales).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@DeudaManualFragment.adapter
        }

        MontoFormato.aplicarFormatoMiles(etMonto)
        btnAgregar.setOnClickListener { validarYConfirmar() }
        swipe.setOnRefreshListener { cargarDeudas() }

        cargarClientes()
        cargarDeudas()
        return view
    }

    private fun vigente() = isAdded && view != null

    private fun toast(msg: String) {
        if (vigente()) Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    // ── Clientes para el spinner ───────────────────────────────

    private fun cargarClientes() {
        RetrofitClient.api.obtenerClientes().enqueue(object : Callback<ApiResponse<List<Cliente>>> {
            override fun onResponse(
                call: Call<ApiResponse<List<Cliente>>>,
                response: Response<ApiResponse<List<Cliente>>>
            ) {
                if (!vigente()) return
                clientes = (response.body()?.data ?: emptyList()).sortedBy { it.nom.lowercase() }
                spCliente.adapter = ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_spinner_item,
                    clientes.map { it.nom }
                ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
                if (clientes.isEmpty()) toast("No se pudieron cargar los clientes")
            }

            override fun onFailure(call: Call<ApiResponse<List<Cliente>>>, t: Throwable) {
                toast("Sin conexión: ${t.message}")
            }
        })
    }

    // ── Lista de deudas manuales ───────────────────────────────

    private fun cargarDeudas() {
        swipe.isRefreshing = true
        RetrofitClient.api.getDeudasManuales().enqueue(object : Callback<ApiResponse<List<DeudaManual>>> {
            override fun onResponse(
                call: Call<ApiResponse<List<DeudaManual>>>,
                response: Response<ApiResponse<List<DeudaManual>>>
            ) {
                if (!vigente()) return
                swipe.isRefreshing = false
                if (response.isSuccessful && response.body()?.success == true) {
                    val lista = response.body()?.data ?: emptyList()
                    adapter.actualizar(lista)
                    tvVacio.visibility = if (lista.isEmpty()) View.VISIBLE else View.GONE
                } else {
                    toast(ApiErrores.mensaje(response, "Error al cargar deudas manuales"))
                }
            }

            override fun onFailure(call: Call<ApiResponse<List<DeudaManual>>>, t: Throwable) {
                if (!vigente()) return
                swipe.isRefreshing = false
                toast("Sin conexión: ${t.message}")
            }
        })
    }

    // ── Agregar ────────────────────────────────────────────────

    private fun validarYConfirmar() {
        val cliente = clientes.getOrNull(spCliente.selectedItemPosition)
        if (cliente == null) {
            toast("Elegí un cliente")
            return
        }
        val monto = MontoFormato.leer(etMonto)
        if (monto == null || monto <= 0) {
            etMonto.error = "Ingresá un monto válido"
            return
        }
        val concepto = etConcepto.text.toString().trim().ifEmpty { null }

        AlertDialog.Builder(requireContext())
            .setTitle("Agregar deuda")
            .setMessage(
                "Cliente: ${cliente.nom}\n" +
                        "Monto: ${MontoFormato.gs(monto)}\n" +
                        (concepto?.let { "Concepto: $it\n" } ?: "") +
                        "\nSe sumará al saldo pendiente del cliente."
            )
            .setPositiveButton("Agregar") { _, _ -> agregar(cliente.id, monto, concepto) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun agregar(cliId: Int, monto: Double, concepto: String?) {
        btnAgregar.isEnabled = false   // evita cargar la misma deuda dos veces
        RetrofitClient.api.crearDeudaManual(DeudaManualRequest(cliId, monto, concepto))
            .enqueue(object : Callback<ApiResponse<Any>> {
                override fun onResponse(call: Call<ApiResponse<Any>>, response: Response<ApiResponse<Any>>) {
                    if (!vigente()) return
                    btnAgregar.isEnabled = true
                    if (response.isSuccessful && response.body()?.success == true) {
                        toast("Deuda agregada ✓")
                        etMonto.setText("")
                        etConcepto.setText("")
                        cargarDeudas()
                    } else {
                        toast(ApiErrores.mensaje(response, "Error al agregar la deuda"))
                    }
                }

                override fun onFailure(call: Call<ApiResponse<Any>>, t: Throwable) {
                    if (!vigente()) return
                    btnAgregar.isEnabled = true
                    toast("Sin conexión: ${t.message}")
                }
            })
    }

    // ── Eliminar ───────────────────────────────────────────────

    private fun confirmarEliminar(deuda: DeudaManual) {
        if (!deuda.eliminable) {
            AlertDialog.Builder(requireContext())
                .setTitle("No se puede eliminar")
                .setMessage(
                    "Solo se puede eliminar la última deuda del cliente y si todavía no tiene cobros.\n\n" +
                            "Esta deuda ya tiene cobros o hay deudas más nuevas de ${deuda.nom}."
                )
                .setPositiveButton("Entendido", null)
                .show()
            return
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Eliminar deuda")
            .setMessage("¿Eliminar la deuda de ${MontoFormato.gs(deuda.monto)} de ${deuda.nom}?")
            .setPositiveButton("Eliminar") { _, _ -> eliminar(deuda) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun eliminar(deuda: DeudaManual) {
        RetrofitClient.api.eliminarDeudaManual(deuda.id).enqueue(object : Callback<ApiResponse<Any>> {
            override fun onResponse(call: Call<ApiResponse<Any>>, response: Response<ApiResponse<Any>>) {
                if (response.isSuccessful && response.body()?.success == true) {
                    toast("Deuda eliminada")
                } else {
                    toast(ApiErrores.mensaje(response, "Error al eliminar la deuda"))
                }
                if (vigente()) cargarDeudas()
            }

            override fun onFailure(call: Call<ApiResponse<Any>>, t: Throwable) {
                toast("Sin conexión: ${t.message}")
            }
        })
    }
}

class DeudaManualAdapter(
    private val onEliminar: (DeudaManual) -> Unit
) : RecyclerView.Adapter<DeudaManualAdapter.ViewHolder>() {

    private val lista = mutableListOf<DeudaManual>()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvCliente  : TextView    = view.findViewById(R.id.tvClienteDeudaManual)
        val tvDetalle  : TextView    = view.findViewById(R.id.tvDetalleDeudaManual)
        val tvMonto    : TextView    = view.findViewById(R.id.tvMontoDeudaManual)
        val btnEliminar: ImageButton = view.findViewById(R.id.btnEliminarDeudaManual)
    }

    fun actualizar(nueva: List<DeudaManual>) {
        lista.clear()
        lista.addAll(nueva)
        notifyDataSetChanged()
    }

    override fun getItemCount() = lista.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val holder = ViewHolder(
            LayoutInflater.from(parent.context).inflate(R.layout.item_deuda_manual, parent, false)
        )
        holder.btnEliminar.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onEliminar(lista[pos])
        }
        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val d = lista[position]
        holder.tvCliente.text = d.nom
        holder.tvDetalle.text = listOfNotNull(MontoFormato.fecha(d.deu_fecha), d.concepto).joinToString(" · ")
        holder.tvMonto.text = MontoFormato.gs(d.monto)
        // Las que no se pueden eliminar se ven atenuadas (al tocar se explica por qué)
        holder.btnEliminar.alpha = if (d.eliminable) 1f else 0.3f
    }
}
