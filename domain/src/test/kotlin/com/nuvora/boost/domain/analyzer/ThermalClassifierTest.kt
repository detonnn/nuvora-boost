package com.nuvora.boost.domain.analyzer

import com.nuvora.boost.domain.model.ThermalCondition
import org.junit.Assert.assertEquals
import org.junit.Test

class ThermalClassifierTest {

    @Test
    fun `temperature bands map to conditions and zero means unknown`() {
        assertEquals(ThermalCondition.UNKNOWN, ThermalClassifier.fromTemperature(0f))
        assertEquals(ThermalCondition.NOMINAL, ThermalClassifier.fromTemperature(33f))
        assertEquals(ThermalCondition.LIGHT, ThermalClassifier.fromTemperature(38f))
        assertEquals(ThermalCondition.MODERATE, ThermalClassifier.fromTemperature(41f))
        assertEquals(ThermalCondition.SEVERE, ThermalClassifier.fromTemperature(44f))
        assertEquals(ThermalCondition.CRITICAL, ThermalClassifier.fromTemperature(46f))
    }

    @Test
    fun `system status NONE is overridden only when battery sensor is hot`() {
        assertEquals(ThermalCondition.NOMINAL, ThermalClassifier.fromSystemStatus(ThermalClassifier.STATUS_NONE, 36f))
        assertEquals(ThermalCondition.MODERATE, ThermalClassifier.fromSystemStatus(ThermalClassifier.STATUS_NONE, 42.2f))
    }

    @Test
    fun `system statuses map directly and unknown ints fall back to temperature`() {
        assertEquals(ThermalCondition.LIGHT, ThermalClassifier.fromSystemStatus(1, 30f))
        assertEquals(ThermalCondition.SEVERE, ThermalClassifier.fromSystemStatus(3, 30f))
        assertEquals(ThermalCondition.EMERGENCY, ThermalClassifier.fromSystemStatus(6, 30f))
        assertEquals(ThermalCondition.NOMINAL, ThermalClassifier.fromSystemStatus(99, 30f))
    }
}
