# FunBox 设置入口诊断

诊断模块只在 Android QQ 9.1.25（8368）和 9.3.70（16410）的主进程中运行。它记录实际使用的设置 Provider、同一列表在回调前后和渲染前的分组数量，以及可识别的 FunBox 标题数量。诊断不修改 QQ 方法的参数、返回值或配置。

使用 JDK 17 和 Android SDK 35 构建。

```powershell
.\gradlew.bat assembleDebug lintDebug
```

在 Vector 中将诊断模块的作用域设为 QQ，重启 QQ 并打开设置。在模块日志中查找 `[FunBoxEntryProbe]`。

`return-first` 和 `return-last` 对应传统 Xposed 后置回调的两个观测点。`render-input` 对应 QQ 将缓存的分组转换成界面前的阶段。`items=9/17` 表示 17 个设置项中有 9 个使用诊断能识别标题的类，`funbox` 只统计这些可读标题。

`title-bind` 只记录包含 FunBox 或趣味盒的标题绑定调用栈。它可以帮助定位列表之外的入口，也能比较列表生成和标题实际显示时的回调快照。

`FunBox registered` 读取 FunBox 自己保存的 Hook 注册清单。QQ 9.3.70 的 `adapter-input` 检查送入原生设置适配器的分组，`adapter-item` 记录适配器返回 FunBox 单项时的位置。

`hooks ...Group.<init>(...)` 记录当前 QQ 实际提供的分组构造器和对应回调。签名包含完整的数组元素类型，便于对比不同 QQ 版本。

`group-input before-FunBox` 和 `group-input after-FunBox` 是已核实优先级为 10000 的 FunBox 前置回调两侧的只读观测。相同的 `call` 对应同一次构造。日志记录数组长度、类名和分组标题长度。

诊断也会尝试通过 Vector 记录已注册的回调快照。如果自动识别失败，可将实际运行日志里的类名作为 Gradle 参数 `-PvectorHookBridge=<完整类名>`。回调快照依赖 Vector 的内部接口。
