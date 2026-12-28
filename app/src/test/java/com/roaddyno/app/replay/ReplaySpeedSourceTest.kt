package com.roaddyno.app.replay

import com.roaddyno.app.domain.model.SpeedSample
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplaySpeedSourceTest {

    @Test
    fun replaysAllSamplesAtMaxSpeed() = runBlocking {
        val recorded = (0 until 50).map { i ->
            SpeedSample(timestampNs = i * 50_000_000L, speedMps = 10.0 + i * 0.1)
        }
        val source = ReplaySpeedSource(recorded, ReplayMode.MAX_SPEED)
        val job = launch { source.start() }
        val received = source.samples.take(50).toList()
        job.join()
        assertEquals(50, received.size)
        assertEquals(recorded.map { it.speedMps }, received.map { it.speedMps })
    }
}
