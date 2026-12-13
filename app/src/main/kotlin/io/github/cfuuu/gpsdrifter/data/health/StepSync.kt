package io.github.cfuuu.gpsdrifter.data.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Length
import io.github.cfuuu.gpsdrifter.simulation.TimeSpan
import java.time.Instant
import java.time.ZoneId

/**
 * Writes simulated steps and distance to Health Connect.
 *
 * Every record is flagged as a manual entry, so Health Connect and any app reading from it can tell
 * it was not measured by a sensor.
 */
class StepSync(private val context: Context) {
    private val client: HealthConnectClient? by lazy {
        if (isAvailable(context)) HealthConnectClient.getOrCreate(context) else null
    }

    suspend fun hasPermission(): Boolean = try {
        client?.permissionController?.getGrantedPermissions()?.containsAll(PERMISSIONS) == true
    } catch (e: Exception) {
        Log.w(TAG, "permission check failed", e)
        false
    }

    /** @return true if the records were stored. */
    suspend fun write(start: Instant, end: Instant, steps: Long, meters: Double): Boolean {
        val hc = client ?: return false
        if (steps <= 0 || !end.isAfter(start)) return false
        val offset = ZoneId.systemDefault().rules.getOffset(end)
        return try {
            hc.insertRecords(
                listOf<Record>(
                    StepsRecord(start, offset, end, offset, steps, Metadata.manualEntry()),
                    DistanceRecord(start, offset, end, offset, Length.meters(meters), Metadata.manualEntry())
                )
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "write failed", e)
            false
        }
    }

    /** 是否允許讀取步數（只在手動補登時要求，用來避開其他來源已記錄步數的時段）。 */
    suspend fun canReadSteps(): Boolean = try {
        client?.permissionController?.getGrantedPermissions()?.contains(READ_STEPS) == true
    } catch (e: Exception) {
        Log.w(TAG, "permission check failed", e)
        false
    }

    /** [start]～[end] 之間所有來源（手機本身與其他 App）記錄步數的時段；讀取失敗回傳 null。 */
    suspend fun stepSpans(start: Instant, end: Instant): List<TimeSpan>? {
        val hc = client ?: return null
        return try {
            val spans = mutableListOf<TimeSpan>()
            var token: String? = null
            do {
                val response = hc.readRecords(
                    ReadRecordsRequest(StepsRecord::class, TimeRangeFilter.between(start, end), pageToken = token)
                )
                response.records
                    .filter { it.count > 0 && it.endTime.isAfter(it.startTime) }
                    .mapTo(spans) { TimeSpan(it.startTime.toEpochMilli(), it.endTime.toEpochMilli()) }
                token = response.pageToken
            } while (!token.isNullOrEmpty())
            spans
        } catch (e: Exception) {
            Log.w(TAG, "read failed", e)
            null
        }
    }

    companion object {
        private const val TAG = "StepSync"

        val READ_STEPS = HealthPermission.getReadPermission(StepsRecord::class)

        val PERMISSIONS = setOf(
            HealthPermission.getWritePermission(StepsRecord::class),
            HealthPermission.getWritePermission(DistanceRecord::class)
        )

        fun isAvailable(context: Context): Boolean =
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }
}
