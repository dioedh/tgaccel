package com.example.tgproxyparser

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.TextUtils
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch

/** 订阅配置全部走 app_settings，首页和订阅页共用 */
object SubStore {

    private const val PREF = "app_settings"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun readList(ctx: Context, key: String): List<String> =
        (prefs(ctx).getString(key, "") ?: "")
            .split("\n").map { it.trim() }.filter { it.isNotEmpty() }

    fun saveList(ctx: Context, key: String, values: List<String>) {
        prefs(ctx).edit().putString(key, values.distinct().joinToString("\n")).apply()
    }

    /** 自定义源中剔除已进入内置清单的条目，避免老设备旧偏好重复拉取、重复计数 */
    fun activeCustom(ctx: Context): List<String> =
        readList(ctx, "custom_sources").filter { it !in ProxyManager.builtinSources() }

    fun toggle(ctx: Context, key: String, value: String, present: Boolean) {
        val list = readList(ctx, key).toMutableList()
        if (present) {
            if (!list.contains(value)) list.add(value)
        } else {
            list.remove(value)
        }
        saveList(ctx, key, list)
    }

    /** 把开关/删除状态同步给取源模块 */
    fun apply(ctx: Context) {
        val enabled = prefs(ctx).getBoolean("sub_import_enabled", false)
        ProxyManager.disabledBuiltin =
            (readList(ctx, "off_builtin") + readList(ctx, "hidden_builtin")).toSet()
        ProxyManager.extraSources = if (enabled) {
            val offCustom = readList(ctx, "off_custom").toSet()
            activeCustom(ctx).filter { it !in offCustom }
        } else {
            emptyList()
        }
    }
}

class SubscriptionsActivity : AppCompatActivity() {

    private lateinit var switchImportSub: SwitchCompat
    private lateinit var tvHint: TextView
    private lateinit var llSources: LinearLayout
    private lateinit var etSubUrl: EditText
    private lateinit var btnAddSub: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_subscriptions)
        applySystemBarPadding()

        switchImportSub = findViewById(R.id.switchImportSub)
        tvHint = findViewById(R.id.tvSubHint)
        llSources = findViewById(R.id.llSources)
        etSubUrl = findViewById(R.id.etSubUrl)
        btnAddSub = findViewById(R.id.btnAddSub)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        switchImportSub.isChecked = SubStore.prefs(this).getBoolean("sub_import_enabled", false)
        switchImportSub.setOnCheckedChangeListener { _, checked ->
            SubStore.prefs(this).edit().putBoolean("sub_import_enabled", checked).apply()
            SubStore.apply(this)
            render()
        }

        btnAddSub.setOnClickListener { addSource() }

        SubStore.apply(this)
        render()
    }

    private fun addSource() {
        val url = etSubUrl.text.toString().trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, "请输入 http/https 开头的订阅链接", Toast.LENGTH_SHORT).show()
            return
        }
        if (ProxyManager.builtinSources().contains(url) ||
            SubStore.readList(this, "custom_sources").contains(url)
        ) {
            Toast.makeText(this, "该订阅已存在", Toast.LENGTH_SHORT).show()
            return
        }
        SubStore.saveList(this, "custom_sources", SubStore.readList(this, "custom_sources") + url)
        etSubUrl.setText("")
        SubStore.apply(this)
        render()
    }

    private fun render() {
        llSources.removeAllViews()
        val cOn = MaterialColors.getColor(llSources, com.google.android.material.R.attr.colorOnSurface)
        val cVar = MaterialColors.getColor(llSources, com.google.android.material.R.attr.colorOnSurfaceVariant)

        val hidden = SubStore.readList(this, "hidden_builtin").toSet()
        val offBuiltin = SubStore.readList(this, "off_builtin").toSet()
        val offCustom = SubStore.readList(this, "off_custom").toSet()

        var builtinShown = 0
        ProxyManager.builtinSources().forEachIndexed { index, url ->
            if (url in hidden) return@forEachIndexed
            builtinShown++
            addRow(title = sourceTitle(url, index), url = url, custom = false,
                enabled = url !in offBuiltin, cOn = cOn, cVar = cVar)
        }

        SubStore.activeCustom(this).forEach { url ->
            addRow(title = customTitle(url), url = url, custom = true,
                enabled = url !in offCustom, cOn = cOn, cVar = cVar)
        }

        if (hidden.isNotEmpty()) {
            llSources.addView(TextView(this).apply {
                text = "恢复已删除的来源（" + hidden.size + "）"
                textSize = 12f
                setTextColor(cVar)
                setPadding(0, dp(12), 0, 0)
                setOnClickListener {
                    SubStore.saveList(this@SubscriptionsActivity, "hidden_builtin", emptyList())
                    SubStore.apply(this@SubscriptionsActivity)
                    render()
                }
            })
        }

        val shown = builtinShown + SubStore.activeCustom(this).size
        tvHint.text = "共 " + shown + " 个来源 · 检测时按开关合并拉取"
    }

    private fun addRow(title: String, url: String, custom: Boolean, enabled: Boolean, cOn: Int, cVar: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(9))
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(this).apply {
            text = title
            textSize = 14f
            setTextColor(if (enabled) cOn else cVar)
        })
        col.addView(TextView(this).apply {
            text = url
            textSize = 10f
            setTextColor(cVar)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
        })
        row.addView(col)

        val stat = ProxyManager.lastStats[url]
        val statusText: String
        val statusColor: Int
        when {
            !enabled -> { statusText = "已关闭"; statusColor = Color.parseColor("#9097A1") }
            stat == null -> { statusText = "未拉取"; statusColor = Color.parseColor("#9097A1") }
            stat < 0 -> { statusText = "失败"; statusColor = Color.parseColor("#D2544C") }
            else -> { statusText = stat.toString() + " 条"; statusColor = Color.parseColor("#3E8E5A") }
        }
        row.addView(TextView(this).apply {
            text = statusText
            textSize = 11f
            setTextColor(statusColor)
            setPadding(dp(6), 0, dp(8), 0)
        })

        row.addView(MaterialSwitch(this).apply {
            isChecked = enabled
            setOnCheckedChangeListener { _, checked ->
                if (custom) SubStore.toggle(this@SubscriptionsActivity, "off_custom", url, !checked)
                else SubStore.toggle(this@SubscriptionsActivity, "off_builtin", url, !checked)
                SubStore.apply(this@SubscriptionsActivity)
                render()
            }
        })

        row.addView(TextView(this).apply {
            text = "删除"
            textSize = 12f
            setTextColor(cVar)
            setPadding(dp(14), dp(10), dp(2), dp(10))
            setOnClickListener {
                if (custom) {
                    SubStore.saveList(
                        this@SubscriptionsActivity, "custom_sources",
                        SubStore.readList(this@SubscriptionsActivity, "custom_sources").filter { it != url }
                    )
                    SubStore.toggle(this@SubscriptionsActivity, "off_custom", url, false)
                } else {
                    SubStore.toggle(this@SubscriptionsActivity, "hidden_builtin", url, true)
                }
                SubStore.apply(this@SubscriptionsActivity)
                render()
            }
        })

        llSources.addView(row)
        llSources.addView(View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1)
            setBackgroundColor(Color.parseColor("#1A808080"))
        })
    }

    private fun customTitle(url: String): String {
        val rest = url.substringAfter("raw.githubusercontent.com/", "")
        if (rest.isEmpty()) return url.substringAfter("://").take(26)
        val parts = rest.split("/").filter { it.isNotEmpty() }
        if (parts.size < 2) return rest
        return parts[0] + " · " + parts.drop(1).joinToString("/")
    }

    private fun sourceTitle(url: String, index: Int): String = when {
        url.contains("proxy_ru") -> "Kort0881 · 俄罗斯"
        url.contains("proxy_eu") -> "Kort0881 · 欧洲"
        url.contains("proxy_asia") -> "Kort0881 · 亚洲"
        url.contains("proxy_us") -> "Kort0881 · 美国"
        url.contains("proxy_all_mtproto") -> "Kort0881 · 全量"
        url.contains("proxy_all_verified") -> "Kort0881 · 已验证"
        url.contains("Surfboardv2ray", true) -> "SurfboardV2ray"
        url.contains("SoliSpirit", true) -> "SoliSpirit"
        url.contains("VestraNet", true) -> "VestraNet"
        url.contains("0xRadikal", true) -> "0xRadikal"
        url.contains("10ium", true) -> "10ium"
        else -> "订阅源 " + (index + 1)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}