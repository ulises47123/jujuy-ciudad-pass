package com.jujuypass.turista.ui.residente

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.jujuypass.turista.R
import com.jujuypass.turista.data.Carga
import com.jujuypass.turista.data.RankingRespuesta
import com.jujuypass.turista.data.RecomendacionPropia
import com.jujuypass.turista.data.Repositorio
import com.jujuypass.turista.dominio.Formatos
import com.jujuypass.turista.ui.comun.AlVolverAMostrar
import com.jujuypass.turista.ui.comun.CargaViewModel
import com.jujuypass.turista.ui.comun.Etiqueta
import com.jujuypass.turista.ui.comun.ListaRemota
import com.jujuypass.turista.ui.comun.Tarjeta
import com.jujuypass.turista.ui.comun.Vacio
import com.jujuypass.turista.ui.comun.textoError
import com.jujuypass.turista.ui.comun.vm
import com.jujuypass.turista.ui.tema.Paleta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ---------------- Mis recomendaciones (con alta) ----------------

data class EstadoNueva(val abierta: Boolean = false, val enviando: Boolean = false, val error: Throwable? = null, val enviada: Boolean = false)

class MisRecomendacionesViewModel(private val repo: Repositorio) :
    CargaViewModel<List<RecomendacionPropia>>({ repo.misRecomendacionesResidente() }) {

    private val _nueva = MutableStateFlow(EstadoNueva())
    val nueva = _nueva.asStateFlow()

    fun abrir() { _nueva.value = EstadoNueva(abierta = true) }
    fun cerrar() { if (!_nueva.value.enviando) _nueva.value = EstadoNueva() }

    fun enviar(titulo: String, categoria: String, descripcion: String) {
        if (_nueva.value.enviando) return
        _nueva.value = _nueva.value.copy(enviando = true, error = null)
        viewModelScope.launch {
            _nueva.value = try {
                val r = repo.crearRecomendacion(titulo, categoria, descripcion)
                modificar { lista -> listOf(r) + lista }
                EstadoNueva(abierta = true, enviada = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _nueva.value.copy(enviando = false, error = e)
            }
        }
    }
}

@Composable
fun MisRecomendacionesScreen() {
    val vm = vm { c, _ -> MisRecomendacionesViewModel(c.repo) }
    val carga by vm.estado.collectAsStateWithLifecycle()
    val nueva by vm.nueva.collectAsStateWithLifecycle()
    AlVolverAMostrar(vm::recargarEnSilencio)

    Box(Modifier.fillMaxSize()) {
        ListaRemota(
            carga = carga,
            onRecargar = vm::recargar,
            vacio = {
                Vacio(Icons.Default.Favorite, stringResource(R.string.res_vacio), stringResource(R.string.res_vacio_detalle))
            },
            cabecera = {
                item { Text(stringResource(R.string.res_intro), style = MaterialTheme.typography.bodyMedium, color = Paleta.TextoSuave) }
            },
        ) { lista ->
            items(lista, key = { it.id }) { r -> TarjetaRecomendacionPropia(r) }
            item { Spacer(Modifier.height(72.dp)) } // que el botón flotante no tape la última tarjeta
        }
        ExtendedFloatingActionButton(
            onClick = vm::abrir,
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text(stringResource(R.string.res_nueva)) },
            containerColor = Paleta.Terracota,
            contentColor = Paleta.Crema,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    if (nueva.abierta) DialogoNuevaRecomendacion(nueva, onEnviar = vm::enviar, onCerrar = vm::cerrar)
}

@Composable
private fun TarjetaRecomendacionPropia(r: RecomendacionPropia) {
    val (texto, fondo, color) = when (r.estado) {
        RecomendacionPropia.APROBADA -> Triple(stringResource(R.string.res_estado_aprobada), Paleta.TurquesaClaro, Paleta.Turquesa)
        RecomendacionPropia.RECHAZADA -> Triple(stringResource(R.string.res_estado_rechazada), Paleta.ErrorClaro, Paleta.Error)
        else -> Triple(stringResource(R.string.res_estado_pendiente), Paleta.Arena, Paleta.Dorado)
    }
    Tarjeta {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Etiqueta(texto, fondo, color)
                if (r.categoria.isNotBlank()) Etiqueta(r.categoria)
            }
            Spacer(Modifier.height(8.dp))
            Text(r.titulo, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(r.descripcion, style = MaterialTheme.typography.bodyMedium)
            if (r.estado == RecomendacionPropia.RECHAZADA && !r.motivoRechazo.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.res_motivo, r.motivoRechazo), style = MaterialTheme.typography.bodySmall, color = Paleta.Error)
            }
            r.creadoEn?.let {
                Spacer(Modifier.height(8.dp))
                Text(Formatos.fecha(it), style = MaterialTheme.typography.bodySmall, color = Paleta.TextoSuave)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DialogoNuevaRecomendacion(estado: EstadoNueva, onEnviar: (String, String, String) -> Unit, onCerrar: () -> Unit) {
    var titulo by rememberSaveable { mutableStateOf("") }
    var categoria by rememberSaveable { mutableStateOf<String?>(null) }
    var descripcion by rememberSaveable { mutableStateOf("") }
    var errorLocal by rememberSaveable { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = { if (!estado.enviando) onCerrar() },
        title = { Text(stringResource(if (estado.enviada) R.string.res_enviada_titulo else R.string.res_nueva_titulo)) },
        text = {
            if (estado.enviada) {
                Text(stringResource(R.string.res_enviada_detalle))
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titulo, onValueChange = { titulo = it.take(120); errorLocal = null },
                        label = { Text(stringResource(R.string.res_campo_titulo)) },
                        placeholder = { Text(stringResource(R.string.res_campo_titulo_ejemplo)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.res_campo_categoria), style = MaterialTheme.typography.labelLarge, color = Paleta.TextoSuave)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecomendacionPropia.CATEGORIAS.forEach { c ->
                            FilterChip(selected = categoria == c, onClick = { categoria = c; errorLocal = null }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(
                        value = descripcion, onValueChange = { descripcion = it.take(2000); errorLocal = null },
                        label = { Text(stringResource(R.string.res_campo_descripcion)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    )
                    val msg = errorLocal?.let { stringResource(it) } ?: estado.error?.let { textoError(it) }
                    if (msg != null) Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (estado.enviada) {
                TextButton(onClick = onCerrar) { Text(stringResource(R.string.cerrar)) }
            } else {
                TextButton(
                    enabled = !estado.enviando,
                    onClick = {
                        val cat = categoria
                        errorLocal = when {
                            titulo.isBlank() -> R.string.res_falta_titulo
                            cat == null -> R.string.res_falta_categoria
                            descripcion.isBlank() -> R.string.res_falta_descripcion
                            else -> null
                        }
                        if (errorLocal == null && cat != null) onEnviar(titulo, cat, descripcion)
                    },
                ) {
                    if (estado.enviando) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.res_enviar))
                }
            }
        },
        dismissButton = {
            if (!estado.enviada) TextButton(onClick = onCerrar, enabled = !estado.enviando) { Text(stringResource(R.string.cancelar)) }
        },
    )
}

// ---------------- Ranking ----------------

class RankingViewModel(repo: Repositorio) : CargaViewModel<RankingRespuesta>({ repo.rankingResidentes() })

@Composable
fun RankingScreen() {
    val vm = vm { c, _ -> RankingViewModel(c.repo) }
    val carga by vm.estado.collectAsStateWithLifecycle()
    AlVolverAMostrar(vm::recargarEnSilencio)
    val datos = carga.datos

    ListaRemota(
        carga = Carga(datos = datos?.ranking, cargando = carga.cargando, error = carga.error),
        onRecargar = vm::recargar,
        vacio = { Vacio(Icons.Default.Star, stringResource(R.string.ranking_vacio)) },
        cabecera = {
            datos?.miPosicion?.let { pos ->
                item {
                    Surface(color = Paleta.Terracota, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.ranking_mi_posicion, pos),
                            Modifier.padding(16.dp),
                            color = Paleta.Crema,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
            item { Text(stringResource(R.string.ranking_intro), style = MaterialTheme.typography.bodyMedium, color = Paleta.TextoSuave) }
        },
    ) { filas ->
        items(filas, key = { "${it.posicion}-${it.nombre}" }) { f ->
            Tarjeta {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${f.posicion}°",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (f.posicion <= 3) Paleta.Dorado else Paleta.TextoSuave,
                        modifier = Modifier.width(48.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(f.nombre, style = MaterialTheme.typography.titleMedium)
                        f.rango?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Paleta.Turquesa) }
                    }
                    Text(stringResource(R.string.ranking_puntos, f.puntosComunidad), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
