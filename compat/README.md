# FunBox 设置入口兼容

在 QQ 9.1.25（8368）的主设置页补充一条原生的 `FunBox🍀` 设置项。模块包名为 `dev.funbox.entrycompat`，在 Vector 中只需启用 QQ 的作用域。FunBox v2636 本体需要同时启用。

设置列表提交给适配器前，会扫描原生条目。已有 FunBox 时沿用原列表，缺少时用新数组增加一组。点击调用在 QQ 9.3.70 平板上实测的 `CtQ.BBB(Context, int)`，沿用原入口的首页参数。

在仓库根目录执行以下命令。兼容模块与诊断模块各自生成 APK，共用 Gradle Wrapper、QQ 主进程定位和 FunBox 类加载器查找。

```powershell
.\diagnostics\gradlew.bat -p diagnostics :compat:assembleDebug :compat:lintDebug
```

APK 位于 `compat/build/outputs/apk/debug/`。
