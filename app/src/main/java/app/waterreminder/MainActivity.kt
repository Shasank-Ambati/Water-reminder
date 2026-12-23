package app.waterreminder

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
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
import android.widget.SeekBar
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
        val cardHero: Int,
        val cardBorder: Int,
        val divider: Int,
        val text: Int,
        val textDim: Int,
        val accent: Int,
        val accentSoft: Int,
        val accentMid: Int,
        val success: Int,
        val successSoft: Int,
        val warning: Int,
        val warningSoft: Int,
        val danger: Int,
        val buttonBg: Int,
        val buttonText: Int,
        val trackBg: Int,
        val ripple: Int,
    )

    private fun palette(): Palette {
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        return if (dark) {
            Palette(
                bg = Color.parseColor("#090E1A"),
                card = Color.parseColor("#111A2E"),
                cardHero = Color.parseColor("#12213B"),
                cardBorder = Color.parseColor("#1E2D4A"),
                divider = Color.parseColor("#1D2B44"),
                text = Color.parseColor("#F8FAFC"),
                textDim = Color.parseColor("#94A3B8"),
                accent = Color.parseColor("#38BDF8"),
                accentSoft = Color.parseColor("#10334C"),
                accentMid = Color.parseColor("#0284C7"),
                success = Color.parseColor("#34D399"),
                successSoft = Color.parseColor("#0E3A2F"),
                warning = Color.parseColor("#FBBF24"),
                warningSoft = Color.parseColor("#3B2B10"),
                danger = Color.parseColor("#F87171"),
                buttonBg = Color.parseColor("#1B2840"),
                buttonText = Color.parseColor("#E2E8F0"),
                trackBg = Color.parseColor("#1B2840"),
                ripple = Color.parseColor("#33FFFFFF"),
            )
        } else {
            Palette(
                bg = Color.parseColor("#F4F7FB"),
                card = Color.parseColor("#FFFFFF"),
                cardHero = Color.parseColor("#F8FCFF"),
                cardBorder = Color.parseColor("#E2E8F0"),
                divider = Color.parseColor("#EDF2F7"),
                text = Color.parseColor("#0F172A"),
                textDim = Color.parseColor("#64748B"),
                accent = Color.parseColor("#0284C7"),
                accentSoft = Color.parseColor("#E0F2FE"),
                accentMid = Color.parseColor("#7DD3FC"),
                success = Color.parseColor("#059669"),
                successSoft = Color.parseColor("#D1FAE5"),
                warning = Color.parseColor("#D97706"),
                warningSoft = Color.parseColor("#FEF3C7"),
                danger = Color.parseColor("#DC2626"),
                buttonBg = Color.parseColor("#EDF2F7"),
                buttonText = Color.parseColor("#0F172A"),
                trackBg = Color.parseColor("#E2E8F0"),
                ripple = Color.parseColor("#22000000"),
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
            setPadding(dp(16), dp(14), dp(16), dp(28))
        }
        scrollView = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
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
            label(getString(R.string.privacy), 12f, center = true, color = p.textDim)
                .withMargins(top = dp(10), bottom = dp(8)),
        )

        scrollView.post { scrollView.scrollY = prevScroll }
    }

    private fun renderHeader(p: Palette, on: Boolean) {
        val iconWrap = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = roundedRect(p.accentSoft, dp(12))
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(12) }
            addView(
                ImageView(this@MainActivity).apply {
                    setImageResource(R.drawable.ic_drop)
                    setColorFilter(p.accent)
                    layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                },
            )
        }
        val title = label(getString(R.string.app_name), 21f, bold = true, color = p.text).weighted()

        val dot = View(this).apply {
            background = roundedRect(if (on) p.success else p.textDim, dp(99))
            layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply { marginEnd = dp(6) }
        }
        val pillText = label(
            getString(if (on) R.string.pill_on else R.string.pill_off),
            12f,
            bold = true,
            color = if (on) p.success else p.textDim,
        )
        val pill = row(dot, pillText).apply {
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = roundedRect(if (on) p.successSoft else p.trackBg, dp(99))
        }
        content.add(row(iconWrap, title, pill).withMargins(bottom = dp(14)))
    }

    private fun renderTabBar(p: Palette) {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = roundedRect(p.trackBg, dp(14))
        }
        bar.addView(
            pillButton(
                getString(R.string.tab_hydration),
                if (activeTab == Tab.HYDRATION) p.card else Color.TRANSPARENT,
                if (activeTab == Tab.HYDRATION) p.text else p.textDim,
                p.ripple,
                radiusDp = 10,
            ) {
                activeTab = Tab.HYDRATION
                scrollView.scrollTo(0, 0)
                render()
            }.weighted(endMargin = dp(4)),
        )
        bar.addView(
            pillButton(
                getString(R.string.tab_schedule),
                if (activeTab == Tab.SCHEDULE) p.card else Color.TRANSPARENT,
                if (activeTab == Tab.SCHEDULE) p.text else p.textDim,
                p.ripple,
                radiusDp = 10,
            ) {
                activeTab = Tab.SCHEDULE
                scrollView.scrollTo(0, 0)
                render()
            }.weighted(),
        )
        content.add(bar.withMargins(bottom = dp(14)))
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

        val infoCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        infoCol.addView(label(statusTitle, 15f, bold = true, color = p.text))
        if (on) {
            val next = Scheduler.nextScheduled(this)
            val nextText = if (next != null) {
                getString(R.string.next_reminder_at, formatZoned(next.first))
            } else {
                getString(R.string.next_reminder_none)
            }
            infoCol.addView(label(nextText, 13f, color = p.accent).withMargins(top = dp(3)))
        }

        val toggleBtn = pillButton(
            text = getString(if (on) R.string.action_turn_off else R.string.action_turn_on),
            bgColor = if (on) p.buttonBg else p.accent,
            textColor = if (on) p.buttonText else Color.WHITE,
            rippleColor = p.ripple,
            radiusDp = 99,
        ) { onToggle() }

        c.add(row(infoCol.weighted(endMargin = dp(10)), toggleBtn))

        if (on && Build.VERSION.SDK_INT >= 31 && !Scheduler.canScheduleExactAlarms(this)) {
            val warnRow = row(
                label(getString(R.string.exact_alarm_warning), 12f, color = p.warning).weighted(endMargin = dp(8)),
                pillButton(getString(R.string.exact_alarm_fix), p.warningSoft, p.warning, p.ripple, 99) {
                    val intent = Intent(
                        AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:$packageName"),
                    )
                    runCatching { startActivity(intent) }
                },
            )
            c.add(warnRow.withMargins(top = dp(10)))
        }

        c.add(divider(p).withMargins(top = dp(12), bottom = dp(10)))

        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        if (on) {
            if (isPaused) {
                actionRow.addView(
                    pillButton(getString(R.string.action_resume), p.warningSoft, p.warning, p.ripple, 10) {
                        Scheduler.resume(this)
                        settings = store.load()
                        render()
                    }.weighted(endMargin = dp(8)),
                )
            } else {
                actionRow.addView(
                    pillButton(getString(R.string.action_skip_next), p.buttonBg, p.buttonText, p.ripple, 10) {
                        Scheduler.skipNext(this)
                        settings = store.load()
                        render()
                    }.weighted(endMargin = dp(8)),
                )
                actionRow.addView(
                    pillButton(getString(R.string.action_pause_today), p.buttonBg, p.buttonText, p.ripple, 10) {
                        Scheduler.pauseUntilTomorrow(this)
                        settings = store.load()
                        render()
                    }.weighted(endMargin = dp(8)),
                )
            }
        }
        actionRow.addView(
            pillButton(getString(R.string.action_test_notif), p.accentSoft, p.accent, p.ripple, 10) {
                onTestNotification()
            }.let { if (!on) it.weighted() else it },
        )
        c.add(actionRow)

        content.add(c.withMargins(bottom = dp(14)))
    }

    private fun renderHydrationCard(
        p: Palette,
        today: LocalDate,
        records: Map<LocalDate, HydrationHistory.DayRecord>,
    ) {
        val c = card(p, hero = true)
        val todayMl = records[today]?.ml ?: 0
        val goalMl = settings.goalMl
        val pct = ((todayMl * 100f) / goalMl).toInt().coerceAtLeast(0)
        val streak = HydrationHistory.currentStreak(records, today)
        val goalMet = todayMl >= goalMl

        val unitToggle = pillButton(
            getString(if (settings.unit == VolumeUnit.ML) R.string.unit_ml else R.string.unit_oz),
            p.buttonBg,
            p.buttonText,
            p.ripple,
            radiusDp = 99,
        ) {
            val nextUnit = if (settings.unit == VolumeUnit.ML) VolumeUnit.OZ else VolumeUnit.ML
            update(settings.copy(unit = nextUnit))
        }

        val streakPill = TextView(this).apply {
            text = getString(R.string.streak_days, streak)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (streak > 0) p.success else p.textDim)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = roundedRect(if (streak > 0) p.successSoft else p.trackBg, dp(99))
        }

        c.add(
            row(
                label(getString(R.string.section_hydration), 17f, bold = true, color = p.text).weighted(),
                unitToggle.withRowMargins(end = dp(8)),
                streakPill,
            ),
        )

        // Hero circular gauge
        val ring = HydrationRingView(this).apply {
            configure(
                currentMl = todayMl,
                goalMl = goalMl,
                primary = HydrationUnits.formatVolume(todayMl, settings.unit),
                secondary = "of ${HydrationUnits.formatVolume(goalMl, settings.unit)}",
                pctLabel = "$pct%",
                trackColor = p.trackBg,
                ringColor = if (goalMet) p.success else p.accent,
                primaryColor = p.text,
                secondaryColor = p.textDim,
            )
            layoutParams = LinearLayout.LayoutParams(dp(176), dp(176)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8)
            }
        }
        c.addView(ring)

        // Quick log pills
        val logRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        logRow.addView(
            pillButton(
                getString(R.string.add_fmt, HydrationUnits.formatVolume(settings.sipMl, settings.unit)),
                p.accentSoft,
                p.accent,
                p.ripple,
                radiusDp = 12,
            ) { logIntake(settings.sipMl) }.weighted(endMargin = dp(6)),
        )
        logRow.addView(
            pillButton(
                getString(R.string.add_fmt, HydrationUnits.formatVolume(settings.glassMl, settings.unit)),
                p.accent,
                Color.WHITE,
                p.ripple,
                radiusDp = 12,
            ) { logIntake(settings.glassMl) }.weighted(endMargin = dp(6)),
        )
        logRow.addView(
            pillButton(
                getString(R.string.add_fmt, HydrationUnits.formatVolume(settings.bottleMl, settings.unit)),
                p.accentSoft,
                p.accent,
                p.ripple,
                radiusDp = 12,
            ) { logIntake(settings.bottleMl) }.weighted(endMargin = dp(6)),
        )
        logRow.addView(
            pillButton(
                getString(R.string.undo_fmt, HydrationUnits.formatVolume(settings.glassMl, settings.unit)),
                p.buttonBg,
                p.buttonText,
                p.ripple,
                radiusDp = 12,
            ) { logIntake(-settings.glassMl) }.weighted(),
        )
        c.add(logRow.withMargins(top = dp(6)))

        c.add(divider(p).withMargins(top = dp(14), bottom = dp(12)))

        c.add(
            row(
                pillButton("−", p.buttonBg, p.buttonText, p.ripple, 10) { stepGoal(-HydrationHistory.GOAL_STEP_ML) },
                label(
                    getString(R.string.daily_goal_label, HydrationUnits.formatVolume(settings.goalMl, settings.unit)),
                    14f,
                    center = true,
                    bold = true,
                    color = p.text,
                ).weighted(),
                pillButton("+", p.buttonBg, p.buttonText, p.ripple, 10) { stepGoal(HydrationHistory.GOAL_STEP_ML) },
            ),
        )
        c.add(
            row(
                pillButton("−", p.buttonBg, p.buttonText, p.ripple, 10) { stepGlass(-HydrationHistory.GLASS_STEP_ML) },
                label(
                    getString(R.string.glass_size_label, HydrationUnits.formatVolume(settings.glassMl, settings.unit)),
                    14f,
                    center = true,
                    bold = true,
                    color = p.text,
                ).weighted(),
                pillButton("+", p.buttonBg, p.buttonText, p.ripple, 10) { stepGlass(HydrationHistory.GLASS_STEP_ML) },
            ).withMargins(top = dp(8)),
        )

        content.add(c.withMargins(bottom = dp(14)))
    }

    private fun renderHistoryCard(
        p: Palette,
        today: LocalDate,
        records: Map<LocalDate, HydrationHistory.DayRecord>,
    ) {
        val c = card(p)
        c.add(label(getString(R.string.section_history), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.last_7_days), 13f, color = p.textDim).withMargins(top = dp(3)))

        val last7 = HydrationHistory.recentDays(records, today, 7, settings.goalMl)
        val chart = WeeklyChartView(this).apply {
            configure(
                days = last7,
                today = today,
                goalMl = settings.goalMl,
                trackColor = p.trackBg,
                accentColor = p.accent,
                successColor = p.success,
                dimColor = p.textDim,
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(116),
            ).apply { topMargin = dp(8) }
        }
        c.addView(chart)

        c.add(divider(p).withMargins(top = dp(14), bottom = dp(12)))

        // Monthly Calendar Heatmap
        c.add(label(getString(R.string.month_calendar), 13f, color = p.textDim))
        val monthTitle = "${calendarMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${calendarMonth.year}"
        c.add(
            row(
                pillButton("◀", p.buttonBg, p.buttonText, p.ripple, 10) {
                    calendarMonth = calendarMonth.minusMonths(1)
                    render()
                },
                label(monthTitle, 15f, center = true, bold = true, color = p.text).weighted(),
                pillButton("▶", p.buttonBg, p.buttonText, p.ripple, 10) {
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
                label(dow.getDisplayName(TextStyle.NARROW, Locale.getDefault()), 11f, center = true, bold = true, color = p.textDim)
                    .weighted(),
            )
        }
        c.add(dowHeader.withMargins(top = dp(10)))

        val monthDays = HydrationHistory.monthDays(records, calendarMonth.year, calendarMonth.monthValue, settings.goalMl)
        val firstOffset = monthDays.first().date.dayOfWeek.value - 1
        val cells = List(firstOffset) { null } + monthDays
        cells.chunked(7).forEach { week ->
            val weekRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0 until 7) {
                val rec = week.getOrNull(i)
                if (rec == null) {
                    weekRow.addView(View(this).weighted())
                } else {
                    val isFuture = rec.date.isAfter(today)
                    val ratio = if (rec.goalMl > 0) rec.ml.toFloat() / rec.goalMl else 0f
                    val cellBg = when {
                        isFuture -> Color.TRANSPARENT
                        rec.ml == 0 -> p.trackBg
                        ratio >= 1f -> p.success
                        ratio >= 0.5f -> p.accentMid
                        else -> p.accentSoft
                    }
                    val cellText = when {
                        isFuture -> p.textDim
                        ratio >= 1f -> Color.WHITE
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
                            cornerRadius = dp(8).toFloat()
                            if (rec.date == today) setStroke(dp(1) + 1, p.accent)
                        }
                        setPadding(0, dp(7), 0, dp(7))
                        if (!isFuture) {
                            setOnClickListener { showEditDayDialog(rec) }
                        }
                    }
                    weekRow.addView(cell.weighted(startMargin = dp(2), endMargin = dp(2)))
                }
            }
            c.add(weekRow.withMargins(top = dp(4)))
        }

        c.add(divider(p).withMargins(top = dp(14), bottom = dp(12)))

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
        c.add(statRow1)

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
            pillButton(
                getString(if (showYearlyBreakdown) R.string.hide_yearly else R.string.show_yearly),
                p.buttonBg,
                p.buttonText,
                p.ripple,
                10,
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

        val backupRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        backupRow.addView(
            pillButton(getString(R.string.export_csv), p.accentSoft, p.accent, p.ripple, 10) { launchExportCsv() }
                .weighted(endMargin = dp(8)),
        )
        backupRow.addView(
            pillButton(getString(R.string.import_csv), p.buttonBg, p.buttonText, p.ripple, 10) { launchImportCsv() }
                .weighted(),
        )
        c.add(backupRow.withMargins(top = dp(10)))

        content.add(c.withMargins(bottom = dp(14)))
    }

    private fun renderHoursCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_hours), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.hours_overnight_hint), 13f, color = p.textDim).withMargins(top = dp(3)))
        c.add(
            row(
                label(getString(R.string.from), 14f, color = p.textDim).withRowMargins(end = dp(8)),
                timeButton(p, settings.start) { update(settings.copy(start = it), activeHoursCheck = it to settings.end) },
                label(getString(R.string.to), 14f, color = p.textDim).withRowMargins(start = dp(12), end = dp(8)),
                timeButton(p, settings.end) { update(settings.copy(end = it), activeHoursCheck = settings.start to it) },
            ).withMargins(top = dp(12)),
        )
        c.add(divider(p).withMargins(top = dp(14), bottom = dp(10)))
        c.add(
            Switch(this).apply {
                setText(R.string.stop_when_goal)
                setTextColor(p.text)
                textSize = 14f
                isChecked = settings.stopWhenGoalReached
                setOnCheckedChangeListener { _, checked ->
                    update(settings.copy(stopWhenGoalReached = checked))
                }
            },
        )
        content.add(c.withMargins(bottom = dp(14)))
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
                pillButton(
                    getString(labelRes),
                    if (selected) p.accent else p.buttonBg,
                    if (selected) Color.WHITE else p.buttonText,
                    p.ripple,
                    10,
                ) {
                    update(settings.copy(weekendMode = mode))
                }.weighted(endMargin = if (idx < 2) dp(6) else 0),
            )
        }
        c.add(modeRow.withMargins(top = dp(10)))

        if (settings.weekendMode == WeekendMode.CUSTOM) {
            c.add(
                row(
                    label(getString(R.string.from), 14f, color = p.textDim).withRowMargins(end = dp(8)),
                    timeButton(p, settings.weekendStart) {
                        update(settings.copy(weekendStart = it), activeHoursCheck = it to settings.weekendEnd)
                    },
                    label(getString(R.string.to), 14f, color = p.textDim).withRowMargins(start = dp(12), end = dp(8)),
                    timeButton(p, settings.weekendEnd) {
                        update(settings.copy(weekendEnd = it), activeHoursCheck = settings.weekendStart to it)
                    },
                ).withMargins(top = dp(12)),
            )
        }
        content.add(c.withMargins(bottom = dp(14)))
    }

    private fun renderIntervalCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_interval), 17f, bold = true, color = p.text))
        val intervalLabel = label(
            getString(R.string.interval_value, formatDuration(settings.interval)),
            16f,
            center = true,
            bold = true,
            color = p.accent,
        )
        c.add(
            row(
                pillButton("−", p.buttonBg, p.buttonText, p.ripple, 10) { stepInterval(-Schedule.INTERVAL_STEP) },
                intervalLabel.weighted(),
                pillButton("+", p.buttonBg, p.buttonText, p.ripple, 10) { stepInterval(Schedule.INTERVAL_STEP) },
            ).withMargins(top = dp(10)),
        )
        val steps = (Schedule.MAX_INTERVAL - Schedule.MIN_INTERVAL) / Schedule.INTERVAL_STEP
        val seek = SeekBar(this).apply {
            max = steps
            progress = ((settings.interval - Schedule.MIN_INTERVAL) / Schedule.INTERVAL_STEP).coerceIn(0, steps)
            progressTintList = ColorStateList.valueOf(p.accent)
            thumbTintList = ColorStateList.valueOf(p.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, prog: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val mins = Schedule.MIN_INTERVAL + prog * Schedule.INTERVAL_STEP
                        intervalLabel.text = getString(R.string.interval_value, formatDuration(mins))
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {
                    val prog = sb?.progress ?: return
                    val mins = Schedule.MIN_INTERVAL + prog * Schedule.INTERVAL_STEP
                    update(settings.copy(interval = mins))
                }
            })
        }
        c.add(seek.withMargins(top = dp(10)))
        content.add(c.withMargins(bottom = dp(14)))
    }

    private fun renderMealsCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_meals), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.meals_hint), 13f, color = p.textDim).withMargins(top = dp(3)))
        mealRow(c, p, R.string.lunch, settings.lunch) { update(settings.copy(lunch = it), mealRange = it.start to it.end) }
        c.add(divider(p).withMargins(top = dp(12)))
        mealRow(c, p, R.string.dinner, settings.dinner) { update(settings.copy(dinner = it), mealRange = it.start to it.end) }
        content.add(c.withMargins(bottom = dp(14)))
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
                    label(getString(R.string.from), 14f, color = p.textDim).withRowMargins(end = dp(8)),
                    timeButton(p, meal.start) { onChange(meal.copy(start = it)) },
                    label(getString(R.string.to), 14f, color = p.textDim).withRowMargins(start = dp(12), end = dp(8)),
                    timeButton(p, meal.end) { onChange(meal.copy(end = it)) },
                ).withMargins(top = dp(8)),
            )
        }
    }

    private fun renderCustomCard(p: Palette) {
        val c = card(p)
        c.add(label(getString(R.string.section_custom), 17f, bold = true, color = p.text))
        c.add(label(getString(R.string.custom_hint), 13f, color = p.textDim).withMargins(top = dp(3)))
        if (settings.custom.isEmpty()) {
            c.add(label(getString(R.string.custom_none), 14f, color = p.textDim).withMargins(top = dp(8)))
        }
        settings.custom.forEach { minute ->
            c.add(
                row(
                    label(formatTime(minute), 16f, bold = true, color = p.text).weighted(),
                    pillButton(getString(R.string.remove), p.buttonBg, p.danger, p.ripple, 10) {
                        update(settings.copy(custom = settings.custom - minute))
                    },
                ).withMargins(top = dp(8)),
            )
        }
        c.add(
            pillButton(getString(R.string.add_reminder), p.accentSoft, p.accent, p.ripple, 12) {
                addCustom()
            }.withMargins(top = dp(12)),
        )
        content.add(c.withMargins(bottom = dp(14)))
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

    private fun card(p: Palette, hero: Boolean = false) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = GradientDrawable().apply {
            setColor(if (hero) p.cardHero else p.card)
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), p.cardBorder)
        }
    }

    private fun divider(p: Palette) = View(this).apply {
        setBackgroundColor(p.divider)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
    }

    private fun statTile(p: Palette, title: String, value: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = roundedRect(p.trackBg, dp(12))
        addView(label(title, 12f, color = p.textDim))
        addView(label(value, 16f, bold = true, color = p.text).withMargins(top = dp(2)))
    }

    private fun roundedRect(color: Int, radiusPx: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusPx.toFloat()
    }

    private fun pillButton(
        text: String,
        bgColor: Int,
        textColor: Int,
        rippleColor: Int,
        radiusDp: Int = 10,
        onClick: () -> Unit,
    ) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setTextColor(textColor)
        stateListAnimator = null
        elevation = 0f
        background = RippleDrawable(
            ColorStateList.valueOf(rippleColor),
            roundedRect(bgColor, dp(radiusDp)),
            null,
        )
        setPadding(dp(10), dp(7), dp(10), dp(7))
        minimumHeight = dp(36)
        minHeight = dp(36)
        minimumWidth = dp(38)
        minWidth = dp(38)
        maxLines = 1
        setOnClickListener { onClick() }
    }

    private fun pickTime(initial: Int, onPicked: (Int) -> Unit) {
        TimePickerDialog(
            this, { _, h, m -> onPicked(h * 60 + m) },
            initial / 60, initial % 60, DateFormat.is24HourFormat(this),
        ).show()
    }

    private fun timeButton(p: Palette, minute: Int, onPicked: (Int) -> Unit) =
        pillButton(formatTime(minute), p.buttonBg, p.buttonText, p.ripple, 10) {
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

    private fun <V : View> V.withRowMargins(
        start: Int = 0,
        top: Int = 0,
        end: Int = 0,
        bottom: Int = 0,
    ): V = apply {
        val existing = layoutParams
        val lp = if (existing is LinearLayout.LayoutParams) existing else LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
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
