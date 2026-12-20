package com.example.myapplication

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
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

class CobroClienteRecyclerFragment : Fragment() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var etBuscar: EditText
    private lateinit var tvTotal: TextView
    private lateinit var tvVacio: TextView
    private lateinit var swipe: SwipeRefreshLayout

    private var adapter: ClienteCobroAdapter? = null
    private var cargaActual = 0   // descarta respuestas de una recarga anterior

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_cobro_cliente_recyclerview, container, false)

        recyclerView = view.findViewById(R.id.rvClientes)
        etBuscar     = view.findViewById(R.id.etBuscarCliente)
        tvTotal      = view.findViewById(R.id.tvTotalDeuda)
        tvVacio      = view.findViewById(R.id.tvSinDeudas)
        swipe        = view.findViewById(R.id.swipeCobros)

        recyclerView.layoutManager = LinearLayoutManager(requireContext())
        swipe.setOnRefreshListener { cargarClientes() }

        etBuscar.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                adapter?.filtrar(s.toString())
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        cargarClientes()
        return view
    }

    /** La pantalla sigue viva (el usuario no salió mientras cargaba). */
    private fun vigente(carga: Int) = carga == cargaActual && isAdded && view != null

    private fun cargarClientes() {
        val carga = ++cargaActual
        swipe.isRefreshing = true

        RetrofitClient.api
            .getClientesConDeuda()
            .enqueue(object : Callback<ApiResponse<List<Cliente>>> {
                override fun onResponse(
                    call: Call<ApiResponse<List<Cliente>>>,
                    response: Response<ApiResponse<List<Cliente>>>
                ) {
                    if (!vigente(carga)) return
                    if (response.isSuccessful && response.body()?.success == true) {
                        cargarSaldos(carga, response.body()?.data ?: emptyList())
                    } else {
                        swipe.isRefreshing = false
                        Toast.makeText(requireContext(), "Error al cargar clientes", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onFailure(call: Call<ApiResponse<List<Cliente>>>, t: Throwable) {
                    if (!vigente(carga)) return
                    swipe.isRefreshing = false
                    Toast.makeText(requireContext(), "Sin conexión: ${t.message}", Toast.LENGTH_LONG).show()
                }
            })
    }

    /**
     * Pide el saldo de todos los clientes y muestra la lista cuando llegaron todos,
     * ya ordenada (antes la lista saltaba de lugar con cada saldo que llegaba).
     */
    private fun cargarSaldos(carga: Int, clientes: List<Cliente>) {
        val saldos = mutableMapOf<Int, Double?>()
        if (clientes.isEmpty()) {
            mostrar(clientes, saldos)
            return
        }

        var pendientes = clientes.size
        fun recibido(cliId: Int, saldo: Double?) {
            saldos[cliId] = saldo
            pendientes--
            if (pendientes == 0 && vigente(carga)) mostrar(clientes, saldos)
        }

        for (cliente in clientes) {
            RetrofitClient.api
                .getSaldoCliente(cliente.id)
                .enqueue(object : Callback<SaldoResponse> {
                    override fun onResponse(call: Call<SaldoResponse>, response: Response<SaldoResponse>) {
                        recibido(cliente.id, if (response.isSuccessful) response.body()?.saldo else null)
                    }
                    override fun onFailure(call: Call<SaldoResponse>, t: Throwable) {
                        recibido(cliente.id, null)
                    }
                })
        }
    }

    private fun mostrar(clientes: List<Cliente>, saldos: Map<Int, Double?>) {
        swipe.isRefreshing = false

        adapter = ClienteCobroAdapter(clientes, saldos) { total, cantidad ->
            if (view == null) return@ClienteCobroAdapter
            tvTotal.text = "Deuda total: ${MontoFormato.gs(total)}  ·  $cantidad clientes"
            tvVacio.visibility = if (cantidad == 0) View.VISIBLE else View.GONE
        }
        recyclerView.adapter = adapter
        adapter?.filtrar(etBuscar.text.toString())

        val sinSaldo = saldos.values.count { it == null }
        if (sinSaldo > 0) {
            Toast.makeText(
                requireContext(),
                "No se pudo cargar el saldo de $sinSaldo cliente(s). Deslizá hacia abajo para reintentar",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
