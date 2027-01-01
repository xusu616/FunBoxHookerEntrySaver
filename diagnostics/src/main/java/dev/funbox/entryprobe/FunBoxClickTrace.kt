package dev.funbox.entryprobe

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XCallback
import dev.funbox.entry.FunBoxRuntime
import dev.funbox.entry.QqHost
import java.lang.reflect.Method

internal class FunBoxClickTrace(private val log: (String) -> Unit) {
    fun install() {
        val startActivity = Activity::class.java.getDeclaredMethod(
            "startActivityForResult", Intent::class.java, Int::class.javaPrimitiveType, Bundle::class.java,
        )
        observe(startActivity)
        Instrumentation::class.java.declaredMethods.filter { method ->
            method.name == "execStartActivity" && Intent::class.java in method.parameterTypes
        }.forEach(::observe)
    }

    private fun observe(method: Method) {
        val intentIndex = method.parameterTypes.indexOf(Intent::class.java)
        XposedBridge.hookMethod(method, object : XC_MethodHook(XCallback.PRIORITY_LOWEST) {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val intent = param.args[intentIndex] as? Intent ?: return
                val component = intent.component ?: return
                if (component.className != QqHost.FUNBOX_ACTIVITY) return
                log("entry-click ${method.name} component=${component.flattenToShortString()}")
                val tab = intent.getIntExtra("extra_tab", -1)
                log("entry-click intent action=${intent.action} flags=0x${intent.flags.toString(16)} extras=${intent.extras?.keySet()?.sorted()} tab=$tab")
                val stack = Thread.currentThread().stackTrace
                stack.drop(3).take(50).chunked(10).forEachIndexed { index, frames ->
                    log("entry-click stack[$index] ${frames.joinToString(" <- ") { "${it.className}.${it.methodName}" }}")
                }
                if (method.declaringClass != Activity::class.java) return
                val frame = stack.firstOrNull { it.className == "CtQ" && it.methodName == "BBB" } ?: return
                val launcher = try {
                    FunBoxRuntime.moduleLoader()?.loadClass(frame.className) ?: return
                } catch (error: ReflectiveOperationException) {
                    log("entry-click launcher unavailable ${error.javaClass.simpleName}")
                    return
                }
                for (candidate in launcher.declaredMethods.filter { it.name == frame.methodName }) {
                    log("entry-click launcher ${candidate.toGenericString()}")
                }
            }
        })
    }

}
