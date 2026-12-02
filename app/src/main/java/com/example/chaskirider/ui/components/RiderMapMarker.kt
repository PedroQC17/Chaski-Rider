package com.example.chaskirider.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import com.example.chaskirider.R
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory

internal fun riderMapMarker(context: Context): BitmapDescriptor {
    val icon = BitmapFactory.decodeResource(context.resources, R.drawable.map_rider_scooter)
    return BitmapDescriptorFactory.fromBitmap(icon)
}
