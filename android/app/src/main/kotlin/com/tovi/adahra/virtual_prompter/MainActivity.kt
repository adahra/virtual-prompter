package com.tovi.adahra.virtual_prompter

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val channelName = "com.tovi.adahra.virtual_prompter/overlay"

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, channelName)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "hasPermission" -> {
                        result.success(hasOverlayPermission())
                    }

                    "requestPermission" -> {
                        requestOverlayPermission()
                        result.success(null)
                    }

                    "startOverlay" -> {
                        val script = call.argument<String>("script") ?: ""
                        if (!hasOverlayPermission()) {
                            result.error("NO_PERMISSION", "Izin overlay belum aktif", null)
                            return@setMethodCallHandler
                        }

                        val intent = Intent(this, PrompterOverlayService::class.java).apply {
                            putExtra(PrompterOverlayService.EXTRA_SCRIPT, script)
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(intent)
                        } else {
                            startService(intent)
                        }

                        moveTaskToBack(true)
                        result.success(null)
                    }

                    "stopOverlay" -> {
                        val intent = Intent(this, PrompterOverlayService::class.java)
                        stopService(intent)
                        result.success(null)
                    }

                    else -> result.notImplemented()
                }
            }
    }

    private fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }
}
