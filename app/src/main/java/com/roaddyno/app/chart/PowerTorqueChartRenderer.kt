package com.roaddyno.app.chart

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.roaddyno.app.dyno.DynoResult
import com.roaddyno.app.dyno.RunConfiguration

/**
 * Renders the dyno result as a PNG-ready bitmap: engine RPM (or speed) on the X axis,
 * two lines on one chart — corrected torque [Nm] (left axis) and corrected power [kW]
 * (right axis), i.e. after subtracting coast-down losses. No third-party chart library.
 */
object PowerTorqueChartRenderer {

    const val WIDTH_PX = 1600
    const val HEIGHT_PX = 1000

    private const val MARGIN_LEFT = 150f
    private const val MARGIN_RIGHT = 150f
    private const val MARGIN_TOP = 110f
    private const val MARGIN_BOTTOM = 120f

    private val COLOR_TORQUE = Color.rgb(30, 100, 220)
    private val COLOR_POWER = Color.rgb(210, 40, 40)
    private val COLOR_AXIS = Color.rgb(60, 60, 60)
    private val COLOR_GRID = Color.rgb(220, 220, 220)
    private val COLOR_TEXT = Color.rgb(40, 40, 40)

    fun render(result: DynoResult, config: RunConfiguration): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val plotWidth = WIDTH_PX - MARGIN_LEFT - MARGIN_RIGHT
        val plotHeight = HEIGHT_PX - MARGIN_TOP - MARGIN_BOTTOM

        val useRpm = config.calibration != null
        val xValues = result.points.map { if (useRpm) it.rpm ?: it.speedKmh else it.speedKmh }
        // Corrected (after coast-down losses) is the primary series; without a usable
        // coast-down, fall back to wheel values and say so on the chart.
        val hasCoast = result.points.any { it.correctedTorqueNm != null }
        val torquePoints = result.points.mapNotNull { p ->
            (p.correctedTorqueNm ?: p.wheelTorqueNm.let { if (hasCoast) null else it })?.let { t ->
                (p.rpm ?: p.speedKmh) to t
            }
        }
        val powerPoints = result.points.mapNotNull { p ->
            (p.correctedPowerKw ?: p.wheelPowerKw.let { if (hasCoast) null else it })?.let { w ->
                (p.rpm ?: p.speedKmh) to w
            }
        }
        val seriesNote = if (hasCoast) "Moment skorygowany [Nm]" to "Moc skorygowana [kW]"
        else "Moment na kołach [Nm] (brak wybiegu)" to "Moc na kołach [kW] (brak wybiegu)"

        val xAxis = ChartGeometry.xAxis(xValues.maxOrNull() ?: 1.0, MARGIN_LEFT, plotWidth)
        val torqueAxis = ChartGeometry.yAxis(torquePoints.maxOfOrNull { it.second } ?: 1.0, MARGIN_TOP, plotHeight)
        val powerAxis = ChartGeometry.yAxis(powerPoints.maxOfOrNull { it.second } ?: 1.0, MARGIN_TOP, plotHeight)

        val textPaint = Paint().apply {
            color = COLOR_TEXT
            textSize = 30f
            isAntiAlias = true
        }
        val gridPaint = Paint().apply {
            color = COLOR_GRID
            strokeWidth = 2f
        }
        val axisPaint = Paint().apply {
            color = COLOR_AXIS
            strokeWidth = 3f
        }

        // Grid + X labels (6 divisions)
        for (i in 0..6) {
            val xv = xAxis.min + (xAxis.max - xAxis.min) * i / 6.0
            val px = xAxis.project(xv)
            canvas.drawLine(px, MARGIN_TOP, px, MARGIN_TOP + plotHeight, gridPaint)
            val label = if (useRpm) xv.toInt().toString() else "%.0f".format(xv)
            canvas.drawText(label, px - textPaint.measureText(label) / 2, MARGIN_TOP + plotHeight + 45f, textPaint)
        }
        // Grid + left Y labels (torque, 5 divisions)
        for (i in 0..5) {
            val yv = torqueAxis.min + (torqueAxis.max - torqueAxis.min) * i / 5.0
            val py = torqueAxis.projectY(yv)
            canvas.drawLine(MARGIN_LEFT, py, MARGIN_LEFT + plotWidth, py, gridPaint)
            val label = "%.0f".format(yv)
            canvas.drawText(label, MARGIN_LEFT - 20f - textPaint.measureText(label), py + 10f, textPaint)
        }
        // Right Y labels (power)
        for (i in 0..5) {
            val yv = powerAxis.min + (powerAxis.max - powerAxis.min) * i / 5.0
            val py = powerAxis.projectY(yv)
            val label = "%.0f".format(yv)
            canvas.drawText(label, MARGIN_LEFT + plotWidth + 20f, py + 10f, textPaint)
        }

        // Axes
        canvas.drawLine(MARGIN_LEFT, MARGIN_TOP, MARGIN_LEFT, MARGIN_TOP + plotHeight, axisPaint)
        canvas.drawLine(MARGIN_LEFT, MARGIN_TOP + plotHeight, MARGIN_LEFT + plotWidth, MARGIN_TOP + plotHeight, axisPaint)
        canvas.drawLine(MARGIN_LEFT + plotWidth, MARGIN_TOP, MARGIN_LEFT + plotWidth, MARGIN_TOP + plotHeight, axisPaint)

        // Axis titles
        val titlePaint = Paint().apply { color = COLOR_TEXT; textSize = 36f; isAntiAlias = true; isFakeBoldText = true }
        val xTitle = if (useRpm) "Obroty silnika [RPM]" else "Prędkość [km/h]"
        canvas.drawText(xTitle, MARGIN_LEFT + plotWidth / 2 - titlePaint.measureText(xTitle) / 2, HEIGHT_PX - 25f, titlePaint)
        canvas.drawText("Moment [Nm]", 20f, MARGIN_TOP - 30f, titlePaint)
        val powerTitle = "Moc [kW]"
        canvas.drawText(powerTitle, WIDTH_PX - MARGIN_RIGHT + 20f, MARGIN_TOP - 30f, titlePaint)

        drawSeries(canvas, torquePoints, xAxis, torqueAxis, COLOR_TORQUE)
        drawSeries(canvas, powerPoints, xAxis, powerAxis, COLOR_POWER)

        // Legend + peaks
        val legendPaint = Paint().apply { strokeWidth = 8f; isAntiAlias = true }
        val legendText = Paint().apply { color = COLOR_TEXT; textSize = 32f; isAntiAlias = true }
        canvas.drawLine(MARGIN_LEFT + 30f, 40f, MARGIN_LEFT + 110f, 40f, legendPaint.apply { color = COLOR_TORQUE })
        canvas.drawText(seriesNote.first, MARGIN_LEFT + 130f, 52f, legendText)
        canvas.drawLine(MARGIN_LEFT + 30f, 85f, MARGIN_LEFT + 110f, 85f, legendPaint.apply { color = COLOR_POWER })
        canvas.drawText(seriesNote.second, MARGIN_LEFT + 130f, 97f, legendText)

        val peakText = buildString {
            append(config.vehicleName.ifBlank { "Pomiar" })
            result.peakCorrectedTorqueNm?.let { append("  •  max moment: %.1f Nm".format(it)) }
            result.peakCorrectedPowerKw?.let { append("  •  max moc: %.1f kW".format(it)) }
            result.din70020Factor?.let {
                append("  •  DIN 70020 k=%.4f".format(it))
                result.peakCorrectedPowerKwDin?.let { w -> append(" (%.1f kW)".format(w)) }
            }
        }
        canvas.drawText(peakText, MARGIN_LEFT, HEIGHT_PX - 70f, legendText)

        return bitmap
    }

    private fun drawSeries(
        canvas: Canvas,
        points: List<Pair<Double, Double>>,
        xAxis: ChartGeometry.Axis,
        yAxis: ChartGeometry.Axis,
        color: Int,
    ) {
        if (points.size < 2) return
        val paint = Paint().apply {
            this.color = color
            strokeWidth = 6f
            style = Paint.Style.STROKE
            isAntiAlias = true
        }
        val path = Path()
        points.forEachIndexed { index, (x, y) ->
            val px = xAxis.project(x)
            val py = yAxis.projectY(y)
            if (index == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        canvas.drawPath(path, paint)
    }
}
