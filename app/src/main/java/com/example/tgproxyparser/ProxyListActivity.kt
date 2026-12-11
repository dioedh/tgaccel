package com.example.tgproxyparser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton

class ProxyListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var toolbar: MaterialToolbar
    private lateinit var fabCopyTop10: ExtendedFloatingActionButton
    private var proxiesList: List<ProxyWithPing> = emptyList()
    private var sourceName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_proxy_list)
        applySystemBarPadding()

        toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        sourceName = intent.getStringExtra("source_name") ?: "代理"
        supportActionBar?.title = sourceName

        // Исправлено: получение списка с поддержкой новых версий Android
        proxiesList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra("proxies_list", ArrayList::class.java) as? List<ProxyWithPing> ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            intent.getSerializableExtra("proxies_list") as? ArrayList<ProxyWithPing> ?: emptyList()
        }

        recyclerView = findViewById(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)

        val adapter = ProxyAdapter(this, proxiesList)
        recyclerView.adapter = adapter

        fabCopyTop10 = findViewById(R.id.fabCopyTop10)
        fabCopyTop10.setOnClickListener {
            injectToTelegram(proxiesList.take(10))
        }

        setupToolbarMenu()

        // Исправлено: использование OnBackPressedCallback вместо onBackPressed()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        })
    }

    private fun setupToolbarMenu() {
        toolbar.inflateMenu(R.menu.proxy_list_menu)
        toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_about -> {
                    showAboutDialog()
                    true
                }
                R.id.action_copy_all -> {
                    injectToTelegram(proxiesList)
                    true
                }
                else -> false
            }
        }
    }

    private fun copyTop10Proxies() {
        val top10 = proxiesList.take(10)
        if (top10.isNotEmpty()) {
            val formattedProxies = formatProxiesWithNumbers(top10)
            val messageWithLinks = formattedProxies
            copyToClipboard(messageWithLinks)
            Toast.makeText(this, "已复制前 ${top10.size} 条代理（含序号和链接）", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "没有可复制的代理", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyAllProxies() {
        if (proxiesList.isNotEmpty()) {
            val formattedProxies = formatProxiesWithNumbers(proxiesList)
            val messageWithLinks = formattedProxies
            copyToClipboard(messageWithLinks)
            Toast.makeText(this, "已复制 ${proxiesList.size} 条代理（含序号和链接）", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "没有可复制的代理", Toast.LENGTH_SHORT).show()
        }
    }

    private fun formatProxiesWithNumbers(proxies: List<ProxyWithPing>): String {
        return proxies.mapIndexed { index, proxy ->
            "${index + 1}. ${proxy.url}"
        }.joinToString("\n")
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Proxies", text)
        clipboard.setPrimaryClip(clip)
    }

    private fun showAboutDialog() {
        val message = """
            电报加速 v${BuildConfig.VERSION_NAME}

            Telegram 代理抓取、测速与一键注入

            GitHub 仓库：
            https://github.com/dioedh/tgaccel
        """.trimIndent()

        MaterialAlertDialogBuilder(this)
            .setTitle("关于")
            .setMessage(message)
            .setPositiveButton("打开仓库") { _, _ ->
                openUrl("https://github.com/dioedh/tgaccel")
            }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun openUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "无法打开链接", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    /** 一键注入：把当前列表里的 ee 节点全部交给 Telegram（走 root 写 + 模块 hook）。 */
    private fun injectToTelegram(list: List<ProxyWithPing> = proxiesList) {
        val lines = list.mapNotNull { Injector.toRecord(it.url) }
        if (lines.isEmpty()) {
            Toast.makeText(this, "没有可导入的 ee 节点", Toast.LENGTH_SHORT).show()
            return
        }
        val r = Injector.push(this, lines)
        if (r.ok > 0) {
            Toast.makeText(this, "已写入 ${r.ok} 个 Telegram，重新打开 Telegram 生效", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "写入失败：${r.log}", Toast.LENGTH_LONG).show()
        }
    }

}