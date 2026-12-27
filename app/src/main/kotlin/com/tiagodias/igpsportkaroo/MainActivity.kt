package com.tiagodias.igpsportkaroo

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import com.tiagodias.igpsportkaroo.automation.RideStart
import com.tiagodias.igpsportkaroo.light.LightHub
import com.tiagodias.igpsportkaroo.protocol.BrakeAlert
import com.tiagodias.igpsportkaroo.protocol.CustomModeConfig
import com.tiagodias.igpsportkaroo.protocol.LightModes
import com.tiagodias.igpsportkaroo.protocol.LightState
import com.tiagodias.igpsportkaroo.protocol.SmartConfig
import com.tiagodias.igpsportkaroo.ui.FieldUi
import com.tiagodias.igpsportkaroo.ui.Language
import com.tiagodias.igpsportkaroo.ui.LightData
import com.tiagodias.igpsportkaroo.ui.SmartFeatures
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * The app page: BLE permissions (a Karoo extension is a service with no UI, so they are requested here), the
 * ride field's controls, the light's automatic features and the ride settings. The light part is rendered from
 * the same [FieldUi] model as the ride field.
 */
class MainActivity : Activity() {
    private val scope = MainScope()
    private var refreshJob: Job? = null
    private lateinit var settings: Settings

    private lateinit var permissionStatus: TextView
    private lateinit var headline: TextView
    private lateinit var footer: TextView
    private lateinit var autoNote: TextView
    private val brakeButtons = linkedMapOf<BrakeAlert, Button>()
    private lateinit var brakeError: TextView
    private lateinit var lightData: TextView
    private lateinit var modeGrid: LinearLayout
    private var renderedModes: List<FieldUi.ModeButton>? = null
    private var modeButtons = listOf<Button>()
    private lateinit var retry: Button
    private lateinit var features: LinearLayout
    private val featureSwitches = mutableMapOf<Int, Switch>()
    /** Under a switch the app can pause (auto sleep): says so while it is paused. */
    private val featureHints = mutableMapOf<Int, TextView>()
    private val rideStartChoices = RideStart.choices(LightModes.SR_MINI, hasAuto = false)
    private lateinit var rideStartLabels: ArrayAdapter<String>

    /** What is on screen: views are only updated when the state changes, the switch list when the features do. */
    private var renderedState: LightState? = null
    private var renderedFeatures: Any? = null

    override fun attachBaseContext(newBase: Context) {
        Language.current = Settings(newBase).language
        super.attachBaseContext(Language.current.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        val content = pageColumn()
        headline = text(size = 26f, bold = true).also(content::addView)
        footer = text(size = 16f).also(content::addView)
        permissionStatus = text(size = 14f).also(content::addView)
        autoNote = pageNote().also(content::addView)
        retry = pageButton().apply {
            setText(R.string.retry_connection)
            setOnClickListener { LightHub.session?.reconnectNow() }
        }
        content.addView(retry, wideButton())

        modeGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also(card(content, R.string.section_modes)::addView)
        addBrakeAlert(card(content, R.string.section_brake))
        content.addView(
            pageButton().apply {
                setText(R.string.customise_modes)
                setOnClickListener { startActivity(Intent(this@MainActivity, CustomModesActivity::class.java)) }
            },
            wideButton(),
        )
        features = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also(card(content, R.string.section_features)::addView)
        addRideSettings(card(content, R.string.section_ride))
        addLanguage(card(content, R.string.section_language))
        addLightData(card(content, R.string.section_data))
        addAboutSection(card(content, R.string.section_about))

        setContentView(ScrollView(this).apply { addView(content) })

        requestMissingPermissions()
        updatePermissionStatus()
    }

    private fun requestMissingPermissions() {
        val missing = Permissions.missing(this)
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), REQUEST_PERMISSIONS)
    }

    /** Polls the light's state only while the page is visible. */
    override fun onStart() {
        super.onStart()
        refreshJob?.cancel()
        refreshJob = scope.launch {
            while (isActive) {
                render(LightHub.session?.state?.value ?: LightState())
                delay(REFRESH_MS)
            }
        }
    }

    override fun onStop() {
        refreshJob?.cancel()
        refreshJob = null
        super.onStop()
    }

    /**
     * Reopened while alive (singleTask): the editor above is already closed, and [onResume] sets [onScreen]. The
     * Karoo's permission notification lands here too, so ask again for what is still missing, as a fresh start would.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestMissingPermissions()
    }

    override fun onResume() {
        super.onResume()
        onScreen = true
        // Not a prompt: onResume also follows the permission dialog, and asking again there would loop on a denial.
        updatePermissionStatus()
    }

    override fun onPause() {
        onScreen = false
        super.onPause()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        updatePermissionStatus()
    }

    private fun updatePermissionStatus() {
        permissionStatus.setText(R.string.perm_needed)
        permissionStatus.visibility = if (Permissions.missing(this).isEmpty()) View.GONE else View.VISIBLE
    }

    private fun wideButton() = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) }

    /** Every mode on its own button, three per row; rebuilt only when the light's list of modes changes. */
    private fun renderModes(ui: FieldUi) {
        if (renderedModes?.map { it.mode to it.label } != ui.modes.map { it.mode to it.label }) {
            modeGrid.removeAllViews()
            modeButtons = ui.modes.map { mode ->
                pageButton().apply {
                    text = mode.label
                    minHeight = dp(60)
                    setOnClickListener {
                        val sent = LightHub.session?.selectManualMode(mode.mode) ?: false
                        Timber.i("App page tap: mode %d (sent=%b)", mode.mode, sent)
                    }
                }
            }
            addGrid(modeGrid, modeButtons, MODES_PER_ROW)
        }
        renderedModes = ui.modes
        ui.modes.zip(modeButtons).forEach { (mode, view) ->
            view.setUsable(ui.connected)
            view.setActive(mode.active)
        }
    }

    /** Off / Steady / Flash; the setting in use is green. */
    private fun addBrakeAlert(content: LinearLayout) {
        content.addView(pageNote(R.string.brake_note))
        listOf(BrakeAlert.OFF to R.string.brake_off, BrakeAlert.STEADY to R.string.brake_steady, BrakeAlert.FLASH to R.string.brake_flash)
            .forEach { (alert, label) ->
                brakeButtons[alert] = pageButton().apply {
                    setText(label)
                    setOnClickListener {
                        val sent = LightHub.session?.setBrakeAlert(alert) ?: false
                        if (sent) settings.brakeAlert = alert
                        brakeError.visibility = if (sent) View.GONE else View.VISIBLE
                        refreshNow()
                    }
                }
            }
        addGrid(content, brakeButtons.values.toList(), brakeButtons.size)
        brakeError = pageNote(R.string.brake_not_sent).apply { visibility = View.GONE }.also(content::addView)
    }

    private fun renderBrakeAlert(state: LightState) {
        val current = state.brakeAlert ?: settings.brakeAlert
        brakeButtons.forEach { (alert, view) ->
            view.setUsable(state.connected)
            view.setActive(alert == current)
        }
    }

    private fun refreshNow() {
        renderedState = null
        render(LightHub.session?.state?.value ?: LightState())
    }

    private fun addLanguage(content: LinearLayout) {
        val buttons = listOf(Language.EN to "English", Language.PL to "Polski").map { (language, name) ->
            pageButton().apply {
                text = name
                setActive(language == Language.current)
                setOnClickListener {
                    if (language == Language.current) return@setOnClickListener
                    settings.language = language
                    recreate()
                }
            }
        }
        addGrid(content, buttons, buttons.size)
        content.addView(pageNote(R.string.language_note))
    }

    /** What the light itself reports, as it sent it: enough to work out a missing mode or feature from a photo. */
    private fun addLightData(content: LinearLayout) {
        content.addView(pageNote(R.string.data_note))
        lightData = text(size = 11f).apply {
            typeface = Typeface.MONOSPACE
            visibility = View.GONE
            setTextIsSelectable(true)
        }
        content.addView(
            pageButton().apply {
                setText(R.string.data_show)
                setOnClickListener {
                    LightHub.session?.refresh()
                    showLightData()
                    lightData.visibility = View.VISIBLE
                    // Once more when the answers to the reads above are in.
                    lightData.postDelayed(::showLightData, DATA_WAIT_MS)
                }
            },
            wideButton(),
        )
        content.addView(lightData)
    }

    private fun showLightData() {
        val session = LightHub.session
        lightData.text = LightData.describe(session?.state?.value ?: LightState(), session?.lastFrames().orEmpty(), session?.received().orEmpty(), session?.linkLog().orEmpty())
    }

    private fun addRideSettings(content: LinearLayout) {
        content.addView(text(size = 16f).apply { setText(R.string.settings_ride_start) })
        val choices = rideStartChoices
        rideStartLabels = ArrayAdapter(this, android.R.layout.simple_spinner_item, rideStartLabels(emptyMap()).toMutableList()).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        content.addView(
            Spinner(this).apply {
                adapter = rideStartLabels
                setSelection(choices.indexOf(settings.rideStart).coerceAtLeast(0), false)
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                        val choice = choices[position]
                        if (choice != settings.rideStart) settings.rideStart = choice
                    }

                    override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                }
            },
        )
        content.addView(settingSwitch(R.string.off_at_ride_end, settings.offAtRideEnd) { settings.offAtRideEnd = it })
        content.addView(settingSwitch(R.string.low_battery_alerts, settings.lowBatteryAlerts) { settings.lowBatteryAlerts = it })
    }

    /** The ride-start choices' labels; an edited custom slot says what it now does ("C1 30%") instead of "LOW". */
    private fun rideStartLabels(customs: Map<Int, CustomModeConfig>): List<String> = rideStartChoices.map {
        when (it) {
            RideStart.None -> getString(R.string.none)
            RideStart.Auto -> getString(R.string.ride_start_auto)
            is RideStart.Mode -> Language.current.text(LightModes.label(it.mode, customs))
        }
    }

    /** Relabels the ride-start choices once a custom slot's config is known; the last known labels stay otherwise. */
    private fun renderRideStartLabels(state: LightState) {
        if (state.customModes.isEmpty()) return
        val labels = rideStartLabels(state.customModes)
        if ((0 until rideStartLabels.count).map(rideStartLabels::getItem) == labels) return
        rideStartLabels.setNotifyOnChange(false)
        rideStartLabels.clear()
        rideStartLabels.addAll(labels)
        rideStartLabels.notifyDataSetChanged()
    }

    /** Small, dim credits at the bottom of the app page: version, author (tappable), protocol research, disclaimer. */
    private fun addAboutSection(content: LinearLayout) {
        content.addView(dimText(getString(R.string.about_version, BuildConfig.VERSION_NAME)))
        content.addView(dimText(getString(R.string.about_author)).apply { setOnClickListener { openGithub() } })
        content.addView(dimText(getString(R.string.about_protocol)))
        content.addView(dimText(getString(R.string.about_disclaimer)))
    }

    private fun dimText(value: String) = text(size = 12f).apply {
        text = value
        alpha = 0.6f
    }

    private fun openGithub() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)))
        } catch (e: ActivityNotFoundException) {
            Timber.w("No browser available to open %s", GITHUB_URL)
        }
    }

    private fun render(state: LightState) {
        if (state == renderedState) return
        renderedState = state
        val ui = FieldUi.from(state, Language.current)
        headline.text = ui.headline
        // While searching the headline says so; the field's "tap to retry" footer is the Retry button here.
        footer.text = if (ui.connected && ui.footer != ui.headline) ui.footer else ""
        footer.visibility = if (footer.text.isEmpty()) View.GONE else View.VISIBLE
        // The light doesn't report when auto light dims or switches off its output (seen on a VS1200S), so this
        // is the only place that warns about it, instead of showing unreliable numbers on the buttons.
        val showAutoNote = ui.connected && state.autoLightOn
        autoNote.text = if (showAutoNote) getString(R.string.auto_light_note) else ""
        autoNote.visibility = if (showAutoNote) View.VISIBLE else View.GONE
        renderModes(ui)
        renderBrakeAlert(state)
        retry.visibility = if (ui.reconnectable) View.VISIBLE else View.GONE
        renderFeatures(state)
        renderRideStartLabels(state)
    }

    private fun renderFeatures(state: LightState) {
        val offered = SmartFeatures.offered(state)
        val unknown = offered.filter { it.id !in state.smartConfigs }
        val message = when {
            offered.isEmpty() && !state.connected -> R.string.features_not_connected
            offered.isEmpty() && !state.settled -> R.string.custom_reading
            offered.isEmpty() -> R.string.features_none
            !state.configsReported -> R.string.features_unreported
            else -> R.string.features_note
        }
        val shape = Triple(offered, unknown, message)
        if (shape != renderedFeatures) {
            renderedFeatures = shape
            features.removeAllViews()
            featureSwitches.clear()
            featureHints.clear()
            features.addView(pageNote(message))
            offered.forEach { feature ->
                if (feature in unknown) {
                    addUnknownFeature(feature)
                    return@forEach
                }
                featureSwitches[feature.id] = pageSwitch(feature.label).also(features::addView)
                feature.subtitle?.let { features.addView(pageNote(it)) }
                if (feature.id == SmartConfig.AUTO_SLEEP) {
                    featureHints[feature.id] = text(size = 13f).apply {
                        setText(R.string.feature_auto_sleep_paused)
                        setTypeface(typeface, Typeface.ITALIC)
                    }.also(features::addView)
                }
            }
        }
        featureHints.forEach { (id, hint) ->
            // The switch shows the light's real state (off); this says why, and that it comes back on by itself.
            hint.visibility = if (SmartFeatures.pausedWhileOff(id, state)) View.VISIBLE else View.GONE
        }
        featureSwitches.forEach { (id, switch) ->
            // Detached while refreshing, so showing the light's state never writes it back.
            switch.setOnCheckedChangeListener(null)
            switch.isChecked = state.smartConfigs[id] == SmartConfig.ON
            switch.setUsable(state.connected)
            switch.setOnCheckedChangeListener { _, checked ->
                val sent = LightHub.session?.setSmartConfig(id, checked) ?: false
                Timber.i("App page: smart config %d -> %b (sent=%b)", id, checked, sent)
                // Not sent: the state won't change, so force a refresh to put the switch back.
                if (!sent) renderedState = null
            }
        }
    }

    /** The light hasn't said whether it is on, so no switch pretends to know: two buttons, and a switch once set. */
    private fun addUnknownFeature(feature: SmartFeatures.Feature) {
        features.addView(text(size = 16f).apply { setText(feature.label); setPadding(0, dp(12), 0, 0) })
        feature.subtitle?.let { features.addView(pageNote(it)) }
        val buttons = listOf(R.string.brake_off to false, R.string.feature_on to true).map { (label, on) ->
            pageButton().apply {
                setText(label)
                setOnClickListener {
                    val sent = LightHub.session?.setSmartConfig(feature.id, on) ?: false
                    Timber.i("App page: smart config %d -> %b (sent=%b)", feature.id, on, sent)
                    refreshNow()
                }
            }
        }
        addGrid(features, buttons, buttons.size)
    }

    private fun settingSwitch(label: Int, checked: Boolean, onChange: (Boolean) -> Unit) = pageSwitch(label).apply {
        isChecked = checked
        setOnCheckedChangeListener { _, on -> onChange(on) }
    }

    private fun text(size: Float, bold: Boolean = false) = pageText(size, bold)

    companion object {
        /** True while the app page is resumed: the extension checks it after asking Android to open the page. */
        @Volatile
        var onScreen = false
            private set

        private const val REQUEST_PERMISSIONS = 1
        private const val MODES_PER_ROW = 3
        private const val REFRESH_MS = 500L
        private const val DATA_WAIT_MS = 2_500L
        private const val GITHUB_URL = "https://github.com/tiagodias00"
    }
}
