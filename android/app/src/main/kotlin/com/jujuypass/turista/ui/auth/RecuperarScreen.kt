package com.jujuypass.turista.ui.auth

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jujuypass.turista.R
import com.jujuypass.turista.data.Repositorio
import com.jujuypass.turista.ui.comun.textoError
import com.jujuypass.turista.ui.comun.vm
import com.jujuypass.turista.ui.tema.Paleta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Paso del flujo: pedir el código por email → escribir código y contraseña nueva → listo. */
enum class PasoRecuperar { EMAIL, CODIGO, LISTO }

data class EstadoRecuperar(
    val paso: PasoRecuperar = PasoRecuperar.EMAIL,
    val email: String = "",
    val enviando: Boolean = false,
    val error: Throwable? = null,
)

class RecuperarViewModel(private val repo: Repositorio) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoRecuperar())
    val estado = _estado.asStateFlow()

    fun limpiarError() { _estado.value = _estado.value.copy(error = null) }

    fun pedirCodigo(email: String) = trabajar {
        repo.recuperarPassword(email)
        _estado.value = EstadoRecuperar(paso = PasoRecuperar.CODIGO, email = email.trim().lowercase())
    }

    fun confirmar(codigo: String, nueva: String) = trabajar {
        repo.confirmarRecuperacion(_estado.value.email, codigo, nueva)
        _estado.value = _estado.value.copy(paso = PasoRecuperar.LISTO, enviando = false)
    }

    fun volverAEmail() { _estado.value = EstadoRecuperar(email = _estado.value.email) }

    private fun trabajar(accion: suspend () -> Unit) {
        if (_estado.value.enviando) return
        _estado.value = _estado.value.copy(enviando = true, error = null)
        viewModelScope.launch {
            try {
                accion()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _estado.value = _estado.value.copy(enviando = false, error = e)
            }
        }
    }
}

@Composable
fun RecuperarScreen(emailInicial: String, onVolverLogin: () -> Unit) {
    val vm = vm { c, _ -> RecuperarViewModel(c.repo) }
    val estado by vm.estado.collectAsStateWithLifecycle()
    var email by rememberSaveable { mutableStateOf(emailInicial) }
    var codigo by rememberSaveable { mutableStateOf("") }
    var nueva by rememberSaveable { mutableStateOf("") }
    var repetir by rememberSaveable { mutableStateOf("") }
    var errorLocal by rememberSaveable { mutableStateOf<Int?>(null) }
    val foco = LocalFocusManager.current

    MarcoAuth {
        Spacer(Modifier.height(40.dp))
        Text(stringResource(R.string.recuperar_titulo), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        when (estado.paso) {
            PasoRecuperar.EMAIL -> {
                Text(stringResource(R.string.recuperar_intro), style = MaterialTheme.typography.bodyMedium, color = Paleta.TextoSuave, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it; errorLocal = null; vm.limpiarError() },
                    label = { Text(stringResource(R.string.campo_email)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                MensajeError(errorLocal?.let { stringResource(it) } ?: estado.error?.let { textoError(it) })
                Spacer(Modifier.height(20.dp))
                BotonEnviar(stringResource(R.string.recuperar_enviar_codigo), estado.enviando) {
                    errorLocal = if (Validacion.emailValido(email)) null else R.string.validacion_email
                    if (errorLocal == null) { foco.clearFocus(); vm.pedirCodigo(email) }
                }
            }
            PasoRecuperar.CODIGO -> {
                Text(stringResource(R.string.recuperar_codigo_enviado, estado.email), style = MaterialTheme.typography.bodyMedium, color = Paleta.TextoSuave, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                OutlinedTextField(
                    value = codigo,
                    onValueChange = { v -> codigo = v.filter(Char::isDigit).take(6); errorLocal = null; vm.limpiarError() },
                    label = { Text(stringResource(R.string.recuperar_campo_codigo)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                CampoPassword(nueva, { nueva = it; errorLocal = null; vm.limpiarError() }, stringResource(R.string.campo_password_nueva))
                Spacer(Modifier.height(12.dp))
                CampoPassword(repetir, { repetir = it; errorLocal = null; vm.limpiarError() }, stringResource(R.string.campo_password_repetir), imeAction = ImeAction.Done)
                MensajeError(errorLocal?.let { stringResource(it) } ?: estado.error?.let { textoError(it) })
                Spacer(Modifier.height(20.dp))
                BotonEnviar(stringResource(R.string.recuperar_cambiar), estado.enviando) {
                    errorLocal = when {
                        codigo.length != 6 -> R.string.recuperar_codigo_invalido
                        !Validacion.passwordValida(nueva) -> R.string.validacion_password_corta
                        nueva != repetir -> R.string.validacion_password_distinta
                        else -> null
                    }
                    if (errorLocal == null) { foco.clearFocus(); vm.confirmar(codigo, nueva) }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { codigo = ""; vm.volverAEmail() }) { Text(stringResource(R.string.recuperar_reenviar)) }
            }
            PasoRecuperar.LISTO -> {
                Spacer(Modifier.height(16.dp))
                Surface(color = Paleta.TurquesaClaro, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.recuperar_listo), Modifier.padding(16.dp), color = Paleta.Turquesa)
                }
                Spacer(Modifier.height(20.dp))
                BotonEnviar(stringResource(R.string.ingresar), false) { onVolverLogin() }
            }
        }
        if (estado.paso != PasoRecuperar.LISTO) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onVolverLogin) { Text(stringResource(R.string.recuperar_volver)) }
        }
    }
}
