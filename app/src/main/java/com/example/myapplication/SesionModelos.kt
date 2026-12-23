package com.example.myapplication

/** Usuario de la app, como lo devuelve el backend (auth/login, auth/yo, usuarios). */
data class UsuarioApp(
    val id: Int,
    val name: String,
    val usuario: String,
    val rol: String,      // "admin" o "usuario"
    val activo: Boolean,
    val email: String? = null   // null en usuarios creados antes de pedir el correo
) {
    val esAdmin: Boolean get() = rol == "admin"
}

/** Body de POST auth/login. */
data class LoginRequest(
    val usuario: String,
    val password: String,
    val dispositivo: String
)

/** Respuesta de POST auth/login. */
data class LoginResponse(
    val success: Boolean,
    val token: String?,
    val usuario: UsuarioApp?,
    val message: String?
)

/** Respuesta de GET auth/yo. */
data class UsuarioResponse(
    val success: Boolean,
    val usuario: UsuarioApp?
)

/** Body de PUT auth/password. */
data class CambiarPasswordRequest(
    val password_actual: String,
    val password_nueva: String,
    val password_nueva_confirmation: String
)

/**
 * Body de POST usuarios (crear) y PUT usuarios/{id} (editar).
 * Los campos null no se envían (Gson omite nulls), así al editar solo viaja lo que cambia.
 */
data class UsuarioRequest(
    val name: String? = null,
    val usuario: String? = null,
    val email: String? = null,
    val password: String? = null,
    val rol: String? = null,
    val activo: Boolean? = null
)
