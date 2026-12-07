package com.example.chaskirider.platform

import android.content.res.AssetManager
import com.example.chaskirider.feature.orders.domain.DemandZone
import android.location.Location
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

class DemoDemandForecast(private val assets: AssetManager) {
    private val data by lazy {
        assets.open("demo_demand.json").bufferedReader().use { JSONObject(it.readText()) }
    }

    // Reuse the pickup coordinates from the Lima catalogue. Nearby shops share a sector.
    private val pickupSectors by lazy {
        val sectors = mutableListOf<DemandZone>()
        val orders = assets.open("demo_orders_lima.json").bufferedReader().use { JSONArray(it.readText()) }
        val shops = mutableMapOf<String, DemandZone>()
        for (i in 0 until orders.length()) {
            val order = orders.getJSONObject(i)
            val point = order.getJSONObject("pickup")
            val lat = point.getDouble("latitude")
            val lng = point.getDouble("longitude")
            val shop = "$lat,$lng"
            if (shop in shops) continue
            val nearest = sectors.minByOrNull { distance(it, lat, lng) }
            shops[shop] = if (nearest != null && distance(nearest, lat, lng) < 1200) nearest
            else DemandZone(shop, order.getString("pickupZone"), "", lat, lng, 450, 0).also { sectors.add(it) }
        }
        shops
    }

    private fun distance(zone: DemandZone, lat: Double, lng: Double): Float {
        val result = FloatArray(1)
        Location.distanceBetween(zone.latitude, zone.longitude, lat, lng, result)
        return result[0]
    }

    fun pendingDemoZones(now: Long): List<DemandZone> {
        // Each batch stays pending for ten minutes. Half the window rolls over every five.
        val batch = now / 300_000
        val counts = mutableMapOf<DemandZone, Int>()
        for ((shop, sector) in pickupSectors) {
            for (slot in batch - 1..batch) {
                val random = Random(slot * 31 + shop.hashCode())
                if (random.nextDouble() < 0.45) {
                    counts[sector] = counts.getOrDefault(sector, 0) + random.nextInt(1, 10)
                }
            }
        }
        return counts.map { (sector, count) ->
            sector.copy(updatedAt = now, level = when {
                count >= 8 -> "HIGH"
                count >= 4 -> "MEDIUM"
                else -> "LOW"
            })
        }
    }

    private val hoursByWeeklySlot by lazy {
        val hours = data.getJSONObject("hours")
        hours.keys().asSequence().map(String::toLong).sorted()
            .associateBy { Math.floorMod(it, 168L) }
    }

    fun zones(hour: Long): List<DemandZone> {
        val hours = data.getJSONObject("hours")
        val historicalHour = hoursByWeeklySlot[Math.floorMod(hour, 168L)]
        val values = hours.optJSONObject(hour.toString())
            ?: historicalHour?.let { hours.optJSONObject(it.toString()) }
            ?: return emptyList()
        val centers = data.getJSONObject("centers")
        return values.keys().asSequence().mapNotNull { id ->
            val count = values.getDouble(id)
            val level = when {
                count >= 8 -> "HIGH"
                count >= 4 -> "MEDIUM"
                count >= 1 -> "LOW"
                else -> return@mapNotNull null
            }
            val center = centers.getJSONArray(id)
            DemandZone(id, center.getString(0), "", center.getDouble(1), center.getDouble(2),
                600, hour * 3_600_000L, level)
        }.toList()
    }
}
