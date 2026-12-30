package com.eldercare.robot.data

/**
 * 参考位置状态：定位权限被拒绝或未获取时，统一使用演示位置并显式标注，不伪造设备定位。
 * 与后端 TenantDistanceService 的演示基准坐标保持一致。
 */
object DeviceLocationState {
    data class State(
        val lat: Double,
        val lng: Double,
        val source: String,
        val note: String,
    )

    val DEMO = State(30.2741, 120.1551, "DEMO", "演示位置 · 定位权限未授予")

    @Volatile
    var current: State = DEMO
        private set

    fun useDevice(lat: Double, lng: Double) {
        current = State(lat, lng, "DEVICE", "设备定位")
    }

    fun useDemo() {
        current = DEMO
    }

    fun query(): Pair<Double?, Double?> =
        if (current.source == "DEVICE") current.lat to current.lng else null to null
}
