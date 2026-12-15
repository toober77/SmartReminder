package com.github.toober77.smartreminder.schedule

import java.time.Instant
import java.time.ZoneId

object DefaultTimes {
    /**
     * 下一個整點；若距離現在不到 5 分鐘，就再往後一小時（例如 10:20 → 11:00，10:57 → 12:00）。
     */
    fun nextRoundHour(now: Long, zone: ZoneId): Long {
        val z = Instant.ofEpochMilli(now).atZone(zone)
        var next = z.withMinute(0).withSecond(0).withNano(0).plusHours(1)
        if (next.toInstant().toEpochMilli() - now < 5 * 60_000L) next = next.plusHours(1)
        return next.toInstant().toEpochMilli()
    }
}
