package io.github.cfuuu.gpsdrifter.data.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Length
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
                    DistanceRecord(start, offset, end, offset, Length.meters(meters), Metadata.manualEntry()),
                ),
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "write failed", e)
            false
        }
    }

    companion object {
        private const val TAG = "StepSync"

        val PERMISSIONS = setOf(
            HealthPermission.getWritePermission(StepsRecord::class),
            HealthPermission.getWritePermission(DistanceRecord::class),
        )

        fun isAvailable(context: Context): Boolean =
            HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }
}
