package app.waterreminder

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

class MainActivity : Activity() {

    private enum class Tab { HYDRATION, SCHEDULE }

    private lateinit var store: SettingsStore
    private lateinit var hydrationStore: HydrationStore
    private lateinit var settings: Settings
    private lateinit var scrollView: ScrollView
    private lateinit var content: LinearLayout

    private var activeTab = Tab.HYDRATION
    private var calendarMonth: YearMonth = YearMonth.now()
    private var showYearlyBreakdown = false
    private var pendingTestAfterPermission = false

    private val dp by lazy { resources.displayMetrics.density }
    private fun dp(v: Int): Int = (v * dp).toInt()

    private data class Palette(
        val bg: Int,
        val card: Int,
        val cardBorder: Int,
        val text: Int,
        val textDim: Int,
        val accent: Int,
        val accentSoft: Int,
        val success: Int,
        val successSoft: Int,
        val warning: Int,
        val warningSoft: Int,
        val danger: Int,
        val buttonBg: Int,
        val buttonText: Int,
        val trackBg: Int,
    )

    private fun palette(): Palette {
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return if (dark) {
            Palette(
                bg = Color.parseColor("#0B1220"),
                card = Color.parseColor("#131E33"),
                cardBorder = Color.parseColor("#22324F"),
                text = Color.parseColor("#F1F5F9"),
                textDim = Color.parseColor("#94A3B8"),
                accent = Color.parseColor("#38BDF8"),
                accentSoft = Color.parseColor("#10344A"),
                success = Color.parseColor("#34D399"),
                successSoft = Color.parseColor("#0E3A2F"),
                warning = Color.parseColor("#FBBF24"),
                warningSoft = Color.parseColor("#3B2B10"),
                danger = Color.parseColor("#F87171"),
                buttonBg = Color.parseColor("#1E293B"),
                buttonText = Color.parseColor("#E2E8F0"),
                trackBg = Color.parseColor("#1E293B"),
            )
        } else {
            Palette(
                bg = Color.parseColor("#F1F5F9"),
                card = Color.parseColor("#FFFFFF"),
                cardBorder = Color.parseColor("#E2E8F0"),
                text = Color.parseColor("#0F172A"),
                textDim = Color.parseColor("#64748B"),
                accent = Color.parseColor("#0284C7"),
                accentSoft = Color.parseColor("#E0F2FE"),
                success = Color.parseColor("#059669"),
                successSoft = Color.parseColor("#D1FAE5"),
                warning = Color.parseColor("#D97706"),
                warningSoft = Color.parseColor("#FEF3C7"),
                danger = Color.parseColor("#DC2626"),
                buttonBg = Color.parseColor("#E2E8F0"),
                buttonText = Color.parseColor("#0F172A"),
                trackBg = Color.parseColor("#E2E8F0"),
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannel(this)
        store = SettingsStore(this)
        hydrationStore = HydrationStore(this)
        settings = store.load()

        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        scrollView = ScrollView(this).apply {
            addView(content)
        }
        setContentView(scrollView)
        render()
    }

    override fun onResume() {
        super.onResume()
        settings = store.load()
        render()
    }

    // ---- rendering -------------------------------------------------------------------------

    private fun render() {
        val prevScroll = if (::scrollView.isInitialized) scrollView.scrollY else 0
        val p = palette()
        scrollView.setBackgroundColor(p.bg)
        window?.statusBarColor = p.bg
        content.removeAllViews()

        val on = Scheduler.isEnabled(this)
        val today = LocalDate.now()
        val records = hydrationStore.load(today)

        renderHeader(p, on)
        renderTabBar(p)
        renderStatusCard(p, on, today, records)

        if (activeTab == Tab.HYDRATION) {
            renderHydrationCard(p, today, records)
            renderHistoryCard(p, today, records)
        } else {
            renderHoursCard(p)
            renderWeekendCard(p)
            renderIntervalCard(p)
            renderMealsCard(p)
            renderCustomCard(p)
        }

        content.add(
            label(getString(R.string.privacy), 12f, color = p.textDim)
                .withMargins(top = dp(12), bottom = dp(8)),
        )

        scrollView.post { scrollView.scrollY = prevScroll }
    }

    private fun renderHeader(p: Palette, on: Boolean) {
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_drop)
            setColorFilter(p.accent)
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                marginEnd = dp(10)
            }
        }
        val title = label(getString(R.string.app_name), 22f, bold = true, color = p.text).weighted()
        val pill = TextView(this).apply {
            text = getString(if (on) R.string.pill_on else R.string.pill_off)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (on) p.success else p.textDim)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = roundedRect(if (on) p.successSoft else p.trackBg, dp(99))
        }
        content.add(row(icon, title, pill).withMargins(bottom = dp(12)))
    }

    private fun renderTabBar(p: Palette) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = roundedRect(p.trackBg, dp(12))
        }
        bar.addView(
            smallButton(
                getString(R.string.tab_hydration),
                if (activeTab == Tab.HYDRATION) p.card else Color.TRANSPARENT,
                if (activeTab == Tab.HYDRATION) p.text else p.textDim,
            ) {
                activeTab = Tab.HYDRATION
                scrollView.scrollTo(0, 0)
                render()
            }.weighted(endMargin = dp(4)),
        )
        bar.addView(
            smallButton(
                getString(R.string.tab_schedule),
                if (activeTab == Tab.SCHEDULE) p.card else Color.TRANSPARENT,
                if (activeTab == Tab.SCHEDULE) p.text else p.textDim,
            ) {
                activeTab = Tab.SCHEDULE
                scrollView.scrollTo(0, 0)
                render()
            }.weighted(),
        )
        content.add(bar.withMargins(bottom = dp(12)))
    }

    private fun renderStatusCard(
        p: Palette,
        on: Boolean,
        today: LocalDate,
        records: Map<LocalDate, HydrationHistory.DayRecord>,
    ) {
        val c = card(p)
        val nowMillis = System.currentTimeMillis()
        val isPaused = on && settings.pausedUntilMillis > nowMillis
        val isSnoozed = on && settings.snoozeUntilMillis > nowMillis && !isPaused
        val todayMl = records[today]?.ml ?: 0
        val goalPaused = on && settings.stopWhenGoalReached && todayMl >= settings.goalMl

        val statusTitle = when {
            !on -> getString(R.string.status_off)
            goalPaused -> getString(R.string.goal_met_paused)
            isPaused -> getString(R.string.paused_until, formatEpoch(settings.pausedUntilMillis))
            isSnoozed -> getString(R.string.snoozed_until, formatEpoch(settings.snoozeUntilMillis))
            else -> getString(R.string.status_on)
        }
        c.add(label(statusTitle, 16f, bold = true, color = p.text))

        if (on) {
            val next = Scheduler.nextScheduled(this)
            val nextText = if (next != null) {
                getString(R.string.next_reminder_at, formatZoned(next.first))
            } else {
                getString(R.string.next_reminder_none)
            }
            c.add(label(nextText, 14f, color = p.accent).withMargins(top = dp(4)))

            if (Build.VERSION.SDK_INT >= 31 && !Scheduler.canScheduleExactAlarms(this)) {
                val warnRow = row(
                    label(getString(R.string.exact_alarm_warning), 12f, color = p.warning).weighted(endMargin = dp(8)),
                    smallButton(getString(R.string.exact_alarm_fix), p.warningSoft, p.warning) {
                        val intent = Intent(
                            AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:$packageName"),
                        )
                        runCatching { startActivity(intent) }
                    },
                )
                c.add(warnRow.withMargins(top = dp(8)))
            }
        }

        val toggleBtn = actionButton(
            text = getString(if (on) R.string.action_turn_off else R.string.action_turn_on),
            bgColor = if (on) p.buttonBg else p.accent,
            textColor = if (on) p.buttonText else Color.WHITE,
        ) { onToggle() }
        c.add(toggleBtn.withMargins(top = dp(10)))

        if (on) {
            val secondaryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            if (isPaused) {
                secondaryRow.addView(
                    smallButton(getString(R.string.action_resume), p.warningSoft, p.warning) {
                        Scheduler.resume(this)
                        settings = store.load()
                        render()
                    }.weighted(endMargin = dp(8)),
                )
            } else {
                secondaryRow.addView(
                    smallButton(getString(R.string.action_skip_next), p.buttonBg, p.buttonText) {
                        Scheduler.skipNext(this)
                        settings = store.load()
                        render()
                    }.weighted(endMargin = dp(8)),
                )
                secondaryRow.addView(
                    smallButton(getString(R.string.action_pause_today), p.buttonBg, p.buttonText) {
                        Scheduler.pauseUntilTomorrow(this)
                        settings = store.load()
                        render()
                    }.weighted(endMargin = dp(8)),
                )
            }
            secondaryRow.addView(
                smallButton(getString(R.string.action_test_notif), p.accentSoft, p.accent) {
                    onTestNotification()
                },
            )
            c.add(secondaryRow.withMargins(top = dp(8)))
        } else {
            c.add(
                smallButton(getString(R.string.action_test_notif), p.accentSoft, p.accent) {
                    onTestNotification()
                }.withMargins(top = dp(8)),
            )
        }

        content.add(c.withMargins(bottom = dp(12)))
    }

    private fun renderHydrationCard(
        p: Palette,
        today: LocalDate,
        records: Map<LocalDate, HydrationHistory.DayRecord>,
    ) {
        val c = card(p)
        val todayMl = records[today]?.ml ?: 0
        val goalMl = settings.goalMl
        val pct = ((todayMl * 100f) / goalMl).toInt().coerceAtLeast(0)
        val streak = HydrationHistory.currentStreak(records, today)

        val unitToggle = smallButton(
            getString(if (settings.unit == VolumeUnit.ML) R.string.unit_ml else R.string.unit_oz),
            p.buttonBg,
            p.buttonText,
        ) {
            val nextUnit = if (settings.unit == VolumeUnit.ML) VolumeUnit.OZ else VolumeUnit.ML
            update(settings.copy(unit = nextUnit))
        }

        c.add(
            row(
                label(getString(R.string.section_hydration), 17f, bold = true, color = p.text).weighted(),
                unitToggle.withMargins(end = dp(8)),
                TextView(this).apply {
                    text = getString(R.string.streak_days, streak)
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(if (streak > 0) p.success else p.textDim)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    background = roundedRect(if (streak > 0) p.successSoft else p.trackBg, dp(99))
                },
            ),
        )

        c.add(
            label(
                getString(
                    R.string.hydration_progress,
                    HydrationUnits.formatVolume(todayMl, settings.unit),
                    HydrationUnits.formatVolume(goalMl, settings.unit),
                    pct,
                ),
                15f,
                bold = true,
                color = if (todayMl >= goalMl) p.success else p.accent,
            ).withMargins(top = dp(8)),
        )

        val barContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = roundedRect(p.trackBg, dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(12),
            ).apply { topMargin = dp(8) }
        }
        val fraction = (todayMl.toFloat() / goalMl).coerceIn(0f, 1f)
        if (fraction > 0f) {
            barContainer.addView(
                View(this).apply {
                    background = roundedRect(if (todayMl >= goalMl) p.success else p.accent, dp(8))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, fraction)
                },
            )
        }
        if (fraction < 1f) {
            barContainer.addView(
                View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f - fraction)
                },
            )
        }
        c.add(barContainer)

        val logRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        logRow.addView(
            actionButton(
                getString(R.string.add_fmt, HydrationUnits.formatVolume(settings.sipMl, settings.unit)),
                p.accentSoft,
                p.accent,
            ) { logIntake(settings.sipMl) }.weighted(endMargin = dp(6)),
        )
        logRow.addView(
            actionButton(
                getString(R.string.add_fmt, HydrationUnits.formatVolume(settings.glassMl, settings.unit)),
                p.accent,
                Color.WHITE,
            ) { logIntake(settings.glassMl) }.weighted(endMargin = dp(6)),
        )
        logRow.addView(
            actionButton(
                getString(R.string.add_fmt, HydrationUnits.formatVolume(settings.bottleMl, settings.unit)),
                p.accentSoft,
                p.accent,
            ) { logIntake(settings.bottleMl) }.weighted(endMargin = dp(6)),
        )
        logRow.addView(
            actionButton(
                getString(R.string.undo_fmt, HydrationUnits.formatVolume(settings.glassMl, settings.unit)),
                p.buttonBg,
                p.buttonText,
            ) { logIntake(-settings.glassMl) }.weighted(),
        )
        c.add(logRow.withMargins(top = dp(12)))

        c.add(
            row(
                smallButton("−", p.buttonBg, p.buttonText) { stepGoal(-HydrationHistory.GOAL_STEP_ML) },
                label(
                    getString(R.string.daily_goal_label, HydrationUnits.formatVolume(settings.goalMl, settings.unit)),
                    14f,
                    center = true,
                    color = p.text,
                ).weighted(),
                smallButton("+", p.buttonBg, p.buttonText) { stepGoal(HydrationHistory.GOAL_STEP_ML) },
            ).withMargins(top = dp(12)),
        )
        c.add(
            row(
                smallButton("−", p.buttonBg, p.buttonText) { stepGlass(-HydrationHistory.GLASS_STEP_ML) },
                label(
                    getString(R.string.glass_size_label, HydrationUnits.formatVolume(settings.glassMl, settings.unit)),
                    14f,
                    center = true,
                    color = p.text,
                ).weighted(),
                smallButton("+", p.buttonBg, p.buttonText) { stepGlass(HydrationHistory.GLASS_STEP_ML) },
            ).withMargins(top = dp(8)),
        )

        content.add(c.withMargins(bottom = dp(12)))
    }

    private fun renderHistoryCard(
        p: Palette,
        today: LocalDate,
        records: Map<LocalDate, HydrationHistory.DayRecord>,
    ) {
        val c = card(p)
        c.add(label(getString(R.string.section_history), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.last_7_days), 13f, color = p.textDim).withMargins(top = dp(4)))

        val last7 = HydrationHistory.recentDays(records, today, 7, settings.goalMl)
        val maxVal = maxOf(settings.goalMl, last7.maxOfOrNull { it.ml } ?: settings.goalMl).coerceAtLeast(1)

        val chartRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        val chartHeight = dp(64)
        last7.forEach { rec ->
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            }
            val barH = if (rec.ml == 0) dp(4) else ((rec.ml.toFloat() / maxVal) * chartHeight).toInt().coerceAtLeast(dp(6))
            val barColor = when {
                rec.ml == 0 -> p.trackBg
                rec.ml >= rec.goalMl -> p.success
                else -> p.accent
            }
            col.addView(
                View(this).apply {
                    background = roundedRect(barColor, dp(4))
                    layoutParams = LinearLayout.LayoutParams(dp(18), barH)
                },
            )
            val dayInitial = rec.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            col.addView(
                label(
                    dayInitial,
                    11f,
                    center = true,
                    bold = rec.date == today,
                    color = if (rec.date == today) p.accent else p.textDim,
                ).withMargins(top = dp(4)),
            )
            chartRow.addView(col.weighted())
        }
        c.add(chartRow.withMargins(top = dp(10)))

        // Monthly Calendar Heatmap
        c.add(label(getString(R.string.month_calendar), 13f, color = p.textDim).withMargins(top = dp(16)))
        val monthTitle = "${calendarMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${calendarMonth.year}"
        c.add(
            row(
                smallButton("◀", p.buttonBg, p.buttonText) {
                    calendarMonth = calendarMonth.minusMonths(1)
                    render()
                },
                label(monthTitle, 15f, center = true, bold = true, color = p.text).weighted(),
                smallButton("▶", p.buttonBg, p.buttonText) {
                    if (calendarMonth.isBefore(YearMonth.from(today))) {
                        calendarMonth = calendarMonth.plusMonths(1)
                        render()
                    }
                },
            ).withMargins(top = dp(8)),
        )

        val dowHeader = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        DayOfWeek.entries.forEach { dow ->
            dowHeader.addView(
                label(dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()), 11f, center = true, color = p.textDim)
                    .weighted(),
            )
        }
        c.add(dowHeader.withMargins(top = dp(8)))

        val monthDays = HydrationHistory.monthDays(records, calendarMonth.year, calendarMonth.monthValue, settings.goalMl)
        val firstOffset = monthDays.first().date.dayOfWeek.value - 1 // Mon=0..Sun=6
        val cells = List(firstOffset) { null } + monthDays
        cells.chunked(7).forEach { week ->
            val weekRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0 until 7) {
                val rec = week.getOrNull(i)
                if (rec == null) {
                    weekRow.addView(View(this).weighted())
                } else {
                    val isFuture = rec.date.isAfter(today)
                    val cellBg = when {
                        isFuture -> Color.TRANSPARENT
                        rec.ml == 0 -> p.trackBg
                        rec.ml >= rec.goalMl -> p.success
                        else -> p.accentSoft
                    }
                    val cellText = when {
                        isFuture -> p.textDim
                        rec.ml >= rec.goalMl -> Color.WHITE
                        else -> p.text
                    }
                    val cell = TextView(this).apply {
                        text = rec.date.dayOfMonth.toString()
                        textSize = 12f
                        gravity = Gravity.CENTER
                        setTextColor(cellText)
                        if (rec.date == today) setTypeface(typeface, Typeface.BOLD)
                        background = GradientDrawable().apply {
                            setColor(cellBg)
                            cornerRadius = dp(6).toFloat()
                            if (rec.date == today) setStroke(dp(1), p.accent)
                        }
                        setPadding(0, dp(6), 0, dp(6))
                        if (!isFuture) {
                            setOnClickListener { showEditDayDialog(rec) }
                        }
                    }
                    weekRow.addView(
                        cell.weighted(startMargin = dp(2), endMargin = dp(2)),
                    )
                }
            }
            c.add(weekRow.withMargins(top = dp(4)))
        }

        val stats = HydrationHistory.lifetimeStats(records, today)
        val statRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        statRow1.addView(
            statTile(p, getString(R.string.stat_total), HydrationUnits.formatTotal(stats.totalMl, settings.unit))
                .weighted(endMargin = dp(8)),
        )
        statRow1.addView(
            statTile(p, getString(R.string.stat_days_met), getString(R.string.days_value, stats.daysGoalMet))
                .weighted(),
        )
        c.add(statRow1.withMargins(top = dp(14)))

        val statRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        statRow2.addView(
            statTile(p, getString(R.string.stat_best_streak), getString(R.string.days_value, stats.bestStreak))
                .weighted(endMargin = dp(8)),
        )
        statRow2.addView(
            statTile(p, getString(R.string.stat_daily_avg), HydrationUnits.formatVolume(stats.avgMl, settings.unit))
                .weighted(),
        )
        c.add(statRow2.withMargins(top = dp(8)))

        c.add(
            smallButton(
                getString(if (showYearlyBreakdown) R.string.hide_yearly else R.string.show_yearly),
                p.buttonBg,
                p.buttonText,
            ) {
                showYearlyBreakdown = !showYearlyBreakdown
                render()
            }.withMargins(top = dp(12)),
        )

        if (showYearlyBreakdown) {
            val yearly = HydrationHistory.yearlySummaries(records)
            if (yearly.isEmpty()) {
                c.add(label(getString(R.string.yearly_empty), 13f, color = p.textDim).withMargins(top = dp(8)))
            } else {
                yearly.forEach { y ->
                    c.add(
                        row(
                            label(y.year.toString(), 15f, bold = true, color = p.text),
                            label(
                                getString(
                                    R.string.year_row_summary,
                                    HydrationUnits.formatTotal(y.totalMl, settings.unit),
                                    y.daysGoalMet,
                                    y.daysLogged,
                                    HydrationUnits.formatVolume(y.avgMl, settings.unit),
                                ),
                                13f,
                                color = p.textDim,
                            ).weighted(startMargin = dp(10)),
                        ).withMargins(top = dp(8)),
                    )
                }
            }
        }

        // Export / Import CSV
        val backupRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        backupRow.addView(
            smallButton(getString(R.string.export_csv), p.accentSoft, p.accent) { launchExportCsv() }
                .weighted(endMargin = dp(8)),
        )
        backupRow.addView(
            smallButton(getString(R.string.import_csv), p.buttonBg, p.buttonText) { launchImportCsv() }
                .weighted(),
        )
        c.add(backupRow.withMargins(top = dp(12)))

        content.add(c.withMargins(bottom = dp(12)))
    }

    private fun renderHoursCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_hours), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.hours_overnight_hint), 13f, color = p.textDim).withMargins(top = dp(4)))
        c.add(
            row(
                label(getString(R.string.from), 14f, color = p.textDim).withMargins(end = dp(8)),
                timeButton(p, settings.start) { update(settings.copy(start = it), activeHoursCheck = it to settings.end) },
                label(getString(R.string.to), 14f, color = p.textDim).withMargins(start = dp(12), end = dp(8)),
                timeButton(p, settings.end) { update(settings.copy(end = it), activeHoursCheck = settings.start to it) },
            ).withMargins(top = dp(10)),
        )
        c.add(
            Switch(this).apply {
                setText(R.string.stop_when_goal)
                setTextColor(p.text)
                textSize = 14f
                isChecked = settings.stopWhenGoalReached
                setOnCheckedChangeListener { _, checked ->
                    update(settings.copy(stopWhenGoalReached = checked))
                }
            }.withMargins(top = dp(12)),
        )
        content.add(c.withMargins(bottom = dp(12)))
    }

    private fun renderWeekendCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_weekend), 17f, bold = true, color = p.text))
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            WeekendMode.SAME to R.string.weekend_same,
            WeekendMode.CUSTOM to R.string.weekend_custom,
            WeekendMode.PAUSED to R.string.weekend_paused,
        ).forEachIndexed { idx, (mode, labelRes) ->
            val selected = settings.weekendMode == mode
            modeRow.addView(
                smallButton(
                    getString(labelRes),
                    if (selected) p.accent else p.buttonBg,
                    if (selected) Color.WHITE else p.buttonText,
                ) {
                    update(settings.copy(weekendMode = mode))
                }.weighted(endMargin = if (idx < 2) dp(6) else 0),
            )
        }
        c.add(modeRow.withMargins(top = dp(10)))

        if (settings.weekendMode == WeekendMode.CUSTOM) {
            c.add(
                row(
                    label(getString(R.string.from), 14f, color = p.textDim).withMargins(end = dp(8)),
                    timeButton(p, settings.weekendStart) {
                        update(settings.copy(weekendStart = it), activeHoursCheck = it to settings.weekendEnd)
                    },
                    label(getString(R.string.to), 14f, color = p.textDim).withMargins(start = dp(12), end = dp(8)),
                    timeButton(p, settings.weekendEnd) {
                        update(settings.copy(weekendEnd = it), activeHoursCheck = settings.weekendStart to it)
                    },
                ).withMargins(top = dp(10)),
            )
        }
        content.add(c.withMargins(bottom = dp(12)))
    }

    private fun renderIntervalCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_interval), 17f, bold = true, color = p.text))
        c.add(
            row(
                smallButton("−", p.buttonBg, p.buttonText) { stepInterval(-Schedule.INTERVAL_STEP) },
                label(
                    getString(R.string.interval_value, formatDuration(settings.interval)),
                    16f,
                    center = true,
                    bold = true,
                    color = p.text,
                ).weighted(),
                smallButton("+", p.buttonBg, p.buttonText) { stepInterval(Schedule.INTERVAL_STEP) },
            ).withMargins(top = dp(10)),
        )
        content.add(c.withMargins(bottom = dp(12)))
    }

    private fun renderMealsCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_meals), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.meals_hint), 13f, color = p.textDim).withMargins(top = dp(4)))
        mealRow(c, p, R.string.lunch, settings.lunch) { update(settings.copy(lunch = it), mealRange = it.start to it.end) }
        mealRow(c, p, R.string.dinner, settings.dinner) { update(settings.copy(dinner = it), mealRange = it.start to it.end) }
        content.add(c.withMargins(bottom = dp(12)))
    }

    private fun mealRow(container: LinearLayout, p: Palette, name: Int, meal: Meal, onChange: (Meal) -> Unit) {
        container.add(
            Switch(this).apply {
                setText(name)
                setTextColor(p.text)
                textSize = 15f
                isChecked = meal.enabled
                setOnCheckedChangeListener { _, checked -> onChange(meal.copy(enabled = checked)) }
            }.withMargins(top = dp(10)),
        )
        if (meal.enabled) {
            container.add(
                row(
                    label(getString(R.string.from), 14f, color = p.textDim).withMargins(end = dp(8)),
                    timeButton(p, meal.start) { onChange(meal.copy(start = it)) },
                    label(getString(R.string.to), 14f, color = p.textDim).withMargins(start = dp(12), end = dp(8)),
                    timeButton(p, meal.end) { onChange(meal.copy(end = it)) },
                ).withMargins(top = dp(6)),
            )
        }
    }

    private fun renderCustomCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_custom), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.custom_hint), 13f, color = p.textDim).withMargins(top = dp(4)))
        if (settings.custom.isEmpty()) {
            c.add(label(getString(R.string.custom_none), 14f, color = p.textDim).withMargins(top = dp(8)))
        }
        settings.custom.forEach { minute ->
            c.add(
                row(
                    label(formatTime(minute), 16f, bold = true, color = p.text).weighted(),
                    smallButton(getString(R.string.remove), p.buttonBg, p.danger) {
                        update(settings.copy(custom = settings.custom - minute))
                    },
                ).withMargins(top = dp(8)),
            )
        }
        c.add(
            actionButton(getString(R.string.add_reminder), p.accentSoft, p.accent) {
                addCustom()
            }.withMargins(top = dp(12)),
        )
        content.add(c.withMargins(bottom = dp(12)))
    }

    // ---- actions ---------------------------------------------------------------------------

    private fun logIntake(deltaMl: Int) {
        hydrationStore.addIntake(deltaMl, settings.goalMl)
        if (Scheduler.isEnabled(this)) Scheduler.scheduleNext(this)
        WaterWidgetProvider.refreshAll(this)
        render()
    }

    private fun showEditDayDialog(rec: HydrationHistory.DayRecord) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(rec.ml.toString())
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.edit_day_title, rec.date.toString()))
            .setMessage(R.string.edit_day_hint)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val newMl = input.text.toString().toIntOrNull() ?: rec.ml
                hydrationStore.setDayIntake(rec.date, newMl, settings.goalMl)
                if (rec.date == LocalDate.now() && Scheduler.isEnabled(this)) {
                    Scheduler.scheduleNext(this)
                }
                WaterWidgetProvider.refreshAll(this)
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun launchExportCsv() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/csv"
            putExtra(Intent.EXTRA_TITLE, "water-reminder-history.csv")
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_EXPORT_CSV)
    }

    private fun launchImportCsv() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_IMPORT_CSV)
    }

    @Deprecated("Framework Activity API; avoids pulling in AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQUEST_EXPORT_CSV -> {
                val ok = runCatching {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(hydrationStore.exportCsv().toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
                Toast.makeText(this, if (ok) R.string.export_done else R.string.file_error, Toast.LENGTH_SHORT).show()
            }
            REQUEST_IMPORT_CSV -> {
                val text = runCatching {
                    contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
                if (text == null) {
                    Toast.makeText(this, R.string.file_error, Toast.LENGTH_SHORT).show()
                    return
                }
                val count = hydrationStore.importCsv(text)
                if (count > 0) {
                    WaterWidgetProvider.refreshAll(this)
                    render()
                    Toast.makeText(this, getString(R.string.import_done, count), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, R.string.import_empty, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun update(
        new: Settings,
        activeHoursCheck: Pair<Int, Int>? = null,
        mealRange: Pair<Int, Int>? = null,
    ) {
        if (activeHoursCheck != null && activeHoursCheck.first == activeHoursCheck.second) {
            Toast.makeText(this, R.string.bad_range, Toast.LENGTH_SHORT).show()
            render()
            return
        }
        if (mealRange != null && mealRange.first == mealRange.second) {
            Toast.makeText(this, R.string.bad_range, Toast.LENGTH_SHORT).show()
            render()
            return
        }
        settings = new
        store.save(new)
        if (Scheduler.isEnabled(this)) Scheduler.scheduleNext(this)
        WaterWidgetProvider.refreshAll(this)
        render()
    }

    private fun stepInterval(delta: Int) {
        val next = (settings.interval + delta).coerceIn(Schedule.MIN_INTERVAL, Schedule.MAX_INTERVAL)
        update(settings.copy(interval = next))
    }

    private fun stepGoal(delta: Int) {
        val next = (settings.goalMl + delta).coerceIn(HydrationHistory.MIN_GOAL_ML, HydrationHistory.MAX_GOAL_ML)
        hydrationStore.updateTodayGoal(next)
        update(settings.copy(goalMl = next))
    }

    private fun stepGlass(delta: Int) {
        val next = (settings.glassMl + delta).coerceIn(HydrationHistory.MIN_GLASS_ML, HydrationHistory.MAX_GLASS_ML)
        update(settings.copy(glassMl = next))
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
            settings = store.load()
            render()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingTestAfterPermission = false
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            return
        }
        Scheduler.enable(this)
        settings = store.load()
        render()
    }

    private fun onTestNotification() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingTestAfterPermission = true
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            return
        }
        Notifier.show(this, Kind.REGULAR)
        Toast.makeText(this, R.string.test_sent, Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Framework Activity API; avoids pulling in AndroidX")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATIONS) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            if (pendingTestAfterPermission) {
                pendingTestAfterPermission = false
                Notifier.show(this, Kind.REGULAR)
                Toast.makeText(this, R.string.test_sent, Toast.LENGTH_SHORT).show()
            } else {
                Scheduler.enable(this)
                settings = store.load()
                render()
            }
        } else {
            pendingTestAfterPermission = false
            Toast.makeText(this, R.string.notif_denied, Toast.LENGTH_LONG).show()
        }
    }

    // ---- view helpers ----------------------------------------------------------------------

    private fun card(p: Palette) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = GradientDrawable().apply {
            setColor(p.card)
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), p.cardBorder)
        }
    }

    private fun statTile(p: Palette, title: String, value: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = roundedRect(p.trackBg, dp(10))
        addView(label(title, 12f, color = p.textDim))
        addView(label(value, 16f, bold = true, color = p.text).withMargins(top = dp(2)))
    }

    private fun roundedRect(color: Int, radiusPx: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx.toFloat()
    }

    private fun actionButton(text: String, bgColor: Int, textColor: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(textColor)
        background = roundedRect(bgColor, dp(10))
        setPadding(dp(8), dp(10), dp(8), dp(10))
        minimumHeight = dp(42)
        setOnClickListener { onClick() }
    }

    private fun smallButton(text: String, bgColor: Int, textColor: Int, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(textColor)
        background = roundedRect(bgColor, dp(8))
        setPadding(dp(12), dp(6), dp(12), dp(6))
        minimumHeight = dp(36)
        minWidth = dp(44)
        setOnClickListener { onClick() }
    }

    private fun pickTime(initial: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(
            this, { _, h, m -> onPicked(h * 60 + m) },
            initial / 60, initial % 60, DateFormat.is24HourFormat(this),
        ).show()
    }

    private fun timeButton(p: Palette, minute: Int, onPicked: (Int) -> Unit) =
        smallButton(formatTime(minute), p.buttonBg, p.buttonText) {
            pickTime(minute, onPicked)
        }

    private fun formatTime(minute: Int): String =
        LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    private fun formatEpoch(millis: Long): String =
        formatZoned(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

    private fun formatZoned(zdt: ZonedDateTime): String {
        val time = zdt.toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
        val today = LocalDate.now(zdt.zone)
        return when (zdt.toLocalDate()) {
            today -> getString(R.string.today_label, time)
            today.plusDays(1) -> getString(R.string.tomorrow_label, time)
            else -> "${zdt.toLocalDate()} $time"
        }
    }

    private fun formatDuration(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> getString(R.string.minutes_short, m)
            m == 0 -> getString(R.string.hours_short, h)
            else -> getString(R.string.hours_minutes_short, h, m)
        }
    }

    private fun label(
        text: String,
        size: Float = 16f,
        center: Boolean = false,
        bold: Boolean = false,
        color: Int,
    ) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (center) gravity = Gravity.CENTER
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        views.forEach {
            addView(
                it,
                it.layoutParams ?: LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
    }

    private fun <V : View> V.withMargins(
        start: Int = 0,
        top: Int = 0,
        end: Int = 0,
        bottom: Int = 0,
    ): V = apply {
        val existing = layoutParams
        val lp = if (existing is LinearLayout.LayoutParams) existing else LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        )
        lp.marginStart = start
        lp.topMargin = top
        lp.marginEnd = end
        lp.bottomMargin = bottom
        layoutParams = lp
    }

    private fun <V : View> V.weighted(startMargin: Int = 0, endMargin: Int = 0): V = apply {
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = startMargin
            marginEnd = endMargin
        }
    }

    private fun LinearLayout.add(v: View) = addView(
        v,
        v.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
    )

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1
        const val REQUEST_EXPORT_CSV = 2
        const val REQUEST_IMPORT_CSV = 3
    }
}
