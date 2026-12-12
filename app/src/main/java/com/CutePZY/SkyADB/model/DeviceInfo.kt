package com.CutePZY.SkyADB.model

import com.CutePZY.SkyADB.R
import com.CutePZY.SkyADB.i18n.appString

data class DeviceInfo(
    val brand: String = appString(R.string.unknown),
    val model: String = appString(R.string.unknown),
    val androidVersion: String = appString(R.string.unknown),
    val sdk: String = appString(R.string.unknown),
    val abi: String = appString(R.string.unknown),
    val resolution: String = appString(R.string.unknown),
    val battery: String = appString(R.string.unknown),
)
