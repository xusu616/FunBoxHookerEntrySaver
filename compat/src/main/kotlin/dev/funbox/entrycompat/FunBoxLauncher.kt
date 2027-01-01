package dev.funbox.entrycompat

import android.content.Context
import android.view.View
import android.widget.Toast
import dev.funbox.entry.FunBoxRuntime
import java.lang.reflect.Modifier

internal class FunBoxLauncher {
    private var listener: View.OnClickListener? = null

    fun findClick(): View.OnClickListener? {
        if (System.getProperty("FunBoxLoadStatus") != "LOADED") return null
        listener?.let { return it }

        val loader = FunBoxRuntime.moduleLoader() ?: return null
        val launcher = loader.loadClass("CtQ").getMethod("BBB", Context::class.java, Int::class.javaPrimitiveType)
        if (!Modifier.isStatic(launcher.modifiers) || launcher.returnType != Void.TYPE) {
            throw NoSuchMethodException("CtQ.BBB(Context, int) must be static and return void")
        }

        return View.OnClickListener { view ->
            try {
                launcher.invoke(null, view.context, HOME_TAB)
                log("opened FunBox through CtQ.BBB")
            } catch (error: ReflectiveOperationException) {
                log("FunBox launcher failed", error)
                Toast.makeText(view.context, "无法打开 FunBox", Toast.LENGTH_SHORT).show()
            }
        }.also { listener = it }
    }

    private companion object {
        const val HOME_TAB = -1
    }
}
