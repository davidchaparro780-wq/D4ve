package com.auraplayer.util

/**
 * Única fuente de verdad para la identificación del creador.
 * El correo literal solo puede existir en este archivo; el resto del código
 * debe usar [isCreator] con el correo verificado del proveedor de autenticación.
 */
object CreatorConfig {
    const val CREATOR_EMAIL = "Davidchaparro780@gmail.com"

    fun isCreator(email: String?): Boolean =
        email != null && email.trim().equals(CREATOR_EMAIL, ignoreCase = true)
}
