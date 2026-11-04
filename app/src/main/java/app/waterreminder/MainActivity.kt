package app.waterreminder

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class MainActivity : Activity() {

    private lateinit var store: SettingsStore
    private lateinit var settings: Settings
    private lateinit var content: LinearLayout
    private val pad by lazy { (16 * resources.displayMetrics.density).toInt() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannel(this)
        store = SettingsStore(this)
        settings = store.load()

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        setContentView(ScrollView(this).apply { addView(content) })
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    // ---- rendering -------------------------------------------------------------------------

    private fun render() {
        content.removeAllViews()
        val on = Scheduler.isEnabled(this)

        content.add(label(if (on) R.string.status_on else R.string.status_off, 24f, center = true))
        content.add(Button(this).apply {
            setText(if (on) R.string.action_turn_off else R.string.action_turn_on)
            setOnClickListener { onToggle() }
        })

        heading(R.string.section_hours)
        content.add(row(
            label(R.string.from), timeButton(settings.start) { update(settings.copy(start = it), range = it to settings.end) },
            label(R.string.to), timeButton(settings.end) { update(settings.copy(end = it), range = settings.start to it) },
        ))

        heading(R.string.section_interval)
        content.add(row(
            Button(this).apply { text = "−"; setOnClickListener { stepInterval(-Schedule.INTERVAL_STEP) } },
            label(getString(R.string.interval_value, formatDuration(settings.interval)), 18f, center = true).weighted(),
            Button(this).apply { text = "+"; setOnClickListener { stepInterval(Schedule.INTERVAL_STEP) } },
        ))

        heading(R.string.section_meals)
        content.add(label(R.string.meals_hint, 13f, dim = true))
        mealRow(R.string.lunch, settings.lunch) { update(settings.copy(lunch = it), range = it.start to it.end) }
        mealRow(R.string.dinner, settings.dinner) { update(settings.copy(dinner = it), range = it.start to it.end) }

        heading(R.string.section_custom)
        content.add(label(R.string.custom_hint, 13f, dim = true))
        if (settings.custom.isEmpty()) content.add(label(R.string.custom_none, dim = true))
        settings.custom.forEach { minute ->
            content.add(row(
                label(formatTime(minute), 18f).weighted(),
                Button(this).apply {
                    setText(R.string.remove)
                    setOnClickListener { update(settings.copy(custom = settings.custom - minute)) }
                },
            ))
        }
        content.add(Button(this).apply {
            setText(R.string.add_reminder)
            setOnClickListener { addCustom() }
        })

        content.add(label(R.string.privacy, 12f, dim = true).withTopMargin(pad * 2))
    }

    private fun mealRow(name: Int, meal: Meal, onChange: (Meal) -> Unit) {
        content.add(Switch(this).apply {
            setText(name)
            isChecked = meal.enabled
            setOnCheckedChangeListener { _, checked -> onChange(meal.copy(enabled = checked)) }
        })
        if (meal.enabled) {
            content.add(row(
                label(R.string.from), timeButton(meal.start) { onChange(meal.copy(start = it)) },
                label(R.string.to), timeButton(meal.end) { onChange(meal.copy(end = it)) },
            ))
        }
    }

    // ---- actions ---------------------------------------------------------------------------

    /** Saves new settings and, if reminders are on, re-books the next alarm to match. */
    private fun update(new: Settings, range: Pair<Int, Int>? = null) {
        if (range != null && range.second <= range.first) {
            Toast.makeText(this, R.string.bad_range, Toast.LENGTH_SHORT).show()
            render()
            return
        }
        settings = new
        store.save(new)
        if (Scheduler.isEnabled(this)) Scheduler.scheduleNext(this)
        render()
    }

    private fun stepInterval(delta: Int) {
        val next = (settings.interval + delta).coerceIn(Schedule.MIN_INTERVAL, Schedule.MAX_INTERVAL)
        update(settings.copy(interval = next))
    }

    private fun addCustom() {
        if (settings.custom.size >= Schedule.MAX_CUSTOM) {
            Toast.makeText(this, getString(R.string.too_many, Schedule.MAX_CUSTOM), Toast.LENGTH_SHORT).show()
            return
        }
        pickTime(13 * 60 + 30) { minute ->
            update(settings.copy(custom = (settings.custom + minute).distinct().sorted()))
        }
    }

    private fun onToggle() {
        if (Scheduler.isEnabled(this)) {
            Scheduler.disable(this)
            render()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            return
        }
        Scheduler.enable(this)
        render()
    }

    @Deprecated("Framework Activity API; avoids pulling in AndroidX")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATIONS) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            Scheduler.enable(this)
            render()
        } else {
            Toast.makeText(this, R.string.notif_denied, Toast.LENGTH_LONG).show()
        }
    }

    // ---- small view helpers ----------------------------------------------------------------

    private fun pickTime(initial: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(
            this, { _, h, m -> onPicked(h * 60 + m) },
            initial / 60, initial % 60, DateFormat.is24HourFormat(this),
        ).show()
    }

    private fun timeButton(minute: Int, onPicked: (Int) -> Unit) = Button(this).apply {
        text = formatTime(minute)
        setOnClickListener { pickTime(minute, onPicked) }
    }

    private fun formatTime(minute: Int): String =
        LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    private fun formatDuration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> getString(R.string.minutes_short, m)
            m == 0 -> getString(R.string.hours_short, h)
            else -> getString(R.string.hours_minutes_short, h, m)
        }
    }

    private fun heading(res: Int) {
        content.add(label(res, 18f, bold = true).withTopMargin(pad * 2))
    }

    private fun label(res: Int, size: Float = 16f, center: Boolean = false, dim: Boolean = false, bold: Boolean = false) =
        label(getString(res), size, center, dim, bold)

    private fun label(text: String, size: Float = 16f, center: Boolean = false, dim: Boolean = false, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size
            if (center) gravity = Gravity.CENTER
            if (dim) alpha = 0.7f
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        views.forEach { addView(it, it.layoutParams ?: LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)) }
    }

    private fun <V : View> V.withTopMargin(px: Int): V = apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = px }
    }

    private fun <V : View> V.weighted(): V = apply {
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun LinearLayout.add(v: View) = addView(v, v.layoutParams as? LinearLayout.LayoutParams
        ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1
    }
}
