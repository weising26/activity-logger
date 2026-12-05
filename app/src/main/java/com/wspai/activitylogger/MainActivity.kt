package com.wspai.activitylogger

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.wspai.activitylogger.databinding.ActivityMainBinding
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var health: HealthRepository
    private lateinit var presets: PresetStore

    /** When the activity finished. Null means "now", taken at the moment you save. */
    private var finishedAt: ZonedDateTime? = null

    private val requestPermissions =
        registerForActivityResult(PermissionController.createRequestPermissionResultContract()) {
            refresh()
        }

    private val timeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withZone(ZoneId.systemDefault())

    private val chipKinds by lazy {
        mapOf(
            R.id.treadmillRunChip to ActivityKind.TREADMILL_RUN,
            R.id.treadmillWalkChip to ActivityKind.TREADMILL_WALK,
            R.id.runChip to ActivityKind.RUN,
            R.id.walkChip to ActivityKind.WALK,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars()

        health = HealthRepository(this)
        presets = PresetStore(this)

        binding.saveButton.setOnClickListener { readForm()?.let { save(it) } }
        binding.savePresetButton.setOnClickListener {
            readForm()?.let {
                presets.add(it)
                showPresets()
            }
        }
        binding.changeTimeButton.setOnClickListener { pickFinishTime() }
        binding.nowButton.setOnClickListener {
            finishedAt = null
            showFinishTime()
        }
        showFinishTime()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /** Checks Health Connect and permissions, then shows the right part of the screen. */
    private fun refresh() {
        when (health.sdkStatus()) {
            HealthConnectClient.SDK_UNAVAILABLE -> {
                showStatus(getString(R.string.status_unavailable), button = null)
                return
            }
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                showStatus(getString(R.string.status_update_needed), R.string.open_store) { openStore() }
                return
            }
        }
        lifecycleScope.launch {
            if (health.hasAllPermissions()) {
                showStatus(getString(R.string.status_ready), button = null)
                binding.mainContent.visibility = View.VISIBLE
                showPresets()
                showHistory()
            } else {
                showStatus(getString(R.string.status_need_permission), R.string.connect) {
                    requestPermissions.launch(health.permissions)
                }
            }
        }
    }

    private fun showStatus(text: String, button: Int?, onClick: (() -> Unit)? = null) {
        binding.statusText.text = text
        binding.mainContent.visibility = View.GONE
        binding.connectButton.visibility = if (button == null) View.GONE else View.VISIBLE
        if (button != null) {
            binding.connectButton.setText(button)
            binding.connectButton.setOnClickListener { onClick?.invoke() }
        }
    }

    private fun openStore() {
        val uri = Uri.parse(
            "market://details?id=com.google.android.apps.healthdata&url=healthconnect%3A%2F%2Fonboarding"
        )
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.android.vending"))
        }
    }

    /** Lets you pick the date, then the time, the activity finished. Future times are refused. */
    private fun pickFinishTime() {
        val base = finishedAt ?: ZonedDateTime.now()
        val dateDialog = DatePickerDialog(
            this,
            { _, year, month, day ->
                TimePickerDialog(
                    this,
                    { _, hour, minute ->
                        val chosen = ZonedDateTime.of(year, month + 1, day, hour, minute, 0, 0, ZoneId.systemDefault())
                        if (chosen.isAfter(ZonedDateTime.now())) {
                            message(getString(R.string.error_future))
                        } else {
                            finishedAt = chosen
                            showFinishTime()
                        }
                    },
                    base.hour,
                    base.minute,
                    DateFormat.is24HourFormat(this),
                ).show()
            },
            base.year,
            base.monthValue - 1,
            base.dayOfMonth,
        )
        dateDialog.datePicker.maxDate = System.currentTimeMillis()
        dateDialog.show()
    }

    private fun showFinishTime() {
        binding.finishText.text = finishedAt
            ?.let { getString(R.string.finished_at, timeFormat.format(it)) }
            ?: getString(R.string.finished_now)
    }

    /** Reads and checks the form. Returns null and shows a message when something is wrong. */
    private fun readForm(): Preset? {
        val kind = chipKinds[binding.kindGroup.checkedChipId] ?: ActivityKind.TREADMILL_RUN

        val km = binding.distanceInput.text?.toString()?.replace(',', '.')?.toDoubleOrNull()
        if (km == null || km < 0.1 || km > 50.0) {
            message(getString(R.string.error_distance))
            return null
        }

        val typedMinutes = binding.minutesInput.text?.toString()?.trim().orEmpty()
        val minutes = if (typedMinutes.isEmpty()) {
            (km / kind.typicalSpeedKmh * 60).roundToInt().coerceAtLeast(1)
        } else {
            typedMinutes.toIntOrNull()
        }
        if (minutes == null || minutes < 1 || minutes > 600) {
            message(getString(R.string.error_minutes))
            return null
        }
        if (km / (minutes / 60.0) > 30.0) {
            message(getString(R.string.error_speed))
            return null
        }

        val typedCalories = binding.caloriesInput.text?.toString()?.trim().orEmpty()
        val calories = if (typedCalories.isEmpty()) null else typedCalories.toIntOrNull()
        if (typedCalories.isNotEmpty() && (calories == null || calories < 1 || calories > 3000)) {
            message(getString(R.string.error_calories))
            return null
        }
        return Preset(kind, km, minutes, calories)
    }

    private fun save(entry: Preset) {
        val end = finishedAt?.toInstant() ?: Instant.now()
        lifecycleScope.launch {
            runCatching {
                health.logActivity(
                    kind = entry.kind,
                    distanceKm = entry.distanceKm,
                    duration = Duration.ofMinutes(entry.minutes.toLong()),
                    end = end,
                    calories = entry.calories,
                )
            }.onSuccess {
                message(getString(R.string.saved))
                // Go back to "now" so the same past time isn't reused by accident.
                finishedAt = null
                showFinishTime()
                showHistory()
            }.onFailure {
                message(getString(R.string.error_generic, it.message ?: it.javaClass.simpleName))
            }
        }
    }

    private fun describe(kind: ActivityKind?, km: Double?, minutes: Long, calories: Double?): String {
        val name = kind?.let { getString(it.labelRes) } ?: "Exercise"
        val distance = km?.let { String.format(Locale.getDefault(), "%.2f km", it) } ?: "no distance"
        val kcal = calories?.let { " · ${it.roundToInt()} kcal" }.orEmpty()
        return "$name · $distance · $minutes min$kcal"
    }

    private fun showPresets() {
        val list = binding.presetList
        list.removeAllViews()
        val saved = presets.load()
        if (saved.isEmpty()) {
            list.addView(hintText(getString(R.string.no_presets)))
            return
        }
        saved.forEachIndexed { index, preset ->
            list.addView(
                row(
                    describe(preset.kind, preset.distanceKm, preset.minutes.toLong(), preset.calories?.toDouble()),
                    getString(R.string.log) to { save(preset) },
                    getString(R.string.delete) to {
                        presets.removeAt(index)
                        showPresets()
                    },
                )
            )
        }
    }

    private fun showHistory() {
        lifecycleScope.launch {
            val list = binding.historyList
            val items = runCatching { health.recentActivities() }.getOrElse {
                list.removeAllViews()
                list.addView(hintText(getString(R.string.error_generic, it.message ?: "")))
                return@launch
            }
            list.removeAllViews()
            if (items.isEmpty()) {
                list.addView(hintText(getString(R.string.no_history)))
                return@launch
            }
            items.forEach { item ->
                val minutes = Duration.between(item.start, item.end).toMinutes()
                val label = timeFormat.format(item.end) + "\n" +
                    describe(item.kind, item.distanceKm, minutes, item.calories)
                list.addView(
                    row(label, getString(R.string.delete) to {
                        lifecycleScope.launch {
                            runCatching { health.delete(item) }
                                .onSuccess { message(getString(R.string.deleted)) }
                                .onFailure { message(getString(R.string.error_generic, it.message ?: "")) }
                            showHistory()
                        }
                    })
                )
            }
        }
    }

    private fun row(label: String, vararg actions: Pair<String, () -> Unit>): View {
        val pad = (8 * resources.displayMetrics.density).toInt()
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, pad / 2, 0, pad / 2)
            addView(
                TextView(context).apply { text = label },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            actions.forEach { (text, onClick) ->
                addView(MaterialButton(context, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
                    this.text = text
                    setOnClickListener { onClick() }
                })
            }
        }
    }

    private fun hintText(text: String) = TextView(this).apply { this.text = text }

    private fun message(text: String) = Snackbar.make(binding.root, text, Snackbar.LENGTH_LONG).show()
}
