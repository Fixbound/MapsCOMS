package com.mapscoms.app.diagnostic

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.mapscoms.app.MainActivity
import com.mapscoms.app.R

/**
 * Lightweight standalone activity (runs in its own process) to display and export
 * the crash stack trace even if the main UI fails during startup.
 */
class CrashReportActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val crashLog = intent?.getStringExtra(EXTRA_CRASH_LOG)
            ?: CrashLogManager.readLatestCrashLog(this)
            ?: getString(R.string.crash_log_empty)

        val pad = (16 * resources.displayMetrics.density).toInt()
        val gap = (10 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(pad, pad * 2, pad, pad)
        }

        val titleView = TextView(this).apply {
            text = getString(R.string.crash_report_screen_title)
            setTextColor(Color.parseColor("#F87171"))
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(titleView)

        val pathView = TextView(this).apply {
            text = getString(R.string.crash_report_saved_path)
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(0, gap / 2, 0, gap)
        }
        root.addView(pathView)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val copyBtn = Button(this).apply {
            text = getString(R.string.crash_log_copy)
            setOnClickListener {
                val clipboard = getSystemService(ClipboardManager::class.java)
                clipboard?.setPrimaryClip(ClipData.newPlainText("MapsCOMS Crash Log", crashLog))
                Toast.makeText(this@CrashReportActivity, R.string.crash_log_copied_toast, Toast.LENGTH_SHORT).show()
            }
        }
        val shareBtn = Button(this).apply {
            text = getString(R.string.capture_share_button)
            setOnClickListener {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, crashLog)
                }
                startActivity(Intent.createChooser(shareIntent, getString(R.string.crash_log_share_title)))
            }
        }
        val retryBtn = Button(this).apply {
            text = getString(R.string.crash_report_reopen_app)
            setOnClickListener {
                val mainIntent = Intent(this@CrashReportActivity, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(mainIntent)
                finish()
            }
        }

        val btnParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        buttonRow.addView(copyBtn, btnParams)
        buttonRow.addView(shareBtn, btnParams)
        buttonRow.addView(retryBtn, btnParams)
        root.addView(buttonRow)

        val logTextView = TextView(this).apply {
            text = crashLog
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11.5f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(0, gap, 0, gap)
        }
        val scrollView = ScrollView(this).apply {
            addView(logTextView)
        }
        root.addView(
            scrollView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)
    }

    companion object {
        const val EXTRA_CRASH_LOG = "extra_crash_log"
    }
}
