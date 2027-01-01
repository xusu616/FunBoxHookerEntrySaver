package dev.funbox.entrycompat

import android.view.View
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XCallback
import dev.funbox.entry.QqHost
import java.lang.reflect.Array as ReflectArray

internal class QqSettingsList(loader: ClassLoader) {
    private val group = loader.loadClass("$WIDGET.Group")
    private val row = loader.loadClass("$WIDGET.b")
    private val singleLine = loader.loadClass("$WIDGET.u")
    private val groupArray = ReflectArray.newInstance(group, 0).javaClass
    private val rowArray = ReflectArray.newInstance(row, 0).javaClass
    private val submit = loader.loadClass("$WIDGET.QUIListItemAdapter").getMethod("p0", groupArray)
    private val rowsOf = group.getMethod("a")
    private val titleOf = singleLine.getMethod("B")
    private val groupOf = group.getConstructor(rowArray)
    private val rowOf = singleLine.getConstructor(
        loader.loadClass("$WIDGET.u\$b"), loader.loadClass("$WIDGET.u\$c"),
    )
    private val leftOf = loader.loadClass("$WIDGET.u\$b\$d").getConstructor(CharSequence::class.java)
    private val rightOf = loader.loadClass("$WIDGET.u\$c\$f").getConstructor(
        CharSequence::class.java, Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType,
    )
    private val setClick = row.getMethod("x", View.OnClickListener::class.java)

    fun install(findClick: () -> View.OnClickListener?) {
        XposedBridge.hookMethod(submit, object : XC_MethodHook(XCallback.PRIORITY_LOWEST) {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (!inMainSettings()) return

                val groups = param.args[0] as Array<*>
                try {
                    if (groups.isEmpty() || groups.any(::containsFunBox)) return
                    val onClick = findClick() ?: return
                    val compatGroup = createGroup(onClick)
                    val result = ReflectArray.newInstance(group, groups.size + 1)
                    ReflectArray.set(result, 0, compatGroup)
                    System.arraycopy(groups, 0, result, 1, groups.size)
                    param.args[0] = result
                    log("submitted one FunBox row for QQ settings")
                } catch (error: ReflectiveOperationException) {
                    log("QQ settings row unavailable", error)
                }
            }
        })
    }

    private fun containsFunBox(group: Any?): Boolean {
        val rows = rowsOf.invoke(group) as List<*>
        return rows.any { row ->
            singleLine.isInstance(row) && QqHost.isFunBoxTitle(titleOf.invoke(row) as CharSequence)
        }
    }

    private fun createGroup(onClick: View.OnClickListener): Any {
        val left = leftOf.newInstance(QqHost.FUNBOX_LABEL)
        val right = rightOf.newInstance("", true, false)
        val entry = rowOf.newInstance(left, right)
        setClick.invoke(entry, onClick)
        val rows = ReflectArray.newInstance(row, 1)
        ReflectArray.set(rows, 0, entry)
        return groupOf.newInstance(rows)
    }

    private fun inMainSettings(): Boolean = Thread.currentThread().stackTrace.any {
        it.className == MAIN_SETTINGS || it.className.startsWith("$MAIN_SETTINGS\$")
    }

    private companion object {
        const val WIDGET = "com.tencent.mobileqq.widget.listitem"
        const val MAIN_SETTINGS = "com.tencent.mobileqq.setting.main.MainSettingFragment"
    }
}
