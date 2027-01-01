package com.agenda.personal

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.agenda.personal.datos.Sueno
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

internal val PERMISO_PASOS = HealthPermission.getReadPermission(StepsRecord::class)
internal val PERMISO_SUENO = HealthPermission.getReadPermission(SleepSessionRecord::class)

/** Solo para leer: la app no escribe nada en Health Connect. */
val permisosDeSalud = setOf(PERMISO_PASOS, PERMISO_SUENO)

/** Viene con Android 14 o posterior; antes es una app que se instala. */
class HealthConnect(private val contexto: Context) : FuenteDeSalud {
    private val cliente by lazy { HealthConnectClient.getOrCreate(contexto) }

    override fun estado(): EstadoHealthConnect = when (HealthConnectClient.getSdkStatus(contexto)) {
        HealthConnectClient.SDK_AVAILABLE -> EstadoHealthConnect.LISTO
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> EstadoHealthConnect.FALTA_INSTALAR
        else -> EstadoHealthConnect.NO_DISPONIBLE
    }

    override suspend fun permisos(): Set<String> =
        cliente.permissionController.getGrantedPermissions() intersect permisosDeSalud

    override suspend fun pasos(desde: LocalDate, hasta: LocalDate): Map<LocalDate, Int> = cliente.aggregateGroupByPeriod(
        AggregateGroupByPeriodRequest(
            metrics = setOf(StepsRecord.COUNT_TOTAL),
            timeRangeFilter = TimeRangeFilter.between(desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay()),
            timeRangeSlicer = Period.ofDays(1),
        ),
    ).mapNotNull { dia ->
        dia.result[StepsRecord.COUNT_TOTAL]?.let { dia.startTime.toLocalDate() to it.toInt() }
    }.toMap()

    override suspend fun suenos(desde: Instant): List<Sueno> = buildList {
        var pagina: String? = null
        do {
            val respuesta = cliente.readRecords(
                ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.after(desde), pageToken = pagina),
            )
            respuesta.records.forEach {
                add(
                    Sueno(
                        zona = zonaDe(it),
                        startTime = it.startTime,
                        endTime = it.endTime,
                        externo = it.metadata.id,
                    ),
                )
            }
            pagina = respuesta.pageToken
        } while (!pagina.isNullOrEmpty())
    }

    /** La del celular, salvo que esa noche se durmiera con otra hora, por ejemplo en un viaje. */
    private fun zonaDe(registro: SleepSessionRecord): ZoneId {
        val aqui = ZoneId.systemDefault()
        val suya = registro.endZoneOffset ?: return aqui
        return if (aqui.rules.getOffset(registro.endTime) == suya) aqui else suya
    }
}
