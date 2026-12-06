package com.ios18.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/** Включение / выключение режима iOS 18. */
object IosMode {
    /** Показать заставку с логотипом при следующем открытии рабочего стола. */
    var pendingBoot = false

    fun alias(c: Context) = ComponentName(c, "com.ios18.launcher.HomeAlias")

    fun isEnabled(c: Context) = c.packageManager.getComponentEnabledSetting(alias(c)) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun canOverlay(c: Context) = Settings.canDrawOverlays(c)

    private fun setAlias(c: Context, on: Boolean) {
        c.packageManager.setComponentEnabledSetting(
            alias(c),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
    }

    /** Включить iOS 18: лаунчер появляется как домашний экран + летающее меню. */
    fun enable(c: Context) {
        pendingBoot = true
        setAlias(c, true)
        if (canOverlay(c)) FloatingService.start(c)
        goHome(c)
    }

    /** Выйти из iOS 18: убрать меню, убрать лаунчер из домашних, вернуть обычный рабочий стол. */
    fun exit(c: Context) {
        FloatingService.stop(c)
        setAlias(c, false)
        goHome(c)
    }

    fun goHome(c: Context) {
        c.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
