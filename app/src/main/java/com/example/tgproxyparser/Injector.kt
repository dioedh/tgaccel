package com.example.tgproxyparser

import android.content.Context
import android.util.Log
import java.io.File

/**
 * 一键注入：把节点写进 Telegram 自己的数据目录，由 LSP 模块在 Telegram 启动时读走并落地。
 * 只用 root 投递文件，真正的 addProxy / setProxySettings 由 Hook.kt 在 Telegram 进程里完成。
 */
object Injector {

    private val PKGS = arrayOf("org.telegram.messenger.web", "org.telegram.messenger")
    private val SU_CANDIDATES = arrayOf("/product/bin/su", "/system/bin/su", "/system/xbin/su", "/sbin/su", "su")

    /** 结果：写入成功的包数 + su 原始输出（排错用）。 */
    data class Result(val ok: Int, val log: String)

    fun push(ctx: Context, lines: List<String>): Result {
        if (lines.isEmpty()) return Result(0, "empty")
        val tmp = File(ctx.cacheDir, "tginject.txt")
        tmp.writeText(lines.joinToString("\n"))
        tmp.setReadable(true, false)

        var ok = 0
        val logs = StringBuilder()
        for (pkg in PKGS) {
            val dir = "/data/user/0/$pkg/files"
            val sh = File(ctx.filesDir, "inj_$pkg.sh")
            sh.writeText(
                "#!/system/bin/sh\n" +
                "D=$dir\n" +
                "[ -d \$D ] || exit 11\n" +
                "cp ${tmp.absolutePath} \$D/tginject.txt || exit 12\n" +
                "chmod 600 \$D/tginject.txt || exit 13\n" +
                "chown \$(stat -c %u:%g \$D) \$D/tginject.txt || exit 14\n" +
                "am force-stop $pkg || exit 15\n" +
                "echo JOK\n")
            sh.setReadable(true, false)
            val out = runScript(sh.absolutePath)
            logs.append(pkg).append(':').append(out.take(120)).append('\n')
            if (out.contains("JOK")) ok++
            sh.delete()
        }
        tmp.delete()
        return Result(ok, logs.toString())
    }

    /** 把 tg://proxy?... 归一成「server port secret」。 */
    fun toRecord(url: String): String? {
        val s = url.substringAfter("?", url)
        var server = ""
        var port = ""
        var secret = ""
        for (kv in s.split("&")) {
            val i = kv.indexOf('=')
            if (i <= 0) continue
            val k = kv.substring(0, i)
            val v = kv.substring(i + 1).substringBefore('#')
            when (k) {
                "server" -> server = v
                "port" -> port = v
                "secret" -> secret = v
            }
        }
        if (server.isEmpty() || port.isEmpty() || secret.isEmpty()) return null
        if (!secret.startsWith("ee", true)) return null
        return "$server $port $secret"
    }

    /** 以 root 执行脚本。
     * 两个坑：① su 会吞掉 -c 里的引号，必须走脚本文件；
     * ② App 的 mount namespace 看不到别的应用目录，必须 -M 用全局命名空间。
     */
    private fun runScript(path: String): String {
        val variants = listOf(
            arrayOf("/product/bin/su", "-M", "-c", "sh $path"),
            arrayOf("su", "-M", "-c", "sh $path"),
            arrayOf("/product/bin/su", "-c", "sh $path"),
            arrayOf("su", "-c", "sh $path")
        )
        val tried = StringBuilder()
        for (v in variants) {
            try {
                val p = ProcessBuilder(*v).redirectErrorStream(true).start()
                val out = p.inputStream.bufferedReader().readText().trim()
                val rc = p.waitFor()
                val tag = v.drop(1).joinToString(" ")
                tried.append('[').append(tag).append("]rc").append(rc).append('=').append(out.take(30)).append(' ')
                if (out.contains("JOK")) return out
            } catch (t: Throwable) {
                tried.append('[').append(v.drop(1).joinToString(" ")).append("]EX").append(t.javaClass.simpleName).append(' ')
            }
        }
        return tried.toString()
    }
}