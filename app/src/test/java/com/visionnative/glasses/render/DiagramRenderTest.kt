package com.visionnative.glasses.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.visionnative.glasses.geometry.GeometryDiagramView
import com.visionnative.glasses.geometry.GeometryRequests
import com.visionnative.glasses.geometry.GeometryScene
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the real GeometryDiagramView with Robolectric native graphics (JVM, not the glasses) at the measured
 * Rokid content size, writes PNGs to app/build/diagrams for visual review, and asserts every figure draws strokes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [32], qualifiers = "w320dp-h427dp-hdpi")
class DiagramRenderTest {
    private val cases = linkedMapOf(
        "cube" to ("cube" to listOf("edge" to "4")),
        "rectangular_prism" to ("rectangular_prism" to listOf("length" to "6", "width" to "4", "height" to "5", "space_diagonal" to "AC1")),
        "right_triangular_prism" to ("right_triangular_prism" to listOf("AB" to "3", "BC" to "4", "CA" to "5", "height" to "6")),
        "regular_pyramid_4" to ("regular_pyramid" to listOf("sides" to "4", "base_side" to "6", "height" to "4", "apothem_segment" to "true")),
        "regular_pyramid_4_lateral_edge" to ("regular_pyramid" to listOf("sides" to "4", "vertices" to "ABCD", "base_side" to "6", "lateral_edge" to "5", "apothem_segment" to "true")),
        "regular_pyramid_3" to ("regular_pyramid" to listOf("sides" to "3", "base_side" to "6", "lateral_edge" to "5")),
        "cylinder" to ("cylinder" to listOf("radius" to "3", "height" to "7", "axial_section" to "true")),
        "cone" to ("cone" to listOf("radius" to "3", "height" to "4")),
        "sphere" to ("sphere" to listOf("radius" to "5")),
        "frustum" to ("conical_frustum" to emptyList()),
        "prism_schematic" to ("prism" to listOf("sides" to "4")),
        "pyramid_schematic" to ("pyramid" to listOf("sides" to "3")),
        "pyramid_no_dims" to ("regular_pyramid" to listOf("sides" to "4")),
        "triangle_altitude" to ("triangle" to listOf("AB" to "6", "BC" to "8", "CA" to "10", "altitude_from" to "B", "altitude_foot" to "H")),
        "icosahedron" to ("icosahedron" to listOf("edge" to "2")),
    )

    private fun render(scene: GeometryScene?, w: Int = 432, h: Int = 400): Bitmap {
        val view = GeometryDiagramView(ApplicationProvider.getApplicationContext())
        view.setScene(scene)
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    private fun lit(b: Bitmap): Int { var n = 0; for (y in 0 until b.height) for (x in 0 until b.width) if ((b.getPixel(x, y) shr 8 and 255) > 80) n++; return n }

    @Test fun rendersEveryTemplate() {
        val out = File("build/diagrams").apply { mkdirs() }
        val report = StringBuilder()
        for ((name, req) in cases) {
            val result = runCatching { GeometryRequests.resolve(req.first, req.second, "ru") }
            val scene = result.getOrNull()?.scene
            val bmp = render(scene)
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            report.append("$name: ${result.exceptionOrNull()?.let { "ERROR ${it.javaClass.simpleName} ${it.message}" } ?: "objects=${scene?.objects?.size}"} lit=${lit(bmp)}\n")
        }
        File(out, "report.txt").writeText(report.toString())
        println(report)
        assertTrue(report.toString(), report.lines().filter { it.isNotBlank() }.all { !it.contains("ERROR") && it.substringAfter("lit=").toInt() > 400 })
    }

    /** Real gpt-6.2-sol reply captured on the glasses (SABCD, AB=6, SA=5) whose parse failed on-device. */
    @Test fun realPyramidReplyParsesAndDraws() {
        val json = javaClass.classLoader!!.getResource("replies/pyramid_ru.json").readText()
        val prepared = com.visionnative.glasses.ai.AnalysisRecovery.prepare(
            com.visionnative.glasses.ai.AiReply("resp_test", json), com.visionnative.glasses.math.LearningSubject.GEOMETRY)
        val q = prepared.mathematics!!.questions.single()
        val scene = q.scene
        val bmp = render(scene)
        File("build/diagrams").mkdirs()
        File("build/diagrams/real_pyramid_reply.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        File("build/diagrams/real_pyramid_reply.txt").writeText("readable:\n${prepared.readable}\n\nobjects: ${scene?.objects?.map { it.id }}")
        assertTrue("no scene drawn", scene != null && lit(bmp) > 400)
        // Feed blocks for a browser preview of the chat-style result (same renderer.js/render.css as the app).
        val png = java.io.ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val blocks = com.visionnative.glasses.math.MathFeed.blocks(q, 0, 1, "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(png),
            com.visionnative.glasses.geometry.DrawSteps.auto(scene!!, q.language).let { if (q.drawSteps.isNotEmpty()) q.drawSteps else it }, "", "")
        File("build/diagrams/feed.json").writeText(com.google.gson.Gson().toJson(blocks))
        assertTrue(blocks.map { it["t"] }.let { it.indexOf("img") < it.indexOf("h") && it.contains("answer") })
    }
}
