package com.agenda.personal

import android.Manifest
import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.edit
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.fitness.FitnessLocal
import com.google.android.gms.fitness.LocalRecordingClient
import com.google.android.gms.fitness.data.LocalDataType
import com.google.android.gms.fitness.data.LocalField
import com.google.android.gms.fitness.request.LocalDataReadRequest
import com.google.android.gms.tasks.Task
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cuenta con el sensor del celular por medio de los Servicios de Google Play, que lo hacen gastando poca
 * batería y sin que la app esté abierta. No usa ninguna cuenta: los datos quedan en el celular.
 */
@SuppressLint("MissingPermission") // PasosYSueno lo revisa con tienePermiso; si se quita a la vez, atrapa el error.
class ContadorDelCelular(private val contexto: Context) : ContadorDePasos {
    // No va en la copia de seguridad: habla de este celular.
    private val datos = contexto.getSharedPreferences("contador", Context.MODE_PRIVATE)
    private val cliente by lazy { FitnessLocal.getLocalRecordingClient(contexto) }

    override fun disponible(): Boolean =
        contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER) &&
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(
                contexto, LocalRecordingClient.LOCAL_RECORDING_CLIENT_MIN_VERSION_CODE,
            ) == ConnectionResult.SUCCESS

    // Antes de Android 10 no se pregunta: se da al instalar.
    override fun tienePermiso(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        contexto.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    override suspend fun empezar() {
        cliente.subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).esperar()
        datos.edit { putLong("desde", System.currentTimeMillis()) }
    }

    override fun empezoEn(): Instant? = datos.getLong("desde", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    override suspend fun parar() {
        datos.edit { remove("desde") }
        cliente.unsubscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).esperar()
    }

    override suspend fun leer(desde: Instant): Map<Instant, Int> {
        val pedido = LocalDataReadRequest.Builder()
            .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .bucketByTime(1, TimeUnit.HOURS)
            .setTimeRange(desde.epochSecond, Instant.now().epochSecond, TimeUnit.SECONDS)
            .build()
        val respuesta = cliente.readData(pedido).esperar()
        return respuesta.buckets.associate { hora ->
            val pasos = hora.dataSets.flatMap { it.dataPoints }.sumOf { it.getValue(LocalField.FIELD_STEPS).asInt() }
            Instant.ofEpochSecond(hora.getStartTime(TimeUnit.SECONDS)) to pasos
        }.filterValues { it > 0 }
    }

    // Con límite, para que una respuesta que nunca llega no deje esperando a las lecturas siguientes.
    private suspend fun <T> Task<T>.esperar(): T {
        val terminada = withTimeoutOrNull(20_000) {
            suspendCancellableCoroutine<Task<T>> { espera -> addOnCompleteListener { espera.resume(it) } }
        } ?: throw IOException("Los Servicios de Google Play no respondieron")
        terminada.exception?.let { throw it }
        return terminada.result
    }
}

private const val TAREA_PASOS = 1

/**
 * Guarda los pasos dos veces al día aunque la app no se abra: el sistema solo recuerda los de los últimos diez días.
 */
class TareaPasos : JobService() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartJob(parametros: JobParameters): Boolean {
        alcance.launch {
            (application as AgendaApp).pasosYSueno.leerConLaAppCerrada()
            jobFinished(parametros, false)
        }
        return true
    }

    override fun onStopJob(parametros: JobParameters): Boolean {
        alcance.cancel()
        return true
    }

    override fun onDestroy() {
        alcance.cancel()
        super.onDestroy()
    }

    companion object {
        fun programar(contexto: Context, encendida: Boolean) {
            val sistema = contexto.getSystemService(JobScheduler::class.java)
            if (!encendida) return sistema.cancel(TAREA_PASOS)
            // Programarla otra vez reiniciaría la espera.
            if (sistema.getPendingJob(TAREA_PASOS) != null) return
            sistema.schedule(
                JobInfo.Builder(TAREA_PASOS, ComponentName(contexto, TareaPasos::class.java))
                    .setPeriodic(TimeUnit.HOURS.toMillis(12))
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
