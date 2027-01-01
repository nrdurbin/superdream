package app.lanternloom.game

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class SafeLaunchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!Breadcrumbs.previousLaunchIncomplete(this)) {
            openGame()
            return
        }
        val text = TextView(this).apply {
            setTextColor(0xFFF6F1DE.toInt())
            textSize = 16f
            setPadding(36, 36, 36, 36)
            this.text = Breadcrumbs.previousReport(this@SafeLaunchActivity)
        }
        val continueButton = Button(this).apply {
            this.text = "Continue"
            setOnClickListener { openGame() }
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF101814.toInt())
            addView(continueButton)
            addView(ScrollView(this@SafeLaunchActivity).apply { addView(text) })
        }
        setContentView(column)
    }

    private fun openGame() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
