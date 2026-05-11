package com.example.ethtracker

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var tvPrice: TextView
    private lateinit var tvPriceRub: TextView
    private lateinit var tvPriceJpy: TextView
    private lateinit var tvStatus: TextView
    private lateinit var btnStart: Button
    private lateinit var btnStop: Button

    // Запрос разрешения POST_NOTIFICATIONS
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ){}

    private val priceReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val usd = intent?.getDoubleExtra(PriceService.EXTRA_USD, 0.0) ?: 0.0
            val rub = intent?.getDoubleExtra(PriceService.EXTRA_RUB, 0.0) ?: 0.0
            val jpy = intent?.getDoubleExtra(PriceService.EXTRA_JPY, 0.0) ?: 0.0
            val error = intent?.getStringExtra(PriceService.EXTRA_ERROR)

            if (error != null) {
                tvStatus.text = "Ошибка: $error"
            } else {
                tvPrice.text = "ETH/USD: ${"%.2f".format(usd)} $"
                tvPriceRub.text = "ETH/RUB: ${"%.2f".format(rub)} ₽"
                tvPriceJpy.text = "ETH/JPY: ${"%.0f".format(jpy)} ¥"
                tvStatus.text = "Обновлено: ${java.text.SimpleDateFormat(
                    "HH:mm:ss", java.util.Locale.getDefault()
                ).format(java.util.Date())}"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvPrice = findViewById(R.id.tvPrice)
        tvPriceRub = findViewById(R.id.tvPriceRub)
        tvPriceJpy = findViewById(R.id.tvPriceJpy)
        tvStatus = findViewById(R.id.tvStatus)
        btnStart = findViewById(R.id.btnStart)
        btnStop = findViewById(R.id.btnStop)

        btnStart.setOnClickListener{startPriceService()}
        btnStop.setOnClickListener{stopPriceService()}

        askNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(PriceService.ACTION_PRICE_UPDATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(priceReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(priceReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(priceReceiver)
    }

    private fun startPriceService() {
        startService(Intent(this, PriceService::class.java))
        tvStatus.text = "Сервис запущен, ожидаем данные..."
        btnStart.isEnabled = false
        btnStop.isEnabled = true
    }

    private fun stopPriceService() {
        stopService(Intent(this, PriceService::class.java))
        tvStatus.text = "Сервис остановлен"
        btnStart.isEnabled = true
        btnStop.isEnabled = false
    }

    // Запрос разрешения на уведомления
    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}