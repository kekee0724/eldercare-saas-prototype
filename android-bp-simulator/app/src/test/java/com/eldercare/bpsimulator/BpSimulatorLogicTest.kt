package com.eldercare.bpsimulator

import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.BpLevel
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.CatalogSource
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.MeasurementPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class BpSimulatorLogicTest {

    @Test
    fun presetsMatchThresholdsAndNewRanges() {
        val byKey = BpSimulatorLogic.presets.associateBy { it.key }
        assertEquals(listOf("normal", "high", "critical", "low"), byKey.keys.toList())
        assertEquals(BpLevel.NORMAL, BpSimulatorLogic.classify(byKey["normal"]!!.systolic, byKey["normal"]!!.diastolic))
        assertEquals(BpLevel.HIGH, BpSimulatorLogic.classify(byKey["high"]!!.systolic, byKey["high"]!!.diastolic))
        assertEquals(BpLevel.CRITICAL, BpSimulatorLogic.classify(byKey["critical"]!!.systolic, byKey["critical"]!!.diastolic))
        assertEquals(BpLevel.LOW, BpSimulatorLogic.classify(byKey["low"]!!.systolic, byKey["low"]!!.diastolic))
        byKey.values.forEach { preset ->
            assertNull(BpSimulatorLogic.validateReading(preset.systolic, preset.diastolic, preset.heartRate))
        }
    }

    @Test
    fun thresholdBoundariesFollowBackendDemoRules() {
        assertEquals(BpLevel.NORMAL, BpSimulatorLogic.classify(139, 89))
        assertEquals(BpLevel.HIGH, BpSimulatorLogic.classify(140, 90))
        assertEquals(BpLevel.CRITICAL, BpSimulatorLogic.classify(180, 110))
        assertEquals(BpLevel.NORMAL, BpSimulatorLogic.classify(90, 60))
        assertEquals(BpLevel.LOW, BpSimulatorLogic.classify(89, 59))
    }

    @Test
    fun validateReadingUsesExactContractRanges() {
        assertNull(BpSimulatorLogic.validateReading(60, 40, 40))
        assertNull(BpSimulatorLogic.validateReading(260, 160, 180))
        assertNull(BpSimulatorLogic.validateReading(152, 96, 88))
        assertTrue(BpSimulatorLogic.validateReading(59, 40, 72)!!.contains("60 到 260"))
        assertTrue(BpSimulatorLogic.validateReading(261, 100, 72)!!.contains("60 到 260"))
        assertTrue(BpSimulatorLogic.validateReading(120, 39, 72)!!.contains("40 到 160"))
        assertTrue(BpSimulatorLogic.validateReading(120, 161, 72)!!.contains("40 到 160"))
        assertTrue(BpSimulatorLogic.validateReading(120, 80, 39)!!.contains("40 到 180"))
        assertTrue(BpSimulatorLogic.validateReading(120, 80, 181)!!.contains("40 到 180"))
        assertTrue(BpSimulatorLogic.validateReading(85, 85, 72)!!.contains("收缩压要大于舒张压"))
        assertTrue(BpSimulatorLogic.validateReading(BpSimulatorLogic.INVALID_INPUT, 82, 72)!!.contains("60 到 260"))
    }

    @Test
    fun clampAndDisplayHandleStepperAndEmptyInput() {
        assertEquals(60, BpSimulatorLogic.clamp("systolic", 12))
        assertEquals(260, BpSimulatorLogic.clamp("systolic", 999))
        assertEquals(160, BpSimulatorLogic.clamp("diastolic", 999))
        assertEquals(180, BpSimulatorLogic.clamp("heartRate", 999))
        assertEquals("", BpSimulatorLogic.displayOf(BpSimulatorLogic.INVALID_INPUT))
        assertEquals("128", BpSimulatorLogic.displayOf(128))
        assertEquals(60f, BpSimulatorLogic.sliderValueOf(BpSimulatorLogic.INVALID_INPUT, BpSimulatorLogic.SYSTOLIC_RANGE))
        assertEquals(152f, BpSimulatorLogic.sliderValueOf(152, BpSimulatorLogic.SYSTOLIC_RANGE))
        assertEquals(2, BpSimulatorLogic.STEP)
    }

    @Test
    fun twoPhaseInflateDeflateTimelineAndCancelReadiness() {
        assertEquals(3_000L, BpSimulatorLogic.INFLATE_DURATION_MS)
        assertEquals(2_000L, BpSimulatorLogic.DEFLATE_DURATION_MS)
        assertEquals(5_000L, BpSimulatorLogic.MEASURE_DURATION_MS)
        assertEquals(50, BpSimulatorLogic.MEASURE_STEPS)
        assertEquals(MeasurementPhase.IDLE, BpSimulatorLogic.phaseOf(0f))
        assertEquals(MeasurementPhase.INFLATING, BpSimulatorLogic.phaseOf(0.3f))
        assertEquals(MeasurementPhase.INFLATING, BpSimulatorLogic.phaseOf(0.599f))
        assertEquals(MeasurementPhase.DEFLATING, BpSimulatorLogic.phaseOf(0.6f))
        assertEquals(MeasurementPhase.DEFLATING, BpSimulatorLogic.phaseOf(0.8f))
        assertEquals(MeasurementPhase.COMPLETE, BpSimulatorLogic.phaseOf(1f))
        assertEquals(5, BpSimulatorLogic.remainingSeconds(0f))
        assertEquals(2, BpSimulatorLogic.remainingSeconds(0.6f))
        assertEquals(1, BpSimulatorLogic.remainingSeconds(0.9f))
        assertEquals(0, BpSimulatorLogic.remainingSeconds(1f))
        assertEquals(0, BpSimulatorLogic.phasePercent(0.6f))
        assertEquals(50, BpSimulatorLogic.phasePercent(0.8f))
    }

    @Test
    fun autoReportIntervalsAndCatalogSourceLabels() {
        assertEquals(listOf(1L, 5L, 15L), BpSimulatorLogic.AUTO_REPORT_INTERVALS_MINUTES)
        assertEquals(5L, BpSimulatorLogic.DEFAULT_AUTO_REPORT_INTERVAL_MINUTES)
        assertEquals("公网目录", CatalogSource.LIVE.label)
        assertTrue(CatalogSource.FALLBACK.label.contains("内置演示目录兜底"))
    }

    @Test
    fun speechTextStatesNumbersAndMedicalBoundary() {
        val text = BpSimulatorLogic.speechText(152, 96, 88, BpLevel.HIGH)
        assertTrue(text.contains("152 比 96"))
        assertTrue(text.contains("88 次每分"))
        assertTrue(text.contains("非医疗诊断依据"))
    }

    @Test
    fun friendlyErrorHidesTechnicalDetails() {
        val timeout = BpSimulatorLogic.friendlyError(SocketTimeoutException("timeout"))
        val offline = BpSimulatorLogic.friendlyError(IOException("Failed to connect to /127.0.0.1:18088"))
        assertEquals("服务响应有点慢，请稍等一下再点重试。", timeout)
        assertEquals("暂时连不上服务，请检查手机网络后稍后再试。", offline)
        assertFalse(offline.contains("127.0.0.1"))
        assertFalse(offline.contains("18088"))
        assertFalse(offline.contains("IOException"))
    }

    @Test
    fun deliveryModesAreHonestAboutLoopbackMqttBroker() {
        assertEquals("MQTT", BpSimulatorLogic.DEFAULT_REPORT_MODE)
        val mqtt = BpSimulatorLogic.deliveryExplanation("MQTT")
        val http = BpSimulatorLogic.deliveryExplanation("HTTP")
        assertTrue(mqtt.contains("服务端发布到 MQTT 主题"))
        assertTrue(mqtt.contains("公网 MQTT Broker 只绑回环"))
        assertTrue(mqtt.contains("手机不直连 MQTT TCP"))
        assertTrue(http.contains("直连后端 HTTP 上报接口"))
        assertTrue(http.contains("同一演示库"))
    }

    @Test
    fun friendlyErrorKeepsRetryGuidanceWithoutTechnicalDetails() {
        val serverBusy = BpSimulatorLogic.friendlyError(IllegalStateException("HTTP 502 Bad Gateway"))
        assertTrue(serverBusy.contains("重试上报"))
        assertFalse(serverBusy.contains("502"))
        assertFalse(serverBusy.contains("Gateway"))
    }

    @Test
    fun elderAndDeviceCatalogAreConsistent() {
        assertEquals(2, BpSimulatorLogic.elders.size)
        assertEquals(2, BpSimulatorLogic.devices.size)
        assertEquals("BP-DEMO-001", BpSimulatorLogic.deviceForElder(1L).id)
        assertEquals("BP-DEMO-002", BpSimulatorLogic.deviceForElder(4L).id)
        assertEquals("DEMO-BP-100", BpSimulatorLogic.deviceForElder(1L).model)
    }
}
