package com.example.myapplication

import android.graphics.Color
import android.os.Bundle
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.myapplication.ui.RetrofitClient
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * Gestión de usuarios (solo admin): crear, editar nombre/correo/rol/activo/contraseña y eliminar.
 * El backend impide que un admin se desactive, se quite el rol o se elimine a sí mismo,
 * y que quede sin ningún admin activo; esos errores se muestran tal cual llegan.
 */
class UsuariosFragment : Fragment() {

    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var tvVacio: TextView
    private val adapter = UsuarioAdapter(
        onEditar = { mostrarDialogo(it) },
        onEliminar = { confirmarEliminar(it) }
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_usuarios, container, false)

        swipe = view.findViewById(R.id.swipeUsuarios)
        tvVacio = view.findViewById(R.id.tvSinUsuarios)
        view.findViewById<RecyclerView>(R.id.rvUsuarios).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@UsuariosFragment.adapter
        }

        swipe.setOnRefreshListener { cargar() }
        view.findViewById<View>(R.id.btnNuevoUsuario).setOnClickListener { mostrarDialogo(null) }

        cargar()
        return view
    }

    private fun vigente() = isAdded && view != null

    private fun toast(msg: String) {
        if (vigente()) Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    private fun cargar() {
        swipe.isRefreshing = true
        RetrofitClient.api.getUsuarios().enqueue(object : Callback<ApiResponse<List<UsuarioApp>>> {
            override fun onResponse(call: Call<ApiResponse<List<UsuarioApp>>>, response: Response<ApiResponse<List<UsuarioApp>>>) {
                if (!vigente()) return
                swipe.isRefreshing = false
                if (response.isSuccessful) {
                    val lista = response.body()?.data ?: emptyList()
                    adapter.actualizar(lista)
                    tvVacio.visibility = if (lista.isEmpty()) View.VISIBLE else View.GONE
                } else {
                    toast(ApiErrores.mensaje(response, "No se pudieron cargar los usuarios"))
                }
            }
            override fun onFailure(call: Call<ApiResponse<List<UsuarioApp>>>, t: Throwable) {
                if (!vigente()) return
                swipe.isRefreshing = false
                toast("Sin conexión: ${t.message}")
            }
        })
    }

    // ── Crear / editar ─────────────────────────────────────────

    /** [existente] null = crear usuario nuevo. */
    private fun mostrarDialogo(existente: UsuarioApp?) {
        val vista = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_usuario, null)
        val tilNombre   = vista.findViewById<TextInputLayout>(R.id.tilNombreUsuario)
        val tilUsuario  = vista.findViewById<TextInputLayout>(R.id.tilUsuarioUsuario)
        val tilEmail    = vista.findViewById<TextInputLayout>(R.id.tilEmailUsuario)
        val tilPassword = vista.findViewById<TextInputLayout>(R.id.tilPasswordUsuario)
        val etNombre    = vista.findViewById<TextInputEditText>(R.id.etNombreUsuario)
        val etUsuario   = vista.findViewById<TextInputEditText>(R.id.etUsuarioUsuario)
        val etEmail     = vista.findViewById<TextInputEditText>(R.id.etEmailUsuario)
        val etPassword  = vista.findViewById<TextInputEditText>(R.id.etPasswordUsuario)
        val swAdmin     = vista.findViewById<SwitchCompat>(R.id.swAdmin)
        val swActivo    = vista.findViewById<SwitchCompat>(R.id.swActivo)

        val esNuevo = existente == null
        if (existente != null) {
            etNombre.setText(existente.name)
            etUsuario.setText(existente.usuario)
            etEmail.setText(existente.email.orEmpty())
            etUsuario.isEnabled = false   // el nombre de usuario no se cambia
            tilPassword.hint = "Nueva contraseña (opcional)"
            swAdmin.isChecked = existente.esAdmin
            swActivo.isChecked = existente.activo
        } else {
            swActivo.visibility = View.GONE
        }

        val dialogo = AlertDialog.Builder(requireContext())
            .setTitle(if (esNuevo) "Nuevo usuario" else "Editar usuario")
            .setView(vista)
            .setPositiveButton("Guardar", null)   // se maneja abajo, para no cerrar si hay errores
            .setNegativeButton("Cancelar", null)
            .create()

        dialogo.setOnShowListener {
            val btn = dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
            btn.setOnClickListener {
                val nombre = etNombre.text.toString().trim()
                val usuario = etUsuario.text.toString().trim().lowercase()
                val email = etEmail.text.toString().trim().lowercase()
                val password = etPassword.text.toString()

                tilNombre.error = if (nombre.isEmpty()) "Ingresá el nombre" else null
                tilUsuario.error = when {
                    !esNuevo -> null
                    usuario.isEmpty() -> "Ingresá el usuario"
                    !usuario.matches(Regex("[a-z0-9_-]+")) -> "Solo letras, números, - y _ (sin espacios)"
                    else -> null
                }
                tilEmail.error = when {
                    // Un usuario anterior sin correo se puede seguir editando sin cargarlo
                    email.isEmpty() -> if (esNuevo || !existente?.email.isNullOrEmpty()) "Ingresá el correo" else null
                    !Patterns.EMAIL_ADDRESS.matcher(email).matches() -> "Correo no válido"
                    else -> null
                }
                tilPassword.error = when {
                    esNuevo && password.length < 8 -> "Mínimo 8 caracteres"
                    !esNuevo && password.isNotEmpty() && password.length < 8 -> "Mínimo 8 caracteres"
                    else -> null
                }
                if (listOf(tilNombre, tilUsuario, tilEmail, tilPassword).any { it.error != null }) return@setOnClickListener

                val rol = if (swAdmin.isChecked) "admin" else "usuario"
                val llamada = if (existente == null) {
                    RetrofitClient.api.crearUsuario(UsuarioRequest(name = nombre, usuario = usuario, email = email, password = password, rol = rol))
                } else {
                    RetrofitClient.api.actualizarUsuario(
                        existente.id,
                        UsuarioRequest(
                            name = nombre,
                            email = email.ifEmpty { null },
                            rol = rol,
                            activo = swActivo.isChecked,
                            password = password.ifEmpty { null }
                        )
                    )
                }

                btn.isEnabled = false
                llamada.enqueue(object : Callback<ApiResponse<UsuarioApp>> {
                    override fun onResponse(call: Call<ApiResponse<UsuarioApp>>, response: Response<ApiResponse<UsuarioApp>>) {
                        btn.isEnabled = true
                        if (response.isSuccessful) {
                            toast(if (esNuevo) "Usuario creado ✓" else "Usuario actualizado ✓")
                            dialogo.dismiss()
                            if (vigente()) cargar()
                        } else {
                            // Errores de validación (usuario repetido, etc.) o reglas del backend
                            val mensaje = ApiErrores.mensaje(response, "No se pudo guardar")
                            if (vigente()) {
                                AlertDialog.Builder(requireContext())
                                    .setMessage(mensaje)
                                    .setPositiveButton("Entendido", null)
                                    .show()
                            }
                        }
                    }
                    override fun onFailure(call: Call<ApiResponse<UsuarioApp>>, t: Throwable) {
                        btn.isEnabled = true
                        toast("Sin conexión: ${t.message}")
                    }
                })
            }
        }
        dialogo.show()
    }

    // ── Eliminar ───────────────────────────────────────────────

    private fun confirmarEliminar(usuario: UsuarioApp) {
        AlertDialog.Builder(requireContext())
            .setTitle("Eliminar usuario")
            .setMessage("¿Eliminar a ${usuario.name} (@${usuario.usuario})?\n\nSi solo querés que no entre más, podés desactivarlo.")
            .setPositiveButton("Eliminar") { _, _ ->
                RetrofitClient.api.eliminarUsuario(usuario.id).enqueue(object : Callback<ApiResponse<Any>> {
                    override fun onResponse(call: Call<ApiResponse<Any>>, response: Response<ApiResponse<Any>>) {
                        toast(if (response.isSuccessful) "Usuario eliminado" else ApiErrores.mensaje(response, "No se pudo eliminar"))
                        if (vigente()) cargar()
                    }
                    override fun onFailure(call: Call<ApiResponse<Any>>, t: Throwable) {
                        toast("Sin conexión: ${t.message}")
                    }
                })
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}

class UsuarioAdapter(
    private val onEditar: (UsuarioApp) -> Unit,
    private val onEliminar: (UsuarioApp) -> Unit
) : RecyclerView.Adapter<UsuarioAdapter.ViewHolder>() {

    private val lista = mutableListOf<UsuarioApp>()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvNombre   : TextView    = view.findViewById(R.id.tvNombreItemUsuario)
        val tvDetalle  : TextView    = view.findViewById(R.id.tvDetalleItemUsuario)
        val tvEstado   : TextView    = view.findViewById(R.id.tvEstadoItemUsuario)
        val btnEliminar: ImageButton = view.findViewById(R.id.btnEliminarItemUsuario)
    }

    fun actualizar(nueva: List<UsuarioApp>) {
        lista.clear()
        lista.addAll(nueva)
        notifyDataSetChanged()
    }

    override fun getItemCount() = lista.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val holder = ViewHolder(LayoutInflater.from(parent.context).inflate(R.layout.item_usuario, parent, false))
        holder.itemView.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onEditar(lista[pos])
        }
        holder.btnEliminar.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onEliminar(lista[pos])
        }
        return holder
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val u = lista[position]
        val soyYo = u.usuario == SesionManager.usuario

        holder.tvNombre.text = if (soyYo) "${u.name} (vos)" else u.name
        holder.tvDetalle.text = "@${u.usuario} · ${if (u.esAdmin) "Administrador" else "Usuario"}"
        holder.tvEstado.text = if (u.activo) "Activo" else "Desactivado"
        holder.tvEstado.setTextColor(Color.parseColor(if (u.activo) "#2E7D32" else "#9E9E9E"))
        holder.itemView.alpha = if (u.activo) 1f else 0.6f
        // A uno mismo no se lo puede eliminar (el backend también lo impide)
        holder.btnEliminar.visibility = if (soyYo) View.INVISIBLE else View.VISIBLE
    }
}
