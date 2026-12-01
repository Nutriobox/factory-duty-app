package com.nutriobox.dutyallocation.data.breaks

import com.nutriobox.dutyallocation.data.remote.SupabaseRest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalTime
import kotlin.random.Random

/**
 * Today's punches for a worker (ordered-or-not), keyed by biometric id.
 *
 * [SupabasePunchSource] reads the real out/in punches the machine recorded;
 * [SeededPunchSource] fabricates plausible sequences for the local build.
 */
interface PunchSource {
    fun punchesFor(biometricId: String): List<LocalTime>

    /** Emits whenever the cached punches change (a poll refresh); seeded = once. */
    val updates: Flow<Unit>
}

/** Deterministic fake punches (arrival + a few out/in pairs, sometimes still out). */
class SeededPunchSource : PunchSource {
    override val updates: Flow<Unit> = flowOf(Unit)

    override fun punchesFor(biometricId: String): List<LocalTime> {
        val rnd = Random(biometricId.hashCode())
        val punches = mutableListOf(LocalTime.of(8, rnd.nextInt(0, 10))) // arrival
        var base = LocalTime.of(9, 0)
        repeat(rnd.nextInt(0, 4)) {
            val out = base.plusMinutes(rnd.nextInt(0, 40).toLong())
            val duration = (listOf(7, 15, 30).random(rnd) + rnd.nextInt(-2, 6)).coerceAtLeast(1)
            val back = out.plusMinutes(duration.toLong())
            punches += out
            punches += back
            base = back.plusMinutes(60)
        }
        if (rnd.nextInt(0, 3) == 0) punches += base.plusMinutes(rnd.nextInt(0, 20).toLong()) // currently out
        return punches
    }
}

/**
 * Real punch feed from Supabase: polls `today_punches` (biometric_id + local
 * HH:MM) and caches it; [punchesFor] reads the latest snapshot.
 */
class SupabasePunchSource : PunchSource {

    @Volatile
    private var cache: Map<String, List<LocalTime>> = emptyMap()

    override fun punchesFor(biometricId: String): List<LocalTime> = cache[biometricId].orEmpty()

    override val updates: Flow<Unit> = flow {
        while (true) {
            cache = fetch()
            emit(Unit)
            delay(POLL_INTERVAL_MS)
        }
    }.flowOn(Dispatchers.IO)

    private fun fetch(): Map<String, List<LocalTime>> = try {
        val text = SupabaseRest.rpc("today_punches", JSONObject())
        val rows = JSONArray(text)
        val map = HashMap<String, MutableList<LocalTime>>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val id = row.getString("biometric_id")
            val t = LocalTime.parse(row.getString("t")) // "HH:MM"
            map.getOrPut(id) { mutableListOf() }.add(t)
        }
        map
    } catch (e: Exception) {
        cache // keep last good snapshot on error
    }

    private companion object {
        const val POLL_INTERVAL_MS = 15_000L
    }
}

/** BreakRepository backed by the punch feed + the derivation rules. */
class DerivedBreakRepository(
    private val punches: PunchSource,
    private val schedule: ShiftSchedule = BreakSeed.defaultSchedules().getValue(Shift.SHIFT_1)
) : BreakRepository {

    override val updates: Flow<Unit> get() = punches.updates

    override fun breaksFor(biometricId: String): List<WorkerBreak> =
        BreakDeriver.derive(punches.punchesFor(biometricId), schedule)
}
