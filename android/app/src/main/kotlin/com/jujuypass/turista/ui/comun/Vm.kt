package com.jujuypass.turista.ui.comun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.jujuypass.turista.Contenedor
import com.jujuypass.turista.JujuyPassApp

@Composable
fun contenedor(): Contenedor = (LocalContext.current.applicationContext as JujuyPassApp).contenedor

/** Crea (o recupera tras rotar) un ViewModel con acceso al contenedor y al SavedStateHandle. */
/**
 * Ejecuta [accion] cada vez que la pantalla vuelve a mostrarse (cambio de pestaña o la app vuelve de segundo plano).
 * La primera vez coincide con la carga inicial del ViewModel, que ignora la llamada si ya está cargando.
 */
@Composable
fun AlVolverAMostrar(accion: () -> Unit) {
    val actual by rememberUpdatedState(accion)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { actual() }
}

@Composable
inline fun <reified VM : ViewModel> vm(crossinline crear: (Contenedor, SavedStateHandle) -> VM): VM {
    val c = contenedor()
    return viewModel(factory = viewModelFactory { initializer { crear(c, createSavedStateHandle()) } })
}
