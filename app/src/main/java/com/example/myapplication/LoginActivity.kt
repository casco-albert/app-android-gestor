package com.example.myapplication

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.myapplication.ui.RetrofitClient
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

/**
 * Pantalla de entrada. Con sesión guardada pasa directo a MainActivity;
 * si no, pide usuario y contraseña (POST auth/login).
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var tilUsuario: TextInputLayout
    private lateinit var tilPassword: TextInputLayout
    private lateinit var etUsuario: TextInputEditText
    private lateinit var etPassword: TextInputEditText
    private lateinit var btnEntrar: Button
    private lateinit var progress: ProgressBar
    private lateinit var tvError: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (SesionManager.haySesion) {
            abrirApp()
            return
        }

        setContentView(R.layout.activity_login)

        tilUsuario  = findViewById(R.id.tilUsuario)
        tilPassword = findViewById(R.id.tilPassword)
        etUsuario   = findViewById(R.id.etUsuarioLogin)
        etPassword  = findViewById(R.id.etPasswordLogin)
        btnEntrar   = findViewById(R.id.btnEntrar)
        progress    = findViewById(R.id.progressLogin)
        tvError     = findViewById(R.id.tvErrorLogin)

        btnEntrar.setOnClickListener { entrar() }
        // "Listo" del teclado en pantalla, o Enter de un teclado físico
        etPassword.setOnEditorActionListener { _, actionId, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_DONE || enter) { entrar(); true } else false
        }
    }

    private fun entrar() {
        val usuario = etUsuario.text.toString().trim()
        val password = etPassword.text.toString()

        tilUsuario.error = if (usuario.isEmpty()) "Ingresá tu usuario" else null
        tilPassword.error = if (password.isEmpty()) "Ingresá tu contraseña" else null
        if (usuario.isEmpty() || password.isEmpty()) return

        cargando(true)
        RetrofitClient.api
            .login(LoginRequest(usuario, password, dispositivo = "${Build.MANUFACTURER} ${Build.MODEL}"))
            .enqueue(object : Callback<LoginResponse> {
                override fun onResponse(call: Call<LoginResponse>, response: Response<LoginResponse>) {
                    if (isFinishing) return
                    cargando(false)

                    val body = response.body()
                    if (response.isSuccessful && body?.success == true && body.token != null && body.usuario != null) {
                        SesionManager.guardar(body.token, body.usuario)
                        abrirApp()
                        return
                    }

                    mostrarError(
                        when (response.code()) {
                            // El servidor responde pero no conoce la ruta: backend sin actualizar
                            404 -> "El servidor todavía no tiene inicio de sesión. Hay que actualizar el backend."
                            else -> ApiErrores.mensaje(response, "No se pudo iniciar sesión")
                        }
                    )
                    if (response.code() == 401) etPassword.setText("")
                }

                override fun onFailure(call: Call<LoginResponse>, t: Throwable) {
                    if (isFinishing) return
                    cargando(false)
                    mostrarError("Sin conexión con el servidor. Revisá internet e intentá de nuevo.")
                }
            })
    }

    private fun cargando(si: Boolean) {
        progress.visibility = if (si) View.VISIBLE else View.GONE
        btnEntrar.isEnabled = !si
        etUsuario.isEnabled = !si
        etPassword.isEnabled = !si
        if (si) tvError.visibility = View.GONE
    }

    private fun mostrarError(mensaje: String) {
        tvError.text = mensaje
        tvError.visibility = View.VISIBLE
    }

    private fun abrirApp() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
