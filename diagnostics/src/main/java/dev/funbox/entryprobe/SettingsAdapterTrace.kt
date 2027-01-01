package dev.funbox.entryprobe

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XCallback
import java.lang.ref.WeakReference
import java.lang.reflect.Method

internal class SettingsAdapterTrace(
    loader: ClassLoader,
    group: Class<*>,
    private val submit: Method,
    private val log: (String) -> Unit,
    private val isFunBoxTitle: (CharSequence) -> Boolean,
) {
    private val groupItems = group.getDeclaredField("c").apply { isAccessible = true }
    private val leftConfig = loader.loadClass("com.tencent.mobileqq.widget.listitem.x")
        .getDeclaredField("k").apply { isAccessible = true }
    private val title = loader.loadClass("com.tencent.mobileqq.widget.listitem.x\$b\$d")
        .getDeclaredField("a").apply { isAccessible = true }
    private val itemAt = submit.declaringClass.getDeclaredMethod("b0", Int::class.javaPrimitiveType)
    private var adapter = WeakReference<Any>(null)
    private var previousConfig: WeakReference<Any> = WeakReference(null)

    fun install() {
        XposedBridge.hookMethod(submit, object : XC_MethodHook(XCallback.PRIORITY_LOWEST) {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val settingsPage = Thread.currentThread().stackTrace.any {
                    it.className.startsWith("com.tencent.mobileqq.setting.main.MainSettingFragment")
                }
                if (!settingsPage) return
                adapter = WeakReference(param.thisObject)
                val groups = param.args[0] as Array<*>
                val items = groups.flatMap { groupItems.get(it) as List<*> }
                val matches = items.withIndex().filter { hasTitle(it.value) }.map { it.index }
                log("adapter-input groups=${groups.size} configs=${items.size} funboxPositions=$matches")
            }
        })
        XposedBridge.hookMethod(itemAt, object : XC_MethodHook(XCallback.PRIORITY_HIGHEST) {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.thisObject !== adapter.get() || param.hasThrowable()) return
                val config = param.result ?: return
                if (config === previousConfig.get() || !hasTitle(config)) return
                previousConfig = WeakReference(config)
                log("adapter-item position=${param.args[0]} config=${config.javaClass.name}")
            }
        })
    }

    private fun hasTitle(config: Any?): Boolean {
        if (!leftConfig.declaringClass.isInstance(config)) return false
        val left = leftConfig.get(config)
        return title.declaringClass.isInstance(left) && isFunBoxTitle(title.get(left) as CharSequence)
    }
}
