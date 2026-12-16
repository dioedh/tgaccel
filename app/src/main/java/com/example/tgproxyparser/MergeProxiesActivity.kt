package com.example.tgproxyparser

import android.os.Bundle
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import kotlinx.coroutines.*

class MergeProxiesActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvCount: TextView
    private lateinit var progressBar: LinearProgressIndicator
    private lateinit var btnCancel: MaterialButton

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val TAG = "MergeProxiesActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_merge_proxies)
        applySystemBarPadding()

        initViews()
        startMerging()
    }

    private fun initViews() {
        tvStatus = findViewById(R.id.tvMergeStatus)
        tvCount = findViewById(R.id.tvMergeCount)
        progressBar = findViewById(R.id.mergeProgressBar)
        btnCancel = findViewById(R.id.btnCancelMerge)

        btnCancel.setOnClickListener {
            scope.cancel()
            finish()
        }
    }

    private fun startMerging() {
        scope.launch {
            try {
                updateStatus("正在抓取全部订阅源...", 0, 0)

                val allProxies = ProxyManager.fetchAllSources { sourceIndex, total, count, label ->
                    updateStatus(
                        "正在抓取来源 $sourceIndex/$total：$label",
                        sourceIndex,
                        total,
                        count,
                        "本批"
                    )
                }

                Log.d(TAG, "已加载代理：${allProxies.size}")

                if (allProxies.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        showError("无法从来源加载代理")
                    }
                    return@launch
                }

                updateStatus("正在对节点去重...", 0, allProxies.size)

                val uniqueProxies = ProxyManager.deduplicateProxies(allProxies)

                Log.d(TAG, "唯一代理：${uniqueProxies.size}")

                updateStatus("正在保存节点文件...", 0, uniqueProxies.size)

                val file = ProxyManager.saveProxiesToFile(uniqueProxies)

                withContext(Dispatchers.Main) {
                    if (file != null) {
                        Log.d(TAG, "文件已保存：${file.absolutePath}")
                        showSuccessDialog(uniqueProxies.size, file.absolutePath)
                    } else {
                        showError("保存文件失败")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "下载代理出错", e)
                withContext(Dispatchers.Main) {
                    showError("错误：${e.message}")
                }
            }
        }
    }

    private fun updateStatus(message: String, current: Int = 0, total: Int = 0, working: Int = 0, workingLabel: String = "可用") {
        runOnUiThread {
            tvStatus.text = message
            if (total > 0) {
                val percent = (current * 100) / total
                progressBar.progress = percent
                if (working > 0) {
                    tvCount.text = "已检测：$current / $total | $workingLabel：$working"
                } else {
                    tvCount.text = "已检测：$current / $total"
                }
            } else {
                progressBar.progress = 0
                tvCount.text = ""
            }
        }
    }

    private fun showSuccessDialog(count: Int, filePath: String) {
        val fileName = filePath.substringAfterLast("/")

        MaterialAlertDialogBuilder(this)
            .setTitle("完成")
            .setMessage("""
            已保存 $count 条唯一代理
            
            文件：$fileName
            目录：Downloads
        """.trimIndent())
            .setPositiveButton("关闭") { _, _ ->
                finish()
            }
            .show()
    }


    private fun showError(message: String) {
        runOnUiThread {
            tvStatus.text = message
            tvCount.text = "按“返回”键退出"
            progressBar.visibility = android.view.View.GONE
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}