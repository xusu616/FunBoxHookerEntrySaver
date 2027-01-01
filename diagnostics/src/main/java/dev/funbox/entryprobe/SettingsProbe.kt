package dev.funbox.entryprobe

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.TextView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import de.robv.android.xposed.callbacks.XCallback
import dev.funbox.entry.QqHost
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

class SettingsProbe : IXposedHookLoadPackage {
    override fun handleLoadPackage(param: XC_LoadPackage.LoadPackageParam) {
        QqHost.onApplicationAttached(param) { context, build ->
            val settings = when (build) {
                QqHost.BUILD_9_1_25 -> Settings(listOf("MainSettingConfigProvider", "NewSettingConfigProvider"), "c", "h", "k", "i", "p0")
                16410L -> Settings(listOf("b"), "b", "i", "g", "g", "k0")
                else -> null
            }
            if (settings == null) {
                log("skipped unsupported QQ build=$build")
                return@onApplicationAttached
            }
            try {
                install(context.classLoader, settings)
                log("ready probe=${BuildConfig.VERSION_NAME} QQ build=$build")
            } catch (error: ReflectiveOperationException) {
                log("QQ settings structure unavailable: ${error.javaClass.simpleName}")
            } catch (error: LinkageError) {
                log("QQ settings classes unavailable: ${error.javaClass.simpleName}")
            }
        }
    }

    private fun install(loader: ClassLoader, settings: Settings) {
        val providerBase = loader.loadClass("com.tencent.mobileqq.setting.processor.SettingConfigProvider")
        val groupType = loader.loadClass("com.tencent.mobileqq.setting.processor.${settings.groupClass}")
        val simpleItemType = loader.loadClass("com.tencent.mobileqq.setting.processor.${settings.itemClass}")
        val cachedGroups = providerBase.getDeclaredField("b").apply { isAccessible = true }
        val processors = groupType.getDeclaredField("a").apply { isAccessible = true }
        val title = simpleItemType.getDeclaredField(settings.titleField).apply { isAccessible = true }
        val render = providerBase.getDeclaredMethod(settings.renderMethod)
        val listBuilders = settings.providers.map { name ->
            loader.loadClass("com.tencent.mobileqq.setting.main.$name")
                .getDeclaredMethod("f", Context::class.java)
        }
        val fragment = loader.loadClass("com.tencent.mobileqq.setting.main.MainSettingFragment")
            .getDeclaredMethod("onViewCreated", View::class.java, Bundle::class.java)
        val group = loader.loadClass("com.tencent.mobileqq.widget.listitem.Group")
        val groupArray = java.lang.reflect.Array.newInstance(group, 0).javaClass
        val adapter = loader.loadClass("com.tencent.mobileqq.widget.listitem.QUIListItemAdapter")
            .getDeclaredMethod(settings.adapterMethod, groupArray)
        val itemGroups = group.declaredConstructors.filter { constructor ->
            val types = constructor.parameterTypes
            types.size == 3 && types[0] == CharSequence::class.java &&
                types[1] == CharSequence::class.java && types[2].isArray
        }
        val settingsTargets: List<Executable> = listBuilders + listOf(fragment, render, adapter) + itemGroups
        val registration = FunBoxRegistration(::log)
        installGroupTrace(render, itemGroups)
        val setText = TextView::class.java.getDeclaredMethod(
            "setText", CharSequence::class.java, TextView.BufferType::class.java,
        )

        // A nested render retains the actual Vector JNI bridge frame on obfuscated builds.
        XposedBridge.hookMethod(fragment, object : XC_MethodHook() {})
        if (settings.adapterMethod == "k0") {
            SettingsAdapterTrace(loader, group, adapter, ::log, QqHost::isFunBoxTitle).install()
            FunBoxClickTrace(::log).install()
        }

        for (builder in listBuilders) {
            val name = builder.declaringClass.simpleName
            // Xposed runs after-callbacks in reverse priority order.
            XposedBridge.hookMethod(builder, object : XC_MethodHook(XCallback.PRIORITY_LOWEST) {
                override fun afterHookedMethod(param: MethodHookParam) {
                    reportResult("return-first", name, param, processors, title)
                }
            })
            XposedBridge.hookMethod(builder, object : XC_MethodHook(XCallback.PRIORITY_HIGHEST) {
                override fun afterHookedMethod(param: MethodHookParam) {
                    reportResult("return-last", name, param, processors, title)
                }
            })
        }
        XposedBridge.hookMethod(render, object : XC_MethodHook(XCallback.PRIORITY_LOWEST) {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val provider = param.thisObject
                reportGroups("render-input", provider.javaClass.simpleName, cachedGroups.get(provider), processors, title)
                registration.report()
                val snapshot = findSnapshotMethod()
                if (snapshot == null) {
                    log("Vector callback snapshot unavailable")
                } else {
                    for (target in settingsTargets) reportSnapshot(snapshot, target)
                }
            }
        })
        XposedBridge.hookMethod(setText, object : XC_MethodHook() {
            private val seen = ConcurrentHashMap.newKeySet<String>()

            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable()) return
                val label = param.args[0] as? CharSequence ?: return
                if (!QqHost.isFunBoxTitle(label)) return
                val frames = Thread.currentThread().stackTrace
                val stack = frames
                    .dropWhile { !it.className.startsWith("Vector_") && it.methodName != "setText" }
                    .take(24)
                    .joinToString(" <- ") { "${it.className}.${it.methodName}" }
                val view = param.thisObject as TextView
                if (!seen.add("${view.javaClass.name} $stack")) return
                log("title-bind view=${view.javaClass.name} id=0x${view.id.toString(16)} stack=$stack")
                val snapshot = findSnapshotMethod() ?: return
                for (target in settingsTargets) reportSnapshot(snapshot, target)
                val bridgeIndex = frames.indexOfFirst(::isOriginalBridgeFrame)
                if (bridgeIndex <= 0) return
                val boundMethod = frames.take(bridgeIndex).lastOrNull {
                    it.className.startsWith("com.tencent.mobileqq.widget.listitem.")
                } ?: return
                val owner = loader.loadClass(boundMethod.className)
                for (method in owner.declaredMethods.filter { it.name == boundMethod.methodName }) {
                    reportSnapshot(snapshot, method)
                }
            }
        })
    }

    private fun installGroupTrace(render: Method, constructors: List<Constructor<*>>) {
        for (constructor in constructors) {
            XposedBridge.hookMethod(constructor, object : XC_MethodHook(XCallback.PRIORITY_HIGHEST + 1) {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    reportConstructor("before-FunBox", render, param)
                }
            })
            XposedBridge.hookMethod(constructor, object : XC_MethodHook(XCallback.PRIORITY_LOWEST) {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    reportConstructor("after-FunBox", render, param)
                }
            })
        }
    }

    private fun reportConstructor(stage: String, render: Method, param: XC_MethodHook.MethodHookParam) {
        val inSettings = Thread.currentThread().stackTrace.any {
            it.className == render.declaringClass.name && it.methodName == render.name
        }
        if (!inSettings) return
        val items = param.args[2] as Array<*>
        val types = items.joinToString { it?.javaClass?.name ?: "null" }
        val headings = param.args.take(2).map { (it as? CharSequence)?.length }
        log("group-input $stage call=${System.identityHashCode(param)} size=${items.size} headings=$headings configs=[$types]")
    }

    private fun findSnapshotMethod(): Method? {
        val bridgeFrame = Thread.currentThread().stackTrace.firstOrNull(::isOriginalBridgeFrame)
        val candidates = listOfNotNull(bridgeFrame?.className, BuildConfig.VECTOR_HOOK_BRIDGE.takeIf { it.isNotEmpty() }) +
            "org.matrix.vector.nativebridge.HookBridge"
        for (name in candidates.distinct()) {
            try {
                return Class.forName(name, false, XposedBridge::class.java.classLoader)
                    .getDeclaredMethod("callbackSnapshot", Class::class.java, Executable::class.java)
            } catch (_: ReflectiveOperationException) {
                // Vector's native bridge can have a different name in each build.
            }
        }
        return null
    }

    private fun isOriginalBridgeFrame(frame: StackTraceElement): Boolean =
        frame.isNativeMethod && frame.className.endsWith(".HookBridge") && frame.methodName.startsWith("invokeOriginal")

    private fun reportSnapshot(snapshot: Method, target: Executable) {
        val parameters = target.parameterTypes.joinToString(",") { it.typeName }
        val name = if (target is Constructor<*>) "<init>" else target.name
        val label = "${target.declaringClass.name}.$name($parameters)"
        try {
            val callbacks = snapshot.invoke(null, Any::class.java, target) as Array<*>?
            if (callbacks == null) {
                log("hooks $label none")
                return
            }
            val modern = callbacks[0] as Array<*>
            val legacy = callbacks[1] as Array<*>
            log("hooks $label modern=${modern.size} legacy=${legacy.filterNotNull().joinToString { legacyOwner(it) }}")
        } catch (error: ReflectiveOperationException) {
            log("hooks $label unavailable: ${error.javaClass.simpleName}")
        }
    }

    private fun legacyOwner(callback: Any): String {
        val type = callback.javaClass
        if (type.classLoader === SettingsProbe::class.java.classLoader) return "Probe"
        val funBoxEntry = try {
            Class.forName("fun.box001.loader.XPEntry", false, type.classLoader)
        } catch (_: ClassNotFoundException) {
            return type.name
        }
        return if (funBoxEntry.classLoader === type.classLoader) FunBoxRegistration.describe(callback) else type.name
    }

    private fun reportResult(
        stage: String,
        provider: String,
        param: XC_MethodHook.MethodHookParam,
        processors: Field,
        title: Field,
    ) {
        val error = param.throwable
        if (error != null) {
            log("$stage $provider error=${error.javaClass.simpleName}")
            return
        }
        reportGroups(stage, provider, param.result, processors, title)
    }

    private fun reportGroups(stage: String, provider: String, result: Any?, processors: Field, title: Field) {
        val groups = result as? List<*>
        if (groups == null) {
            log("$stage $provider no-list")
            return
        }
        val coveredGroups = groups.filter { processors.declaringClass.isInstance(it) }
        val items = coveredGroups.flatMap { group -> (processors.get(group) as List<*>) }
        val knownItems = items.filter { title.declaringClass.isInstance(it) }
        val hits = knownItems.count { item ->
            QqHost.isFunBoxTitle(title.get(item) as CharSequence)
        }
        val loadStatus = when (val value = System.getProperty("FunBoxLoadStatus")) {
            "INITIALIZING", "LOADING", "LOADED", "FAILED" -> value
            else -> "unset"
        }
        log("$stage $provider list=${System.identityHashCode(groups)} groups=${coveredGroups.size}/${groups.size} " +
            "items=${knownItems.size}/${items.size} funbox=$hits load=$loadStatus")
    }

    private fun log(message: String) {
        XposedBridge.log("[FunBoxEntryProbe] $message")
    }

    private data class Settings(
        val providers: List<String>,
        val groupClass: String,
        val itemClass: String,
        val titleField: String,
        val renderMethod: String,
        val adapterMethod: String,
    )

}
