package com.example.tgproxyparser

import android.content.Intent
import android.graphics.Color
import android.text.TextUtils
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.example.tgproxyparser.updater.UpdateChecker
import com.example.tgproxyparser.updater.GitHubRelease
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import java.io.IOException
import java.net.Socket

class MainActivity : AppCompatActivity() {

    // Существующие кнопки
    private lateinit var btnSupport: MaterialButton
    private lateinit var btnHelp: MaterialButton
    private lateinit var btnTheme: MaterialButton
    private lateinit var btnMergeAll: MaterialButton
    private lateinit var btnCheckFile: MaterialButton
    private lateinit var btnDeepCheck: MaterialButton

    // Кнопки источников

    // Кнопка-спойлер

    private lateinit var cardSubscriptions: com.google.android.material.card.MaterialCardView
    private lateinit var tvSubSummary: TextView

    private lateinit var tvStatus: TextView
    private lateinit var tvVersion: TextView

    private val client = OkHttpClient()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var updateChecker: UpdateChecker

    // Регистрируем файловый пикер
    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            startCheckFileActivity(it)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applySavedTheme()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applySystemBarPadding()

        updateChecker = UpdateChecker(this, client)

        initViews()
        setupClickListeners()
        setupVersion()
        setupSubscriptionsEntry()

        checkForUpdates()
    }

    private fun applySavedTheme() {
        val sharedPref = getSharedPreferences("app_settings", MODE_PRIVATE)
        val themeMode = sharedPref.getInt("theme", 0)

        when (themeMode) {
            0 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
            1 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            2 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        }
    }

    private fun initViews() {
        // Существующие кнопки
        btnSupport = findViewById(R.id.btn_support)
        btnHelp = findViewById(R.id.btnHelp)
        btnTheme = findViewById(R.id.btnTheme)
        btnMergeAll = findViewById(R.id.btnMergeAll)
        btnCheckFile = findViewById(R.id.btnCheckFile)
        btnDeepCheck = findViewById(R.id.btnDeepCheck)

        // Кнопки источников

        // Кнопка-спойлер и контейнер

        tvStatus = findViewById(R.id.statusText)
        tvVersion = findViewById(R.id.tvVersion)

        cardSubscriptions = findViewById(R.id.cardSubscriptions)
        tvSubSummary = findViewById(R.id.tvSubSummary)
    }

    private fun setupVersion() {
        try {
            val versionName = packageManager.getPackageInfo(packageName, 0).versionName
            tvVersion.text = "v$versionName"
        } catch (e: Exception) {
            tvVersion.text = "v1.0"
        }
    }

    private fun setupClickListeners() {
        btnMergeAll.setOnClickListener {
            startMergeProxies()
        }

        btnCheckFile.setOnClickListener {
            openFilePicker()
        }

        btnDeepCheck.setOnClickListener {
            val intent = Intent(this@MainActivity, TdLibCheckActivity::class.java)
            startActivity(intent)
        }

        btnSupport.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/dioedh/tgaccel"))
            startActivity(intent)
        }

        btnHelp.setOnClickListener {
            showHelpDialog()
        }

        btnTheme.setOnClickListener {
            showThemeDialog()
        }
    }

    private fun startMergeProxies() {
        val intent = Intent(this, MergeProxiesActivity::class.java)
        startActivity(intent)
    }

    private fun openFilePicker() {
        filePickerLauncher.launch(arrayOf("text/plain", "text/*"))
    }

    private fun startCheckFileActivity(uri: Uri) {
        val intent = Intent(this, CheckFileActivity::class.java)
        intent.putExtra("file_uri", uri)
        startActivity(intent)
    }

    private fun showThemeDialog() {
        val themes = arrayOf("跟随系统", "浅色", "深色")
        val sharedPref = getSharedPreferences("app_settings", MODE_PRIVATE)
        val currentTheme = sharedPref.getInt("theme", 0)

        MaterialAlertDialogBuilder(this)
            .setTitle("选择主题")
            .setSingleChoiceItems(themes, currentTheme) { _, which ->
                sharedPref.edit().putInt("theme", which).apply()

                when (which) {
                    0 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                    1 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                    2 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                }

                recreate()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showHelpDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle("帮助")
            .setMessage("面向 Telegram 的代理抓取与检测工具\n\n" +
                    "工作原理：\n" +
                    "• 从来源加载代理列表\n" +
                    "• 同时检测最多 50 条代理\n" +
                    "• 只显示可用代理\n\n" +
                    "来源：\n" +
                    "• Kort0881 - 伪装成俄罗斯/欧洲服务的代理\n" +
                    "• SurfboardV2ray、SoliSpirit、VestraNet - 作者自建列表\n" +
                    "• TDLib 检测 - 经 TDLib 做真实 MTProto 检测\n" +
                    "ping 越小，代理越快\n\n" +
                    "合并全部来源 - 一次抓取所有订阅\n" +
                    "从文件检测 - 检测你自己的节点文件\n" +
                    "节点检测 - 用 Telegram 实际连接测试\n\n")
            .setPositiveButton("GitHub") { _, _ ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/dioedh/tgaccel"))
                startActivity(intent)
            }
            .setNeutralButton("关闭", null)
            .setIcon(android.R.drawable.ic_dialog_info)
            .show()
    }

    private fun checkForUpdates() {
        lifecycleScope.launch {
            try {
                val versionName = packageManager.getPackageInfo(packageName, 0).versionName
                val release = updateChecker.checkForUpdate(versionName ?: "1.0")
                release?.let {
                    withContext(Dispatchers.Main) {
                        showUpdateDialog(it)
                    }
                }
            } catch (e: Exception) {
                // Игнорируем ошибки проверки обновлений
            }
        }
    }

    private fun showUpdateDialog(release: GitHubRelease) {
        val versionName = release.tagName.removePrefix("v")

        MaterialAlertDialogBuilder(this)
            .setTitle("可更新到 v$versionName")
            .setMessage(release.changelog.ifEmpty { "有新版本可用" })
            .setPositiveButton("前往版本页") { _, _ ->
                updateChecker.openReleasePage(release.htmlUrl)
            }
            .setNegativeButton("稍后", null)
            .setIcon(android.R.drawable.ic_dialog_info)
            .show()
    }

    // ===== 订阅设置入口（列表已移到独立页面） =====
    private fun setupSubscriptionsEntry() {
        SubStore.apply(this)
        cardSubscriptions.setOnClickListener {
            startActivity(Intent(this, SubscriptionsActivity::class.java))
        }
    }

    private fun updateSubSummary() {
        val custom = SubStore.readList(this, "custom_sources").size
        val hidden = SubStore.readList(this, "hidden_builtin").size
        val total = (ProxyManager.builtinSources().size - hidden).coerceAtLeast(0) + custom
        val enabled = SubStore.prefs(this).getBoolean("sub_import_enabled", false)
        tvSubSummary.text = buildString {
            append("共 ").append(total).append(" 个来源")
            if (custom > 0 && !enabled) append(" · 额外来源已关闭")
        }
    }

    override fun onResume() {
        super.onResume()
        updateSubSummary()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}
