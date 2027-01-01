package dev.funbox.entry

import android.app.Application
import android.content.Context
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

internal object QqHost {
    const val PACKAGE = "com.tencent.mobileqq"
    const val BUILD_9_1_25 = 8368L
    const val FUNBOX_LABEL = "FunBox🍀"
    const val FUNBOX_ACTIVITY = "fun.box001.main.mainset.main.MainActivity"

    fun onApplicationAttached(param: XC_LoadPackage.LoadPackageParam, onAttach: (Context, Long) -> Unit) {
        if (param.packageName != PACKAGE || param.processName != PACKAGE) return

        val attach = Application::class.java.getDeclaredMethod("attach", Context::class.java)
        XposedBridge.hookMethod(attach, object : XC_MethodHook() {
            private var handled = false

            override fun afterHookedMethod(param: MethodHookParam) {
                if (handled || param.hasThrowable()) return
                val context = param.args[0] as Context
                if (context.packageName != PACKAGE) return
                handled = true
                @Suppress("DEPRECATION")
                val build = context.packageManager.getPackageInfo(PACKAGE, 0).longVersionCode
                onAttach(context, build)
            }
        })
    }

    fun isFunBoxTitle(label: CharSequence): Boolean =
        label.contains("FunBox", ignoreCase = true) || label.contains("趣味盒")
}
