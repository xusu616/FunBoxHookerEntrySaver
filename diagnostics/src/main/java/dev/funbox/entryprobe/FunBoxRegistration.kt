package dev.funbox.entryprobe

import dev.funbox.entry.FunBoxRuntime

internal class FunBoxRegistration(private val log: (String) -> Unit) {
    private var previous: List<String>? = null

    fun report() {
        try {
            val loader = FunBoxRuntime.entryLoader()
            if (loader == null) {
                log("FunBox registrations unavailable: no legacy module callback")
                return
            }
            val bridge = loader.loadClass("fun.box001.shared.hook.XHooker")
            val registrations = bridge.getMethod("getHookedMethodSignatures").invoke(null) as Set<*>
            val relevant = registrations.filterIsInstance<String>().filter {
                it.startsWith("com.tencent.mobileqq.setting.") ||
                    it.startsWith("com.tencent.mobileqq.widget.listitem.") ||
                    it.startsWith("com.tencent.mobileqq.activity.QPublicFragmentActivity.")
            }.sorted()
            if (previous == relevant) return
            previous = relevant
            log("FunBox registrations total=${registrations.size} settings=${relevant.size}")
            for (signature in relevant) log("FunBox registered $signature")
        } catch (error: ReflectiveOperationException) {
            log("FunBox registrations unavailable: ${error.javaClass.simpleName}")
        }
    }

    companion object {
        private const val HOOK_CALLBACK = "fun.box001.shared.hook.XHooker\$HookCallback"
        private const val EXECUTION_OWNER = "fun.box001.shared.diagnostics.ExecutionScope\$Owner"

        fun describe(callback: Any): String {
            val name = "FunBox(${callback.javaClass.name})"
            return try {
                val scoped = readCapture(callback, HOOK_CALLBACK) ?: return name
                val owner = readCapture(scoped, EXECUTION_OWNER)
                val delegate = readCapture(scoped, HOOK_CALLBACK)
                val featureId = owner?.javaClass?.getField("featureId")?.get(owner) as? String
                val implementationId = owner?.javaClass?.getField("implementationId")?.get(owner) as? String
                "$name feature=$featureId implementation=$implementationId delegate=${delegate?.javaClass?.name}"
            } catch (_: ReflectiveOperationException) {
                name
            }
        }

        private fun readCapture(instance: Any, fieldType: String): Any? {
            val field = instance.javaClass.declaredFields.singleOrNull { it.type.name == fieldType } ?: return null
            field.isAccessible = true
            return field.get(instance)
        }
    }
}
