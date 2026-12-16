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
 * 先 loadProxyList() 把持久化的旧节点加载进内存，清空原有代理列表与当前代理，
 * 再逐行 addProxy 进 SharedConfig，把第一条设成当前代理并应用到 tgnet。
 *
 * 注意：SharedConfig 的代理列表是懒加载的（addProxy 内部才会 loadProxyList），
 * 必须先主动加载，否则清空的是空列表，旧节点会在第一次 addProxy 时被灌回来。
 *
 * 调的三个接口都是 Telegram 自己的，已从 12.7.3 的 dex 里核实过签名：
 *   SharedConfig$ProxyInfo(String address, int port, String user, String pass, String secret)
 *   SharedConfig.addProxy(ProxyInfo): ProxyInfo
 *   SharedConfig.loadProxyList(): V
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
            forceLoadProxyList(shared)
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

        // 先解析出本次有效节点；一条都无效就保留旧列表，不清空
        val records = mutableListOf<Triple<String, Int, String>>()
        for (ln in lines) {
            val p = ln.split(" ")
            if (p.size < 3) continue
            val port = p[1].toIntOrNull() ?: continue
            val secret = p[2]
            if (!secret.startsWith("ee", true)) continue
            records.add(Triple(p[0], port, secret))
        }
        if (records.isEmpty()) return

        // 覆盖模式：先主动加载旧节点到内存，再清空原有代理列表与当前代理，再写入本次新列表
        forceLoadProxyList(shared)
        try {
            val oldList = XposedHelpers.getStaticObjectField(shared, "proxyList")
            (oldList as? MutableList<*>)?.clear()
        } catch (_: Throwable) {}
        XposedHelpers.setStaticObjectField(shared, "currentProxy", null)

        var first: Any? = null
        var firstServer = ""
        var firstPort = 0
        var firstSecret = ""

        for ((server, port, secret) in records) {
            try {
                val info = XposedHelpers.newInstance(infoCls, server, port, "", "", secret)
                XposedHelpers.callStaticMethod(shared, "addProxy", info)
                if (first == null) {
                    first = info
                    firstServer = server
                    firstPort = port
                    firstSecret = secret
                }
            } catch (t: Throwable) {
                XposedBridge.log("tgaccel: add $server failed $t")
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

    /**
     * 主动触发 SharedConfig 的懒加载，把持久化的旧代理列表读进静态 proxyList。
     * 不先加载就清空，旧节点会在第一次 addProxy 内部的 loadProxyList 时被重新灌回来。
     */
    private fun forceLoadProxyList(shared: Class<*>) {
        try {
            XposedHelpers.callStaticMethod(shared, "loadProxyList")
        } catch (t: Throwable) {
            XposedBridge.log("tgaccel: loadProxyList failed $t")
        }
    }
}