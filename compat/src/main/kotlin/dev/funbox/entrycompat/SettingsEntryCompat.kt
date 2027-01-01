package dev.funbox.entrycompat

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import dev.funbox.entry.QqHost

class SettingsEntryCompat : IXposedHookLoadPackage {
    override fun handleLoadPackage(param: XC_LoadPackage.LoadPackageParam) {
        QqHost.onApplicationAttached(param) { context, build ->
            if (build != QqHost.BUILD_9_1_25) return@onApplicationAttached
            try {
                val launcher = FunBoxLauncher()
                QqSettingsList(context.classLoader).install(launcher::findClick)
                log("ready for QQ build $build")
            } catch (error: ReflectiveOperationException) {
                log("unsupported QQ settings structure", error)
            } catch (error: LinkageError) {
                log("QQ settings classes unavailable", error)
            }
        }
    }
}

internal fun log(message: String, error: Throwable? = null) {
    XposedBridge.log("[FunBoxEntryCompat] $message")
    if (error != null) XposedBridge.log(error)
}
