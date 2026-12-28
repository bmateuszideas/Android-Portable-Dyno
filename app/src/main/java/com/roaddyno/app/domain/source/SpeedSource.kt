package com.roaddyno.app.domain.source

import com.roaddyno.app.domain.model.SpeedSample
import kotlinx.coroutines.flow.Flow

/** Abstraction over where speed samples come from (phone GNSS, replay, ...). */
interface SpeedSource {
    val samples: Flow<SpeedSample>

    suspend fun start()

    suspend fun stop()
}
