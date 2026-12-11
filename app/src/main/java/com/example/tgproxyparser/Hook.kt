package com.example.tgproxyparser

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.io.File

/**
 * LSP 模块入口：只在 Telegram 进程里干活。
 *
 * Telegram 启动时读 /data/user/0/<tg 包名>/files/tginject.txt，
 * 逐行 addProxy 进 SharedConfig，再把第一条设成当前代理并应用到 tgnet。
 *
 * 调的三个接口都是 Telegram 自己的，已从 12.7.3 的 dex 里核实过签名：
 *   SharedConfig$ProxyInfo(String address, int port, String user, String pass, String secret)
 *   SharedConfig.addProxy(ProxyInfo): ProxyInfo
 *   ConnectionsManager.setProxySettings(boolean, String address, int port, String user, String pass, String secret)
 */
class Hook : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpp: XC_LoadPackage.LoadPackageParam) {
        val pkg = lpp.packageName ?: return
        if (pkg != "org.telegram.messenger" && pkg != "org.telegram.messenger.web") return
        try {
            XposedHelpers.findAndHookMethod(
                "org.telegram.messenger.ApplicationLoader",
                lpp.classLoader,
                "onCreate",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            applyPending(lpp, pkg)
                        } catch (t: Throwable) {
                            XposedBridge.log("tgaccel: apply failed $t")
                        }
                    }
                })
            XposedBridge.log("tgaccel: hooked $pkg")
        } catch (t: Throwable) {
            XposedBridge.log("tgaccel: hook failed $t")
        }
    }

    private fun applyPending(lpp: XC_LoadPackage.LoadPackageParam, pkg: String) {
        val f = File("/data/user/0/$pkg/files/tginject.txt")
        if (!f.exists()) return
        val lines = f.readLines().map { it.trim() }.filter { it.isNotEmpty() }
        f.delete()
        if (lines.isEmpty()) return

        val cl = lpp.classLoader
        val shared = XposedHelpers.findClass("org.telegram.messenger.SharedConfig", cl)

        // 清理指令：只写一行 off，就关闭当前代理并清空列表（用于收尾）
        if (lines.size == 1 && lines[0].equals("off", true)) {
            val conn0 = XposedHelpers.findClass("org.telegram.tgnet.ConnectionsManager", cl)
            try {
                val list = XposedHelpers.getStaticObjectField(shared, "proxyList")
                (list as? MutableList<*>)?.clear()
            } catch (_: Throwable) {}
            XposedHelpers.setStaticObjectField(shared, "currentProxy", null)
            try { XposedHelpers.callStaticMethod(shared, "saveProxyList") } catch (_: Throwable) {}
            try { XposedHelpers.callStaticMethod(conn0, "setProxySettings", false, "", 0, "", "", "") } catch (_: Throwable) {}
            XposedBridge.log("tgaccel: proxy cleared")
            return
        }
        val infoCls = XposedHelpers.findClass("org.telegram.messenger.SharedConfig\$ProxyInfo", cl)
        val conn = XposedHelpers.findClass("org.telegram.tgnet.ConnectionsManager", cl)

        var first: Any? = null
        var firstServer = ""
        var firstPort = 0
        var firstSecret = ""

        for (ln in lines) {
            val p = ln.split(" ")
            if (p.size < 3) continue
            val port = p[1].toIntOrNull() ?: continue
            val secret = p[2]
            if (!secret.startsWith("ee", true)) continue
            try {
                val info = XposedHelpers.newInstance(infoCls, p[0], port, "", "", secret)
                XposedHelpers.callStaticMethod(shared, "addProxy", info)
                if (first == null) {
                    first = info
                    firstServer = p[0]
                    firstPort = port
                    firstSecret = secret
                }
            } catch (t: Throwable) {
                XposedBridge.log("tgaccel: add ${p[0]} failed $t")
            }
        }
        if (first == null) return

        XposedHelpers.setStaticObjectField(shared, "currentProxy", first)
        try {
            XposedHelpers.callStaticMethod(shared, "saveProxyList")
        } catch (t: Throwable) {
            XposedBridge.log("tgaccel: save failed $t")
        }
        try {
            XposedHelpers.callStaticMethod(
                conn, "setProxySettings", true, firstServer, firstPort, "", "", firstSecret)
        } catch (t: Throwable) {
            XposedBridge.log("tgaccel: apply failed $t")
        }
        XposedBridge.log("tgaccel: injected $pkg")
    }
}