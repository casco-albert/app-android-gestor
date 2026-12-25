package com.example.myapplication

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updateLayoutParams
import androidx.navigation.NavController
import androidx.navigation.findNavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.*
import com.example.myapplication.databinding.ActivityMainBinding
import com.example.myapplication.ui.RetrofitClient
import com.google.android.material.navigation.NavigationView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class MainActivity : AppCompatActivity() {

    private lateinit var appBarConfiguration: AppBarConfiguration
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Sin sesión (por ejemplo, se cerró desde otra pantalla): volver al login
        if (!SesionManager.haySesion) {
            SesionManager.irALogin(this)
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 🔥 Toolbar
        setSupportActionBar(binding.appBarMain.toolbar)

        // 🔥 NavController
        val navHostFragment =
            supportFragmentManager.findFragmentById(R.id.nav_host_fragment_content_main) as NavHostFragment

        navController = navHostFragment.navController

        // Inicio ocupa todo el ancho (imagen de fondo); las demás pantallas llevan margen lateral
        val contenedor = findViewById<View>(R.id.nav_host_fragment_content_main)
        val margen = resources.getDimensionPixelSize(R.dimen.fragment_horizontal_margin)
        navController.addOnDestinationChangedListener { _, destino, _ ->
            val lateral = if (destino.id == R.id.nav_inicio) 0 else margen
            contenedor.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                leftMargin = lateral
                rightMargin = lateral
            }
        }

        // 🔥 Configuración global (Drawer + Top level)
        appBarConfiguration = AppBarConfiguration(
            setOf(
                R.id.nav_inicio,
                R.id.btnCliente,
                R.id.btnPedido,
                R.id.btnCobro
            ),
            binding.drawerLayout
        )

        setupActionBarWithNavController(navController, appBarConfiguration)
        binding.appBarMain.toolbar.navigationIcon?.setTint(getColor(android.R.color.black))

        // 🔥 Drawer
        binding.navView?.let { navView ->
            navView.setupWithNavController(navController)
            // Las opciones de sesión no son pantallas del grafo: se manejan aparte
            navView.setNavigationItemSelectedListener { item ->
                val manejado = manejarOpcionSesion(item.itemId) ||
                        NavigationUI.onNavDestinationSelected(item, navController)
                binding.drawerLayout?.closeDrawers()
                manejado
            }
        }

        // 🔥 Bottom Navigation
        binding.appBarMain.contentMain.bottomNavView?.setupWithNavController(navController)

        mostrarUsuario()
        refrescarUsuario()
    }

    // ── Usuario de la sesión ───────────────────────────────────

    /** Nombre y rol en el encabezado del menú; "Usuarios" solo para admin. */
    private fun mostrarUsuario() {
        binding.navView?.let { navView ->
            navView.getHeaderView(0)?.let { header ->
                header.findViewById<TextView>(R.id.tvNavNombre)?.text = SesionManager.nombre
                header.findViewById<TextView>(R.id.tvNavRol)?.text =
                    "@${SesionManager.usuario} · ${if (SesionManager.esAdmin) "Administrador" else "Usuario"}"
            }
            navView.menu.findItem(R.id.btnUsuarios)?.isVisible = SesionManager.esAdmin
        }
        invalidateOptionsMenu()
    }

    /** Pide al servidor los datos actuales (un admin pudo cambiar el nombre o el rol). */
    private fun refrescarUsuario() {
        RetrofitClient.api.yo().enqueue(object : Callback<UsuarioResponse> {
            override fun onResponse(call: Call<UsuarioResponse>, response: Response<UsuarioResponse>) {
                // Un 401 ya lo maneja RetrofitClient (vuelve al login)
                val usuario = response.body()?.usuario ?: return
                if (isFinishing || isDestroyed) return
                SesionManager.actualizarDatos(usuario)
                mostrarUsuario()
            }
            override fun onFailure(call: Call<UsuarioResponse>, t: Throwable) {
                // Sin conexión: se siguen mostrando los datos guardados
            }
        })
    }

    /** Opciones del menú que no son pantallas. Devuelve true si la manejó. */
    private fun manejarOpcionSesion(itemId: Int): Boolean = when (itemId) {
        R.id.btnCerrarSesion -> { confirmarCerrarSesion(); true }
        R.id.btnCambiarPassword -> { mostrarCambiarPassword(); true }
        else -> false
    }

    // ── Cerrar sesión ──────────────────────────────────────────

    private fun confirmarCerrarSesion() {
        AlertDialog.Builder(this)
            .setTitle("Cerrar sesión")
            .setMessage("¿Cerrar la sesión de ${SesionManager.nombre}?")
            .setPositiveButton("Cerrar sesión") { _, _ -> cerrarSesion() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun cerrarSesion() {
        // Primero se avisa al servidor (invalida el token) y recién después se borra localmente:
        // si se borrara antes, la petición saldría sin token.
        RetrofitClient.api.logout().enqueue(object : Callback<ApiResponse<Any>> {
            override fun onResponse(call: Call<ApiResponse<Any>>, response: Response<ApiResponse<Any>>) = terminar()
            override fun onFailure(call: Call<ApiResponse<Any>>, t: Throwable) = terminar()

            private fun terminar() {
                SesionManager.cerrar()
                SesionManager.irALogin(this@MainActivity)
            }
        })
    }

    // ── Cambiar contraseña ─────────────────────────────────────

    private fun mostrarCambiarPassword() {
        val vista = LayoutInflater.from(this).inflate(R.layout.dialog_cambiar_password, null)
        val tilActual   = vista.findViewById<TextInputLayout>(R.id.tilPasswordActual)
        val tilNueva    = vista.findViewById<TextInputLayout>(R.id.tilPasswordNueva)
        val tilRepetir  = vista.findViewById<TextInputLayout>(R.id.tilPasswordRepetir)
        val etActual    = vista.findViewById<TextInputEditText>(R.id.etPasswordActual)
        val etNueva     = vista.findViewById<TextInputEditText>(R.id.etPasswordNueva)
        val etRepetir   = vista.findViewById<TextInputEditText>(R.id.etPasswordRepetir)

        val dialogo = AlertDialog.Builder(this)
            .setTitle("Cambiar contraseña")
            .setView(vista)
            .setPositiveButton("Guardar", null)   // se maneja abajo, para no cerrar si hay errores
            .setNegativeButton("Cancelar", null)
            .create()

        dialogo.setOnShowListener {
            val btnGuardar = dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
            btnGuardar.setOnClickListener {
                val actual  = etActual.text.toString()
                val nueva   = etNueva.text.toString()
                val repetir = etRepetir.text.toString()

                tilActual.error  = if (actual.isEmpty()) "Ingresá tu contraseña actual" else null
                tilNueva.error   = if (nueva.length < 8) "Mínimo 8 caracteres" else null
                tilRepetir.error = if (repetir != nueva) "No coincide con la nueva" else null
                if (tilActual.error != null || tilNueva.error != null || tilRepetir.error != null) return@setOnClickListener

                btnGuardar.isEnabled = false
                RetrofitClient.api.cambiarPassword(CambiarPasswordRequest(actual, nueva, repetir))
                    .enqueue(object : Callback<ApiResponse<Any>> {
                        override fun onResponse(call: Call<ApiResponse<Any>>, response: Response<ApiResponse<Any>>) {
                            btnGuardar.isEnabled = true
                            if (response.isSuccessful) {
                                Toast.makeText(this@MainActivity, "Contraseña actualizada", Toast.LENGTH_SHORT).show()
                                dialogo.dismiss()
                            } else {
                                tilActual.error = ApiErrores.mensaje(response, "No se pudo cambiar la contraseña")
                            }
                        }
                        override fun onFailure(call: Call<ApiResponse<Any>>, t: Throwable) {
                            btnGuardar.isEnabled = true
                            Toast.makeText(this@MainActivity, "Sin conexión: ${t.message}", Toast.LENGTH_LONG).show()
                        }
                    })
            }
        }
        dialogo.show()
    }

    // ── Menú de tres puntos (pantallas sin menú lateral) ───────

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val navView: NavigationView? = findViewById(R.id.nav_view)

        if (navView == null) {
            menuInflater.inflate(R.menu.overflow, menu)
            menu.findItem(R.id.btnUsuarios)?.isVisible = SesionManager.esAdmin
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (manejarOpcionSesion(item.itemId)) return true

        val navController = findNavController(R.id.nav_host_fragment_content_main)

        return when (item.itemId) {
            R.id.btnNuevaCarga,
            R.id.btnConfig,
            R.id.btnNuevoPedido,
            R.id.btnCobroCliente,
            R.id.btnHistorialCobro,
            R.id.btnDeudaManual,
            R.id.btnUsuarios -> {
                navController.navigate(item.itemId)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        val navController = findNavController(R.id.nav_host_fragment_content_main)
        return navController.navigateUp(appBarConfiguration) || super.onSupportNavigateUp()
    }
}
