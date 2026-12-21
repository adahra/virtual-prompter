package com.tovi.adahra.virtual_prompter

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private val channelName = "com.tovi.adahra.virtual_prompter/overlay"
    private val packageName = "com.tovi.adahra.virtual_prompter"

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

                    "hasManageExternalStorage" -> {
                        result.success(hasManageExternalStorage())
                    }

                    "requestManageExternalStorage" -> {
                        requestManageExternalStorage()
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

                    "updateScript" -> {
                        val script = call.argument<String>("script") ?: ""
                        val intent = Intent(this, PrompterOverlayService::class.java).apply {
                            action = PrompterOverlayService.ACTION_UPDATE_SCRIPT
                            putExtra(PrompterOverlayService.EXTRA_SCRIPT, script)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(intent)
                        } else {
                            startService(intent)
                        }
                        result.success(null)
                    }

                    "getAppFilesDirPath" -> {
                        result.success(filesDir.absolutePath)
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
    
        private fun hasManageExternalStorage(): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                false
            }
        }
    
        private fun requestManageExternalStorage() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }
}
