package app.waterreminder

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var toggle: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannel(this)

        val pad = (24 * resources.displayMetrics.density).toInt()
        status = TextView(this).apply { textSize = 24f; gravity = Gravity.CENTER }
        toggle = Button(this).apply { setOnClickListener { onToggle() } }
        val schedule = TextView(this).apply {
            gravity = Gravity.CENTER
            text = getString(R.string.schedule, Config.INTERVAL_MINUTES.toInt(), Config.START_HOUR, Config.END_HOUR)
        }
        val privacy = TextView(this).apply {
            gravity = Gravity.CENTER
            alpha = 0.7f
            text = getString(R.string.privacy)
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            val gap = pad / 2
            listOf(status, schedule, toggle, privacy).forEach { v ->
                addView(v, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { setMargins(0, gap, 0, gap) })
            }
        })
        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val on = Scheduler.isEnabled(this)
        status.setText(if (on) R.string.status_on else R.string.status_off)
        toggle.setText(if (on) R.string.action_turn_off else R.string.action_turn_on)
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

    private companion object {
        const val REQUEST_NOTIFICATIONS = 1
    }
}
