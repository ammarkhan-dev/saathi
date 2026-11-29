package dev.ammarkhan.saathi

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val tv = TextView(this)
        tv.text = "Saathi\nनमस्ते भाई!"
        tv.textSize = 28f
        tv.gravity = Gravity.CENTER
        tv.setTextColor(Color.WHITE)
        tv.setBackgroundColor(Color.parseColor("#0B1020"))
        setContentView(tv)
    }
}
