package com.eldercare.bpsimulator

import com.eldercare.bpsimulator.logic.BpSimulatorLogic
import com.eldercare.bpsimulator.logic.BpSimulatorLogic.BpLevel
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
    fun presetsMatchThresholds() {
        val byKey = BpSimulatorLogic.presets.associateBy { it.key }
        assertEquals(BpLevel.NORMAL, BpSimulatorLogic.classify(byKey["normal"]!!.systolic, byKey["normal"]!!.diastolic))
        assertEquals(BpLevel.HIGH, BpSimulatorLogic.classify(byKey["high"]!!.systolic, byKey["high"]!!.diastolic))
        assertEquals(BpLevel.CRITICAL, BpSimulatorLogic.classify(byKey["critical"]!!.systolic, byKey["critical"]!!.diastolic))
        assertEquals(BpLevel.LOW, BpSimulatorLogic.classify(byKey["low"]!!.systolic, byKey["low"]!!.diastolic))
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
    fun validateReadingRejectsOutOfRangeAndInvertedValues() {
        assertNull(BpSimulatorLogic.validateReading(152, 96, 88))
        assertNull(BpSimulatorLogic.validateReading(60, 40, 30))
        assertNull(BpSimulatorLogic.validateReading(250, 180, 220))
        assertTrue(BpSimulatorLogic.validateReading(85, 85, 72)!!.contains("收缩压要大于舒张压"))
        assertTrue(BpSimulatorLogic.validateReading(59, 40, 72)!!.contains("60 到 250"))
        assertTrue(BpSimulatorLogic.validateReading(120, 181, 72)!!.contains("40 到 180"))
        assertTrue(BpSimulatorLogic.validateReading(120, 80, 221)!!.contains("30 到 220"))
    }

    @Test
    fun measurementPhasesFollowInflateAndDeflateTimeline() {
        assertEquals(MeasurementPhase.IDLE, BpSimulatorLogic.phaseOf(0f))
        assertEquals(MeasurementPhase.INFLATING, BpSimulatorLogic.phaseOf(0.3f))
        assertEquals(MeasurementPhase.DEFLATING, BpSimulatorLogic.phaseOf(0.8f))
        assertEquals(MeasurementPhase.COMPLETE, BpSimulatorLogic.phaseOf(1f))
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
    fun elderAndDeviceCatalogAreConsistent() {
        assertEquals(2, BpSimulatorLogic.elders.size)
        assertEquals(2, BpSimulatorLogic.devices.size)
        assertEquals("BP-DEMO-001", BpSimulatorLogic.deviceForElder(1L).id)
        assertEquals("BP-DEMO-002", BpSimulatorLogic.deviceForElder(4L).id)
        assertEquals("DEMO-BP-100", BpSimulatorLogic.deviceForElder(1L).model)
    }
}
