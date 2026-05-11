package com.example.ethtracker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class PriceService : Service() {
    companion object {
        const val ACTION_PRICE_UPDATE = "com.example.ethtracker.PRICE_UPDATE"
        const val EXTRA_USD = "extra_usd"
        const val EXTRA_RUB = "extra_rub"
        const val EXTRA_JPY = "extra_jpy"
        const val EXTRA_ERROR = "extra_error"
        private const val TAG = "PriceService"
        private const val UPDATE_INTERVAL_MS = 30_000L
        private const val BASE_CURRENCY = "ETH"
        private const val TARGET_CURRENCIES = "USD,RUB,JPY"
        private const val API_URL =
            "https://min-api.cryptocompare.com/data/price" +
                    "?fsym=$BASE_CURRENCY&tsyms=$TARGET_CURRENCIES"

        // Уведомления
        private const val CHANNEL_ID = "eth_price_channel"
        private const val CHANNEL_NAME = "ETH Price Alerts"
        private const val NOTIF_ID = 1001

        // Порог изменения цены для уведомления (в USD)
        private const val THRESHOLD_USD = 1.0
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var client: OkHttpClient
    private lateinit var notificationManager: NotificationManager

    // Цена на момент последнего уведомления
    private var lastNotifiedPrice: Double? = null

    private val fetchRunnable = object : Runnable {
        override fun run() {
            fetchPrice()
            handler.postDelayed(this, UPDATE_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.post(fetchRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(fetchRunnable)
        client.dispatcher.cancelAll()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // Канал уведомлений
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Уведомления об изменении курса ETH"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    // Сетевой запрос
    private fun fetchPrice() {
        val request = Request.Builder().url(API_URL).build()
        Log.d(TAG, "fetchPrice: запрос к API")

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.e(TAG, "onFailure: ${e.message}")
                broadcastError(e.message ?: "Нет соединения")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    if (!resp.isSuccessful) {
                        broadcastError("HTTP ${resp.code}")
                        return
                    }
                    val body = resp.body?.string() ?: run {
                        broadcastError("Пустой ответ")
                        return
                    }
                    try {
                        val json = JSONObject(body)
                        val usd = json.getDouble("USD")
                        val rub = json.getDouble("RUB")
                        val jpy = json.getDouble("JPY")

                        checkAndNotify(usd)
                        broadcastPrice(usd, rub, jpy)
                    } catch (e: Exception) {
                        broadcastError("Ошибка парсинга: ${e.message}")
                    }
                }
            }
        })
    }

    // Логика уведомлений
    private fun checkAndNotify(currentUsd: Double) {
        val prev = lastNotifiedPrice

        if (prev == null) {
            lastNotifiedPrice = currentUsd
            return
        }

        val delta = currentUsd - prev

        if (Math.abs(delta) >= THRESHOLD_USD) {
            val arrow = if (delta > 0) "↑" else "↓"
            val sign = if (delta > 0) "+" else ""
            val title = "$arrow ETH изменился на $sign${"%.2f".format(delta)} $"
            val message = "Текущая цена: ${"%.2f".format(currentUsd)} $"

            sendNotification(title, message)
            lastNotifiedPrice = currentUsd  // обновляем базу для следующего сравнения
            Log.d(TAG, "Уведомление: $title")
        }
    }

    private fun sendNotification(title: String, message: String) {
        // Тап по уведомлению открывает MainActivity
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)  // уведомление исчезает после тапа
            .build()

        notificationManager.notify(NOTIF_ID, notification)
    }

    private fun broadcastPrice(usd: Double, rub: Double, jpy: Double) {
        val intent = Intent(ACTION_PRICE_UPDATE).apply {
            putExtra(EXTRA_USD, usd)
            putExtra(EXTRA_RUB, rub)
            putExtra(EXTRA_JPY, jpy)
        }
        sendBroadcast(intent)
    }

    private fun broadcastError(message: String) {
        val intent = Intent(ACTION_PRICE_UPDATE).apply {
            putExtra(EXTRA_ERROR, message)
        }
        sendBroadcast(intent)
    }
}