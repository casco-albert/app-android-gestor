package com.example.myapplication

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Sesión del usuario: token de Sanctum (POST auth/login) y datos del usuario.
 * Se guarda en las preferencias privadas de la app; RetrofitClient agrega el token
 * a cada petición ("Authorization: Bearer ...").
 */
object SesionManager {

    private lateinit var appContext: Context
    private val prefs: SharedPreferences by lazy {
        appContext.getSharedPreferences("sesion", Context.MODE_PRIVATE)
    }

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val token: String? get() = prefs.getString("token", null)
    val haySesion: Boolean get() = token != null

    val nombre: String get() = prefs.getString("nombre", "") ?: ""
    val usuario: String get() = prefs.getString("usuario", "") ?: ""
    val rol: String get() = prefs.getString("rol", "") ?: ""
    val esAdmin: Boolean get() = rol == "admin"

    fun guardar(token: String, datos: UsuarioApp) {
        prefs.edit().putString("token", token).apply()
        actualizarDatos(datos)
    }

    /** Refresca nombre y rol (por ejemplo, si un admin los cambió). */
    fun actualizarDatos(datos: UsuarioApp) {
        prefs.edit()
            .putString("nombre", datos.name)
            .putString("usuario", datos.usuario)
            .putString("rol", datos.rol)
            .apply()
    }

    fun cerrar() {
        prefs.edit().clear().apply()
    }

    /**
     * El servidor rechazó el token (401: vencido, revocado o usuario desactivado):
     * borra la sesión y vuelve al login. Se puede llamar desde cualquier hilo; si varias
     * peticiones fallan a la vez, solo la primera redirige.
     */
    @Synchronized
    fun sesionVencida() {
        if (!haySesion) return
        cerrar()
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(appContext, "Tu sesión venció. Iniciá sesión de nuevo.", Toast.LENGTH_LONG).show()
            irALogin(appContext)
        }
    }

    /** Abre el login y cierra todas las pantallas abiertas (no se puede volver con "atrás"). */
    fun irALogin(context: Context) {
        context.startActivity(
            Intent(context, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
    }
}
