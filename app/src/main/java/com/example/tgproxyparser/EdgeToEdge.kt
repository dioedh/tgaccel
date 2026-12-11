package com.example.tgproxyparser

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * targetSdk 35+ 默认强制全屏绘制，标题会跑到状态栏底下被挡住。
 * 统一给根容器补上系统栏内边距。
 */
fun Activity.applySystemBarPadding() {
    val content = findViewById<View>(android.R.id.content) ?: return
    ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        view.setPadding(0, bars.top, 0, bars.bottom)
        insets
    }
    ViewCompat.requestApplyInsets(content)
}