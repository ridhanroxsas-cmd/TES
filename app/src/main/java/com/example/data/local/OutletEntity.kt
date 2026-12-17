package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.OutletRecord

@Entity(tableName = "outlets")
data class OutletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rowOrder: Int,
    val skhName: String,
    val routeId: String = "",
    val muhName: String,
    val muhId: String = "",
    val cycle: String,
    val visitDay: String,
    val outletName: String,
    val outletCode: String,
    val barcodeValue: String = "",
    val latitude: String,
    val longitude: String,
    val latLong: String,
    val gpsAddress: String = ""
) {
    fun toDomain(): OutletRecord = OutletRecord(
        id = id,
        rowOrder = rowOrder,
        skhName = skhName,
        routeId = routeId,
        muhName = muhName,
        muhId = muhId,
        cycle = cycle,
        visitDay = visitDay,
        outletName = outletName,
        outletCode = outletCode,
        barcodeValue = barcodeValue,
        latitude = latitude,
        longitude = longitude,
        latLong = latLong,
        gpsAddress = gpsAddress
    )
}

fun OutletRecord.toEntity(): OutletEntity = OutletEntity(
    rowOrder = rowOrder,
    skhName = skhName,
    routeId = routeId,
    muhName = muhName,
    muhId = muhId,
    cycle = cycle,
    visitDay = visitDay,
    outletName = outletName,
    outletCode = outletCode,
    barcodeValue = barcodeValue,
    latitude = latitude,
    longitude = longitude,
    latLong = latLong,
    gpsAddress = gpsAddress
)
