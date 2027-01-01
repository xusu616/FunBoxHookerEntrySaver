package dev.funbox.entry

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.reflect.Modifier
import java.util.concurrent.CopyOnWriteArraySet

internal object FunBoxRuntime {
    fun entryLoader(): ClassLoader? {
        val callbackSets = XposedBridge::class.java.declaredFields.filter {
            Modifier.isStatic(it.modifiers) && it.type == CopyOnWriteArraySet::class.java
        }
        for (field in callbackSets) {
            field.isAccessible = true
            val callbacks = field.get(null) as CopyOnWriteArraySet<*>
            for (callback in callbacks.filterIsInstance<XC_LoadPackage>()) {
                val entryField = callback.javaClass.declaredFields.singleOrNull {
                    it.type == IXposedHookLoadPackage::class.java
                } ?: continue
                entryField.isAccessible = true
                val entry = entryField.get(callback) ?: continue
                if (entry.javaClass.name == "fun.box001.loader.XPEntry") return entry.javaClass.classLoader
            }
        }
        return null
    }

    fun moduleLoader(): ClassLoader? = entryLoader()
        ?.loadClass("fun.box001.shared.Env")
        ?.getField("module_classloader")
        ?.get(null) as? ClassLoader
}
