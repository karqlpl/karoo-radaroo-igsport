package com.tiagodias.igpsportkaroo

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import com.tiagodias.igpsportkaroo.ble.LightLink
import com.tiagodias.igpsportkaroo.ble.LinkEvent
import com.tiagodias.igpsportkaroo.light.LightHub
import com.tiagodias.igpsportkaroo.light.LightSession
import com.tiagodias.igpsportkaroo.protocol.Crc8
import com.tiagodias.igpsportkaroo.protocol.Hex
import com.tiagodias.igpsportkaroo.protocol.ProtoWire
import com.tiagodias.igpsportkaroo.ui.FieldUi
import com.tiagodias.igpsportkaroo.ui.Language
import com.tiagodias.igpsportkaroo.ui.LightField
import com.tiagodias.igpsportkaroo.ui.ModeGrid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The pages and ride fields drawn at the Karoo 3's size, against a pretend SR mini. Pictures go to build/screens. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w320dp-h533dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    private class Link : LightLink {
        val events = MutableSharedFlow<LinkEvent>(replay = 16, extraBufferCapacity = 64)
        override fun connect(address: String) = events
        override fun send(frame: ByteArray) = true
    }

    private val link = Link()
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    private fun reply(sub: Int, body: ByteArray): ByteArray {
        val payload = ProtoWire.varintField(1, 106) + ProtoWire.varintField(2, 2) + ProtoWire.varintField(3, sub.toLong()) + body
        val header = Hex.decode("01 6A 00 FF 02 FF FF 00 00 00 01 FF FF FF FF FF FF FF FF 00")
        header[2] = sub.toByte()
        header[8] = payload.size.toByte()
        header[9] = Crc8.maxim(payload).toByte()
        header[19] = Crc8.maxim(header, 0, 19).toByte()
        return header + payload
    }

    private fun field(n: Int, v: Int) = ProtoWire.varintField(n, v.toLong())
    private fun report(sub: Int, body: ByteArray) { link.events.tryEmit(LinkEvent.Fragment(reply(sub, body))) }

    @Before
    fun connect() {
        LightHub.session = LightSession(link, "addr", scope).also { it.start() }
        link.events.tryEmit(LinkEvent.Connected)
        report(2, ProtoWire.messageField(13, field(1, 18)))
        report(6, ProtoWire.messageField(15, field(13, 78)))
        report(4, listOf(4 to 1, 7 to 1, 21 to 0).fold(ByteArray(0)) { a, (id, on) -> a + ProtoWire.messageField(9, field(1, id) + field(2, on)) })
    }

    @After
    fun tearDown() {
        LightHub.session?.stop()
        LightHub.session = null
        scope.cancel()
        Language.current = Language.EN
    }

    private fun declare(vararg modes: Int) =
        report(1, modes.fold(ByteArray(0)) { a, m -> a + ProtoWire.messageField(6, field(1, m) + field(3, 1)) })

    private fun <T : Activity> open(type: Class<T>): T =
        Robolectric.buildActivity(type).setup().get().also { shadowOf(android.os.Looper.getMainLooper()).idle() }

    private fun views(root: View): List<View> =
        listOf(root) + if (root is ViewGroup) (0 until root.childCount).flatMap { views(root.getChildAt(it)) } else emptyList()

    private fun Activity.all() = views(findViewById(android.R.id.content))
    private fun Activity.button(label: String) = all().filterIsInstance<Button>().first { it.text.toString() == label }

    private fun save(view: View, name: String) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(0xFF0E1113.toInt()) }.also(view::draw)
        File("build/screens").apply { mkdirs() }.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The whole scrolled page, not just the visible part. */
    private fun savePage(activity: Activity, name: String) {
        val page = activity.all().filterIsInstance<ScrollView>().first().getChildAt(0)
        page.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        page.layout(0, 0, page.measuredWidth, page.measuredHeight)
        save(page, name)
    }

    @Test
    fun `app page shows every mode and turns the chosen brake alert green`() {
        declare(1, 2, 3, 4, 5, 18)
        val page = open(MainActivity::class.java)
        assertTrue(page.button("COMET").isSelected)
        page.button("WATER\nFALL").performClick()
        page.button("Flash").performClick()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertEquals(listOf(false, false, true), listOf("Off", "Steady", "Flash").map { page.button(it).isSelected })
        assertTrue(page.button("WATER\nFALL").isSelected)
        page.button("Show light data").performClick()
        savePage(page, "app")
        // Every mode button is really visible, also those in a row that isn't full (once drawn 0 px high).
        listOf("HIGH", "MID", "LOW", "FLASH\nHI", "FLASH\nLO", "COMET", "WATER\nFALL", "OFF").forEach {
            assertTrue(it, page.button(it).height >= 60 && (page.button(it).parent as View).height >= 60)
        }
    }

    @Test
    fun `custom page is never blank`() {
        val page = open(CustomModesActivity::class.java)
        assertTrue(page.all().filterIsInstance<TextView>().any { it.text.toString() == page.getString(R.string.custom_reading) })
        savePage(page, "custom-unknown")
    }

    @Test
    fun `custom page edits a slot the light answers for without declaring it`() {
        declare(1, 2, 3, 4, 5, 18, 19)
        fun pattern(type: Int, vararg extra: ByteArray) = ProtoWire.messageField(
            3, extra.fold(field(1, type) + ProtoWire.messageField(2, field(1, 2) + field(2, 60))) { a, b -> a + b },
        )
        report(3, ProtoWire.messageField(8, field(1, 64) + field(2, 1) + pattern(0) + pattern(1, ProtoWire.messageField(3, field(1, 2)), ProtoWire.messageField(4, field(1, 30)))))
        val page = open(CustomModesActivity::class.java)
        page.button("Show on light")
        savePage(page, "custom")
    }

    /** A light that is connected but answers nothing at all. */
    private fun silentLight() {
        LightHub.session!!.stop()
        val silent = Link()
        LightHub.session = LightSession(silent, "addr", scope).also { it.start() }
        silent.events.tryEmit(LinkEvent.Connected)
        Thread.sleep(6_500) // the session's own clock is real here
    }

    @Test
    fun `a silent light still leaves usable, explained pages, in Polish`() {
        val context = RuntimeEnvironment.getApplication()
        silentLight()
        Settings(context).language = Language.PL
        val page = open(MainActivity::class.java)
        assertTrue(page.button("KOMETA").isEnabled)
        page.all().filterIsInstance<Button>().first { it.text.toString() == "Wł." }.performClick()
        assertEquals(1, LightHub.session!!.state.value.smartConfigs[7])
        savePage(page, "app-pl")
        val custom = open(CustomModesActivity::class.java)
        custom.button("Odczytaj ponownie")
        savePage(custom, "custom-pl")
        page.button("English").performClick()
        assertEquals(Language.EN, Settings(context).language)
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    fun `ride fields draw`() {
        report(5, ProtoWire.messageField(14, field(1, 200)))
        val ui = FieldUi.from(LightHub.session!!.state.value)
        assertEquals("78%  ·  3h 20m left", ui.footer)
        drawFields(ui, "")
        drawFields(FieldUi.from(LightHub.session!!.state.value, Language.PL), "-pl")
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun drawFields(ui: FieldUi, suffix: String) {
        val context = RuntimeEnvironment.getApplication()
        listOf("field-all-modes" to 180, "field-controls" to 110).forEach { (name, height) ->
            val size = DpSize(320.dp, height.dp)
            val remote = runBlocking {
                GlanceRemoteViews().compose(context, size) { if (name == "field-all-modes") ModeGrid(ui, true, size) else LightField(ui, true) }
            }.remoteViews
            val parent = FrameLayout(context)
            parent.addView(remote.apply(context, parent))
            val h = (height * 1.5f).toInt()
            parent.measure(View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            parent.layout(0, 0, 480, h)
            save(parent, name + suffix)
        }
    }
}
