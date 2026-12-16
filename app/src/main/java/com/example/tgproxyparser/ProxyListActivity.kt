package com.example.tgproxyparser

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton

class ProxyListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var toolbar: MaterialToolbar
    private lateinit var checkSelectAll: MaterialCheckBox
    private lateinit var tvSelectedCount: TextView
    private lateinit var fabImportSelected: ExtendedFloatingActionButton

    private lateinit var adapter: ProxyAdapter
    private var proxiesList: List<ProxyWithPing> = emptyList()
    private var sourceName: String = ""

    // 程序回写全选框状态时，不把它当成用户操作再次触发全选
    private var isRefreshingSelection = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_proxy_list)
        applySystemBarPadding()

        toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        sourceName = intent.getStringExtra("source_name") ?: "代理"
        supportActionBar?.title = sourceName

        // Получение списка с поддержкой новых версий Android
        proxiesList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra("proxies_list", ArrayList::class.java) as? List<ProxyWithPing> ?: emptyList()
        } else {
            @Suppress("DEPRECATION")
            intent.getSerializableExtra("proxies_list") as? ArrayList<ProxyWithPing> ?: emptyList()
        }

        recyclerView = findViewById(R.id.recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(this)

        adapter = ProxyAdapter(this, proxiesList) { refreshSelectionUi() }
        recyclerView.adapter = adapter

        checkSelectAll = findViewById(R.id.checkSelectAll)
        tvSelectedCount = findViewById(R.id.tvSelectedCount)
        fabImportSelected = findViewById(R.id.fabImportSelected)

        checkSelectAll.setOnCheckedChangeListener { _, checked ->
            if (isRefreshingSelection) return@setOnCheckedChangeListener
            adapter.selectAll(checked)
        }

        fabImportSelected.setOnClickListener {
            val picked = adapter.selectedProxies()
            if (picked.isEmpty()) {
                Toast.makeText(this, "先勾选要导入的节点", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            injectToTelegram(picked)
        }

        refreshSelectionUi()
        setupToolbarMenu()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        })
    }

    private fun refreshSelectionUi() {
        val count = adapter.selectedCount()
        val total = proxiesList.size
        tvSelectedCount.text = "已选 $count/$total"
        fabImportSelected.text = if (count > 0) "导入已选（$count）" else "导入已选"

        isRefreshingSelection = true
        checkSelectAll.isChecked = adapter.isAllSelected()
        isRefreshingSelection = false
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

    /** 一键注入：把选中的 ee 节点交给 Telegram（走 root 写 + 模块 hook）。 */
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
