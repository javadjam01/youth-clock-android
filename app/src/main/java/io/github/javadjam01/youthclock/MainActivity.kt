package io.github.javadjam01.youthclock

import android.app.Activity
import android.app.DatePickerDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.NumberPicker
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            renderClock()
            val delayMs = 1000L - (System.currentTimeMillis() % 1000L)
            handler.postDelayed(this, delayMs.coerceAtLeast(50L))
        }
    }

    private var activeConfig: YouthConfig? = null
    private var useTotalWeeks: Boolean = true
    private var draftBirthDate: LocalDate? = null
    private var isEditing = false
    private var lastNightMask: Int = -1
    private var lastDateRenderKey: String? = null
    private var lastClockColor: Int = 0
    private var cachedLocale: Locale? = null
    private var cachedNumberFormat: NumberFormat? = null

    private lateinit var clockContainer: View
    private lateinit var setupContainer: View
    private lateinit var textEyebrow: TextView
    private lateinit var textYearsDays: TextView
    private lateinit var textHms: TextView
    private lateinit var batteryYouth: BatteryGaugeView
    private lateinit var textRange: TextView
    private lateinit var textTargetDate: TextView
    private lateinit var textTotalDays: TextView
    private lateinit var switchTotalWeeks: Switch
    private lateinit var btnPinWidget: Button
    private lateinit var btnEdit: Button

    private lateinit var btnPickBirthDate: Button
    private lateinit var pickerStartAge: NumberPicker
    private lateinit var pickerEndAge: NumberPicker
    private lateinit var textSetupError: TextView
    private lateinit var btnSave: Button
    private lateinit var btnCancelEdit: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        configureSystemBars()
        bindViews()
        applyEdgeToEdgeInsets()

        pickerStartAge.minValue = YouthConfig.MIN_START_AGE
        pickerStartAge.maxValue = YouthConfig.MAX_START_AGE
        pickerStartAge.wrapSelectorWheel = false

        pickerEndAge.minValue = YouthConfig.MIN_END_AGE
        pickerEndAge.maxValue = YouthConfig.MAX_END_AGE
        pickerEndAge.wrapSelectorWheel = false

        pickerStartAge.setOnValueChangedListener { _, _, _ -> clearError() }
        pickerEndAge.setOnValueChangedListener { _, _, _ -> clearError() }

        btnPickBirthDate.setOnClickListener { openBirthDatePicker() }
        btnSave.setOnClickListener { saveDraftConfig() }
        btnEdit.setOnClickListener { showSetup(allowCancel = true) }
        btnCancelEdit.setOnClickListener {
            isEditing = false
            updateModeVisibility()
            startTicking()
        }
        btnPinWidget.setOnClickListener { requestPinWidget() }

        lastNightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        activeConfig = Prefs.load(this)
        useTotalWeeks = Prefs.loadUseTotalWeeks(this)
        switchTotalWeeks.isChecked = useTotalWeeks
        switchTotalWeeks.setOnCheckedChangeListener { _, isChecked ->
            if (useTotalWeeks == isChecked) return@setOnCheckedChangeListener
            useTotalWeeks = isChecked
            Prefs.saveUseTotalWeeks(this, isChecked)
            lastDateRenderKey = null
            renderClock()
            YouthWidgetProvider.updateAll(this)
        }
        if (savedInstanceState != null) {
            isEditing = savedInstanceState.getBoolean(STATE_EDITING, false)
            if (savedInstanceState.containsKey(STATE_DRAFT_BIRTH_DAY)) {
                draftBirthDate = LocalDate.ofEpochDay(savedInstanceState.getLong(STATE_DRAFT_BIRTH_DAY))
            }
            pickerStartAge.value = savedInstanceState.getInt(STATE_DRAFT_START, YouthConfig.DEFAULT_START_AGE)
            pickerEndAge.value = savedInstanceState.getInt(STATE_DRAFT_END, YouthConfig.DEFAULT_END_AGE)
            updateBirthDateButtonLabel()
        } else if (activeConfig == null) {
            showSetup(allowCancel = false)
        }

        updateModeVisibility()
        updatePinButtonVisibility()
        renderClock()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_EDITING, isEditing)
        draftBirthDate?.let { outState.putLong(STATE_DRAFT_BIRTH_DAY, it.toEpochDay()) }
        outState.putInt(STATE_DRAFT_START, pickerStartAge.value)
        outState.putInt(STATE_DRAFT_END, pickerEndAge.value)
    }

    override fun onResume() {
        super.onResume()
        val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMask != lastNightMask) {
            lastNightMask = nightMask
            if (activeConfig != null && UpdateScheduler.hasPlacedWidgets(this)) {
                YouthWidgetProvider.updateAll(this)
            }
        }
        lastDateRenderKey = null
        updateModeVisibility()
        updatePinButtonVisibility()
        if (activeConfig != null && !isEditing) {
            startTicking()
        }
    }

    override fun onPause() {
        stopTicking()
        super.onPause()
    }

    private fun bindViews() {
        clockContainer = findViewById(R.id.clock_container)
        setupContainer = findViewById(R.id.setup_container)
        textEyebrow = findViewById(R.id.text_eyebrow)
        textYearsDays = findViewById(R.id.text_years_days)
        textHms = findViewById(R.id.text_hms)
        batteryYouth = findViewById(R.id.battery_youth)
        textRange = findViewById(R.id.text_range)
        textTargetDate = findViewById(R.id.text_target_date)
        textTotalDays = findViewById(R.id.text_total_days)
        switchTotalWeeks = findViewById(R.id.switch_total_weeks)
        btnPinWidget = findViewById(R.id.btn_pin_widget)
        btnEdit = findViewById(R.id.btn_edit)

        btnPickBirthDate = findViewById(R.id.btn_pick_birth_date)
        pickerStartAge = findViewById(R.id.picker_start_age)
        pickerEndAge = findViewById(R.id.picker_end_age)
        textSetupError = findViewById(R.id.text_setup_error)
        btnSave = findViewById(R.id.btn_save)
        btnCancelEdit = findViewById(R.id.btn_cancel_edit)
    }

    private fun configureSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (isNight) 0 else mask, mask)
        }
    }

    private fun applyEdgeToEdgeInsets() {
        val scroll = findViewById<View>(R.id.root_scroll)
        val container = findViewById<View>(R.id.root_container)
        val baseLeft = container.paddingLeft
        val baseTop = container.paddingTop
        val baseRight = container.paddingRight
        val baseBottom = container.paddingBottom

        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val left: Int
            val top: Int
            val right: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                )
                left = bars.left
                top = bars.top
                right = bars.right
                bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            container.setPadding(
                baseLeft + left,
                baseTop + top,
                baseRight + right,
                baseBottom + bottom,
            )
            insets
        }
    }

    private fun showSetup(allowCancel: Boolean) {
        stopTicking()
        isEditing = true
        val existing = activeConfig
        draftBirthDate = existing?.birthDate
        pickerStartAge.value = existing?.startAge ?: YouthConfig.DEFAULT_START_AGE
        pickerEndAge.value = existing?.endAge ?: YouthConfig.DEFAULT_END_AGE
        updateBirthDateButtonLabel()
        clearError()
        btnCancelEdit.visibility = if (allowCancel) View.VISIBLE else View.GONE
        updateModeVisibility()
    }

    private fun updateModeVisibility() {
        val showSetup = activeConfig == null || isEditing
        setupContainer.visibility = if (showSetup) View.VISIBLE else View.GONE
        clockContainer.visibility = if (showSetup) View.GONE else View.VISIBLE
        btnCancelEdit.visibility = if (showSetup && activeConfig != null) View.VISIBLE else View.GONE
    }

    private fun updatePinButtonVisibility() {
        val manager = AppWidgetManager.getInstance(this)
        val canPin = manager.isRequestPinAppWidgetSupported
        val alreadyPlaced = UpdateScheduler.hasPlacedWidgets(this)
        btnPinWidget.visibility = if (canPin && !alreadyPlaced) View.VISIBLE else View.GONE
    }

    private fun openBirthDatePicker() {
        val initial = draftBirthDate ?: LocalDate.of(2000, 1, 1)
        val dialog = DatePickerDialog(
            this,
            { _, year, monthZeroBased, day ->
                draftBirthDate = LocalDate.of(year, monthZeroBased + 1, day)
                updateBirthDateButtonLabel()
                clearError()
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth,
        )
        dialog.datePicker.maxDate = System.currentTimeMillis()
        dialog.show()
    }

    private fun updateBirthDateButtonLabel() {
        val date = draftBirthDate
        btnPickBirthDate.text = if (date != null) {
            YouthClock.formatDate(date)
        } else {
            getString(R.string.label_pick_date)
        }
    }

    private fun saveDraftConfig() {
        val birthDate = draftBirthDate
        if (birthDate == null) {
            showError(getString(R.string.error_no_birth_date))
            return
        }
        val startAge = pickerStartAge.value
        val endAge = pickerEndAge.value
        if (endAge <= startAge) {
            showError(getString(R.string.error_invalid_age_range))
            return
        }

        val config = YouthConfig(birthDate, startAge, endAge)
        Prefs.save(this, config)
        activeConfig = config
        isEditing = false

        YouthWidgetProvider.updateAll(this)
        UpdateScheduler.sync(this)

        updateModeVisibility()
        updatePinButtonVisibility()
        startTicking()
    }

    private fun requestPinWidget() {
        val manager = AppWidgetManager.getInstance(this)
        if (!manager.isRequestPinAppWidgetSupported) return
        val provider = ComponentName(this, YouthWidgetProvider::class.java)
        val extras = Bundle().apply {
            putParcelable(
                AppWidgetManager.EXTRA_APPWIDGET_PREVIEW,
                YouthWidgetProvider.buildPreviewViews(this@MainActivity),
            )
        }
        val requested = manager.requestPinAppWidget(provider, extras, null)
        if (!requested) {
            Toast.makeText(this, R.string.hint_widget_pinned, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderClock() {
        val config = activeConfig ?: return
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val snap = YouthClock.snapshot(config, now, zone)
        val urgency = if (snap.phase == YouthPhase.AFTER_YOUTH) {
            DayUrgency.NORMAL
        } else {
            YouthClock.dayUrgency(now, zone)
        }
        val clockColor = YouthWidgetProvider.urgencyColor(this, urgency)
        val borderOverride = if (urgency == DayUrgency.NORMAL) null else clockColor

        // Only update ticking HH:MM:SS unconditionally; skip redundant label/layout updates.
        textHms.text = YouthClock.formatHms(snap.hours, snap.minutes, snap.seconds)
        if (clockColor != lastClockColor) {
            lastClockColor = clockColor
            textHms.setTextColor(clockColor)
        }
        batteryYouth.setState(
            snap.percentRemaining,
            YouthClock.formatPercent(snap.percentRemaining),
            borderOverride = borderOverride,
        )

        val locale = Locale.getDefault()
        val dateKey = "${snap.phase}|$useTotalWeeks|${snap.years}|${snap.daysOfYear}|${snap.countdownDays}|${snap.totalDays}|${config.startAge}|${config.endAge}|${config.birthDate}|$locale"
        if (dateKey == lastDateRenderKey) return
        lastDateRenderKey = dateKey

        val numberFormat = if (locale == cachedLocale && cachedNumberFormat != null) {
            cachedNumberFormat!!
        } else {
            NumberFormat.getIntegerInstance(locale).also {
                cachedLocale = locale
                cachedNumberFormat = it
            }
        }
        val dayLabel = if (snap.totalDays == 1L) "1 day" else "${numberFormat.format(snap.totalDays)} days"
        textRange.text = "Age ${config.startAge} → ${config.endAge}"

        when (snap.phase) {
            YouthPhase.BEFORE_YOUTH -> {
                textEyebrow.text = getString(R.string.eyebrow_before_youth)
                textYearsDays.text = YouthClock.formatDatePart(
                    snap.years, snap.daysOfYear, snap.countdownDays, useTotalWeeks,
                )
                textTargetDate.text = "Starts ${YouthClock.formatDate(snap.startDate)}"
                textTotalDays.text = "Starts in $dayLabel"
            }

            YouthPhase.IN_YOUTH -> {
                textEyebrow.text = getString(R.string.eyebrow_in_youth)
                textYearsDays.text = YouthClock.formatDatePart(
                    snap.years, snap.daysOfYear, snap.countdownDays, useTotalWeeks,
                )
                textTargetDate.text = "Ends ${YouthClock.formatDate(snap.endDate)}"
                textTotalDays.text = "$dayLabel remaining"
            }

            YouthPhase.AFTER_YOUTH -> {
                textEyebrow.text = getString(R.string.eyebrow_after_youth)
                textYearsDays.text = YouthClock.formatDatePart(0, 0, 0L, useTotalWeeks)
                textTargetDate.text = "Ended ${YouthClock.formatDate(snap.endDate)}"
                textTotalDays.text = "Ended $dayLabel ago"
            }
        }
    }

    private fun startTicking() {
        stopTicking()
        tickRunnable.run()
    }

    private fun stopTicking() {
        handler.removeCallbacks(tickRunnable)
    }

    private fun showError(message: String) {
        textSetupError.text = message
        textSetupError.visibility = View.VISIBLE
    }

    private fun clearError() {
        textSetupError.visibility = View.GONE
    }

    companion object {
        private const val STATE_EDITING = "state_editing"
        private const val STATE_DRAFT_BIRTH_DAY = "state_draft_birth_day"
        private const val STATE_DRAFT_START = "state_draft_start"
        private const val STATE_DRAFT_END = "state_draft_end"
    }
}
