package com.chizberg.rewind.app

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.chizberg.rewind.core.redux.Property
import com.chizberg.rewind.features.settings.AppIcon

fun makeAppIconProperty(context: Context): Property<AppIcon> {
    val packageManager = context.packageManager
    val component = { icon: AppIcon ->
        ComponentName(context, "${context.packageName}.icon.${icon.name}")
    }
    return Property(
        getter = {
            AppIcon.entries.firstOrNull {
                packageManager.getComponentEnabledSetting(component(it)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } ?: AppIcon.RewindSimple
        },
        setter = { icon ->
            (listOf(icon) + (AppIcon.entries - icon)).forEach {
                packageManager.setComponentEnabledSetting(
                    component(it),
                    if (it == icon) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP,
                )
            }
        },
    )
}
