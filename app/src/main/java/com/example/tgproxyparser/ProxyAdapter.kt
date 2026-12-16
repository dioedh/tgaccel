package com.example.tgproxyparser

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.SparseBooleanArray
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox

class ProxyAdapter(
    private val context: Context,
    private val proxies: List<ProxyWithPing>,
    private val onSelectionChanged: () -> Unit
) : RecyclerView.Adapter<ProxyAdapter.ProxyViewHolder>() {

    private val selected = SparseBooleanArray()

    fun selectedCount(): Int {
        var n = 0
        for (i in 0 until selected.size()) {
            if (selected.valueAt(i)) n++
        }
        return n
    }

    fun selectedProxies(): List<ProxyWithPing> =
        proxies.filterIndexed { index, _ -> selected.get(index, false) }

    fun isAllSelected(): Boolean = proxies.isNotEmpty() && selectedCount() == proxies.size

    fun selectAll(checked: Boolean) {
        selected.clear()
        if (checked) {
            for (index in proxies.indices) selected.put(index, true)
        }
        notifyDataSetChanged()
        onSelectionChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProxyViewHolder {
        val view = LayoutInflater.from(context).inflate(R.layout.item_proxy, parent, false)
        return ProxyViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProxyViewHolder, position: Int) {
        holder.bind(position, proxies[position])
    }

    override fun getItemCount(): Int = proxies.size

    inner class ProxyViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val checkBox: MaterialCheckBox = itemView.findViewById(R.id.checkProxy)
        private val tvHost: TextView = itemView.findViewById(R.id.tvHost)
        private val tvPing: TextView = itemView.findViewById(R.id.tvPing)
        private val btnCopy: MaterialButton = itemView.findViewById(R.id.btnCopy)
        private val btnConnect: MaterialButton = itemView.findViewById(R.id.btnConnect)

        fun bind(position: Int, proxy: ProxyWithPing) {
            val proxyInfo = parseProxyUrl(proxy.url)

            if (proxyInfo != null) {
                tvHost.text = "${proxyInfo.server}:${proxyInfo.port}"
                tvPing.text = "${proxy.pingMs} ms"

                when {
                    proxy.pingMs < 100 -> tvPing.setTextColor(ContextCompat.getColor(context, android.R.color.holo_green_dark))
                    proxy.pingMs < 300 -> tvPing.setTextColor(ContextCompat.getColor(context, android.R.color.holo_orange_dark))
                    else -> tvPing.setTextColor(ContextCompat.getColor(context, android.R.color.holo_red_dark))
                }

                checkBox.setOnCheckedChangeListener(null)
                checkBox.isChecked = selected.get(position, false)
                checkBox.setOnCheckedChangeListener { _, checked ->
                    selected.put(position, checked)
                    onSelectionChanged()
                }

                itemView.setOnClickListener {
                    val pos = bindingAdapterPosition
                    if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
                    val now = !selected.get(pos, false)
                    selected.put(pos, now)
                    checkBox.setOnCheckedChangeListener(null)
                    checkBox.isChecked = now
                    checkBox.setOnCheckedChangeListener { _, c ->
                        selected.put(pos, c)
                        onSelectionChanged()
                    }
                    onSelectionChanged()
                }

                btnCopy.setOnClickListener {
                    connectToTelegram(proxy.url)
                }

                btnConnect.setOnClickListener {
                    copyToClipboard(proxy.url)
                }
            }
        }

        private fun parseProxyUrl(url: String): ProxyInfo? {
            return try {
                val cleanUrl = when {
                    url.startsWith("tg://proxy?") -> url.substring("tg://proxy?".length)
                    url.startsWith("tg://socks?") -> url.substring("tg://socks?".length)
                    else -> return null
                }

                val params = cleanUrl.split("&")
                var server = ""
                var port = ""

                for (param in params) {
                    val parts = param.split("=", limit = 2)
                    if (parts.size == 2) {
                        when (parts[0]) {
                            "server" -> server = parts[1]
                            "port" -> port = parts[1]
                        }
                    }
                }

                if (server.isNotEmpty() && port.isNotEmpty()) {
                    ProxyInfo(server, port)
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            }
        }

        private fun copyToClipboard(text: String) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Proxy", text)
            clipboard.setPrimaryClip(clip)
            Toast.makeText(context, "代理已复制", Toast.LENGTH_SHORT).show()
        }

        /** 单条注入：写文件 → LSP 模块在 Telegram 启动时落地，不再靠 tg:// 意图。 */
        private fun connectToTelegram(proxyUrl: String) {
            val rec = Injector.toRecord(proxyUrl)
            if (rec == null) {
                Toast.makeText(context, "该节点不是有效的 ee 代理", Toast.LENGTH_SHORT).show()
                return
            }
            val r = Injector.push(context, listOf(rec))
            if (r.ok > 0) {
                Toast.makeText(context, "已导入，重新打开 Telegram 生效", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "写入失败：${r.log}", Toast.LENGTH_LONG).show()
            }
        }
    }
}
