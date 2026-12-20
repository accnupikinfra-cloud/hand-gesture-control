package com.handgesture.control

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusView: TextView
    private lateinit var toggle: Button

    private val permLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "Hand Gesture Control"

        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        statusView = TextView(this).apply { textSize = 16f }
        root.addView(statusView)

        val b1 = Button(this).apply {
            text = "1. Allow camera and notifications"
            setOnClickListener { requestPermissions() }
        }
        val b2 = Button(this).apply {
            text = "2. Turn on accessibility service"
            setOnClickListener {
                Toast.makeText(
                    this@MainActivity,
                    "Find \"Hand Gesture Control\" and switch it on",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        toggle = Button(this).apply {
            setOnClickListener { toggleService() }
        }
        root.addView(b1)
        root.addView(b2)
        root.addView(toggle)

        root.addView(TextView(this).apply {
            textSize = 15f
            setPadding(0, pad, 0, 0)
            text = """
                GESTURES (hold your hand upright, 30-50 cm from the front camera)

                Open palm, swipe left/right/up/down
                  -> swipes the screen (photos, pages, reels, scrolling)

                "L" shape (thumb + index out, others folded)
                  -> spread fingers = zoom in, bring together = zoom out

                3 fingers up (index, middle, ring)
                  -> move your hand to drag a zoomed picture

                Point (index only), hold 1 s  -> Back
                Fist, hold 1.2 s              -> Home
                Peace sign, hold 1 s          -> Recent apps
                Rock sign (index + pinky), hold 2 s -> Lock screen

                The notification shows the pose the camera sees, so you can check your hand shape.
            """.trimIndent()
        })

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun neededPermissions(): Array<String> {
        val list = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
        return list.toTypedArray()
    }

    private fun cameraOk() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestPermissions() {
        permLauncher.launch(neededPermissions())
    }

    private fun toggleService() {
        val svc = Intent(this, CameraService::class.java)
        if (CameraService.running) {
            stopService(svc)
        } else {
            if (!cameraOk()) {
                requestPermissions()
                return
            }
            if (GestureAccessibilityService.instance == null) {
                Toast.makeText(this, "Turn on the accessibility service first (step 2)", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                return
            }
            ContextCompat.startForegroundService(this, svc)
        }
        statusView.postDelayed({ refresh() }, 600)
    }

    private fun refresh() {
        val a11y = GestureAccessibilityService.instance != null
        val running = CameraService.running
        statusView.text = "Camera permission: " + (if (cameraOk()) "OK" else "MISSING") +
            "\nAccessibility service: " + (if (a11y) "ON" else "OFF") +
            "\nGesture control: " + (if (running) "RUNNING" else "stopped")
        toggle.text = if (running) "3. STOP gesture control" else "3. START gesture control"
    }
}
