package com.example.myapplication

/** Deuda cargada a mano a un cliente, sin pedido (GET deudas/manuales). */
data class DeudaManual(
    val id: Int,
    val cli_id: Int,
    val nom: String,
    val deu_fecha: String,
    val monto: Double,
    val concepto: String?,
    val eliminable: Boolean   // solo la última deuda del cliente y sin cobros
)

/** Body de POST deudas/manual. */
data class DeudaManualRequest(
    val cli_id: Int,
    val monto: Double,
    val concepto: String?
)
