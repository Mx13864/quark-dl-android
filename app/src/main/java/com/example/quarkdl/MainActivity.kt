package com.example.quarkdl

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.documentfile.provider.DocumentFile
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {

    private val ui = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(4)
    private lateinit var prefs: SharedPreferences

    private lateinit var urlEdit: EditText
    private lateinit var pwdEdit: EditText
    private lateinit var qrImage: ImageView
    private lateinit var statusText: TextView
    private lateinit var filesBox: LinearLayout
    private lateinit var scrollRoot: ScrollView
    private lateinit var keepSaved: CheckBox
    private var openQrUrl = ""

    private var driveFid = "0"
    private var drivePath = ""
    private val driveStack = ArrayDeque<Pair<String, String>>()
    private var working = false

    private var savePdirFid = "0"
    private var savePdirPath = ""
    private var pickSaveMode = false

    private class ListRow(
        val title: String,
        val meta: String = "",
        val icon: String = "",
        val fid: String? = null,
        val name: String? = null,
        val size: Long = 0,
        val isDir: Boolean = false,
        val onTap: (() -> Unit)? = null
    )

    private var currentRows: List<ListRow> = emptyList()
    private val selectedFids = mutableSetOf<String>()
    private var selectionMode = false
    private var listSource = ""
    private lateinit var selectionBar: LinearLayout
    private lateinit var selectionInfo: TextView
    private lateinit var pickBar: LinearLayout
    private lateinit var pickInfo: TextView

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val loginClient = OkHttpClient.Builder()
        .cookieJar(AcceptAllJar())
        .followRedirects(true)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("quarkdl", MODE_PRIVATE)
        savePdirFid = prefs.getString("save_fid", "0") ?: "0"
        savePdirPath = prefs.getString("save_path", "") ?: ""
        buildUi()
        checkSavedSession()
    }

    // ---------- 基础样式 ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun card(parent: LinearLayout): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable()
        bg.cornerRadius = dp(12).toFloat()
        bg.setColor(Color.WHITE)
        bg.setStroke(dp(1), Color.parseColor("#E5E6EB"))
        c.background = bg
        c.setPadding(dp(14), dp(12), dp(14), dp(12))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(10)
        c.layoutParams = lp
        parent.addView(c)
        return c
    }

    private fun sectionLabel(text: String): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextSize(12f)
        t.setTextColor(Color.parseColor("#86909C"))
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        return t
    }

    private fun row(parent: LinearLayout): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(6)
        r.layoutParams = lp
        parent.addView(r)
        return r
    }

    private fun rowBtn(parent: LinearLayout, label: String, filled: Boolean, onClick: () -> Unit) {
        val b = Button(this)
        b.text = label
        b.isAllCaps = false
        b.textSize = 13f
        val bg = GradientDrawable()
        bg.cornerRadius = dp(8).toFloat()
        if (filled) {
            bg.setColor(Color.parseColor("#1677FF"))
            b.setTextColor(Color.WHITE)
        } else {
            bg.setColor(Color.parseColor("#F2F3F5"))
            b.setTextColor(Color.parseColor("#1F2329"))
        }
        b.background = bg
        b.setPadding(dp(4), dp(8), dp(4), dp(8))
        b.minHeight = 0
        b.minimumHeight = 0
        b.stateListAnimator = null
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins(dp(3), 0, dp(3), 0)
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        parent.addView(b)
    }

    private fun smallBtn(label: String, filled: Boolean, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = label
        b.isAllCaps = false
        b.textSize = 12f
        val bg = GradientDrawable()
        bg.cornerRadius = dp(6).toFloat()
        if (filled) {
            bg.setColor(Color.parseColor("#1677FF"))
            b.setTextColor(Color.WHITE)
        } else {
            bg.setColor(Color.parseColor("#F2F3F5"))
            b.setTextColor(Color.parseColor("#1F2329"))
        }
        b.background = bg
        b.stateListAnimator = null
        b.minHeight = 0
        b.minimumHeight = 0
        b.setPadding(dp(8), dp(5), dp(8), dp(5))
        b.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun styleInput(e: EditText) {
        val bg = GradientDrawable()
        bg.cornerRadius = dp(8).toFloat()
        bg.setColor(Color.parseColor("#F2F3F5"))
        e.background = bg
        e.setPadding(dp(12), dp(10), dp(12), dp(10))
        e.setTextSize(14f)
    }

    private fun buildUi() {
        val root = ScrollView(this)
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.parseColor("#F7F8FA"))
        scrollRoot = root
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(16), dp(14), dp(24))
        root.addView(col)

        val title = TextView(this)
        title.text = "夸克网盘"
        title.setTextSize(22f)
        title.setTextColor(Color.parseColor("#1F2329"))
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        col.addView(title)
        val sub = TextView(this)
        sub.text = "分享下载 · 网盘管理"
        sub.setTextSize(12f)
        sub.setTextColor(Color.parseColor("#86909C"))
        sub.setPadding(0, dp(2), 0, 0)
        col.addView(sub)

        val inputCard = card(col)
        urlEdit = EditText(this)
        urlEdit.hint = "分享链接 https://pan.quark.cn/s/xxx"
        styleInput(urlEdit)
        inputCard.addView(urlEdit)
        pwdEdit = EditText(this)
        pwdEdit.hint = "提取码（链接带 ?pwd= 时可留空）"
        styleInput(pwdEdit)
        val pwdLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pwdLp.topMargin = dp(8)
        pwdEdit.layoutParams = pwdLp
        inputCard.addView(pwdEdit)

        val actionCard = card(col)
        val r1 = row(actionCard)
        rowBtn(r1, "登录", true) { doLogin() }
        rowBtn(r1, "解析", false) { doParse() }
        rowBtn(r1, "下载全部", true) { doDownload() }

        val r2 = row(actionCard)
        rowBtn(r2, "用夸克App确认登录", true) {
            if (openQrUrl.isNotEmpty()) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(openQrUrl)))
                } catch (e: Exception) {
                    appendStatus("无法打开夸克: " + e.message)
                }
            }
        }
        rowBtn(r2, "退出登录", false) { doLogout() }

        val r3 = row(actionCard)
        rowBtn(r3, "我的网盘", true) {
            pickSaveMode = false
            pickBar.visibility = View.GONE
            driveFid = "0"
            drivePath = ""
            driveStack.clear()
            doDriveList()
        }
        rowBtn(r3, "返回上级", false) { goDriveUp() }
        rowBtn(r3, "设置下载目录", false) { pickDir() }

        val r4 = row(actionCard)
        rowBtn(r4, "新建文件夹", false) { promptMkdir() }
        rowBtn(r4, "转存位置", false) { startPickSaveDir() }

        keepSaved = CheckBox(this)
        keepSaved.text = "下载后保留网盘转存副本"
        keepSaved.setTextColor(Color.parseColor("#1F2329"))
        keepSaved.setTextSize(13f)
        keepSaved.setPadding(0, dp(6), 0, 0)
        actionCard.addView(keepSaved)

        qrImage = ImageView(this)
        qrImage.visibility = View.GONE
        qrImage.scaleType = ImageView.ScaleType.FIT_CENTER
        val qrBg = GradientDrawable()
        qrBg.cornerRadius = dp(12).toFloat()
        qrBg.setColor(Color.WHITE)
        qrBg.setStroke(dp(1), Color.parseColor("#E5E6EB"))
        qrImage.background = qrBg
        qrImage.setPadding(dp(12), dp(12), dp(12), dp(12))
        val qrLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380))
        qrLp.topMargin = dp(10)
        qrImage.layoutParams = qrLp
        col.addView(qrImage)

        val statusCard = card(col)
        val statusHeader = LinearLayout(this)
        statusHeader.orientation = LinearLayout.HORIZONTAL
        statusHeader.addView(sectionLabel("状态日志"))
        val headerSpacer = View(this)
        headerSpacer.layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        statusHeader.addView(headerSpacer)
        val clearBtn = TextView(this)
        clearBtn.text = "清空"
        clearBtn.setTextSize(12f)
        clearBtn.setTextColor(Color.parseColor("#1677FF"))
        clearBtn.setPadding(dp(12), 0, 0, 0)
        clearBtn.setOnClickListener { statusText.text = "" }
        statusHeader.addView(clearBtn)
        statusCard.addView(statusHeader)
        statusText = TextView(this)
        statusText.setTextSize(12f)
        statusText.setTextColor(Color.parseColor("#4E5969"))
        statusText.setPadding(0, dp(4), 0, 0)
        statusCard.addView(statusText)

        val filesCard = card(col)
        filesCard.addView(sectionLabel("文件列表"))

        pickBar = LinearLayout(this)
        pickBar.orientation = LinearLayout.VERTICAL
        pickBar.visibility = View.GONE
        val pickLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pickLp.topMargin = dp(8)
        pickBar.layoutParams = pickLp
        filesCard.addView(pickBar)
        pickInfo = TextView(this)
        pickInfo.setTextSize(12f)
        pickInfo.setTextColor(Color.parseColor("#4E5969"))
        pickBar.addView(pickInfo)
        val pickBtns = LinearLayout(this)
        pickBtns.orientation = LinearLayout.HORIZONTAL
        pickBtns.setPadding(0, dp(6), 0, 0)
        pickBar.addView(pickBtns)
        pickBtns.addView(smallBtn("保存到此处", true) { confirmPickSaveDir() })
        pickBtns.addView(smallBtn("取消", false) { cancelPickSaveDir() })

        selectionBar = LinearLayout(this)
        selectionBar.orientation = LinearLayout.VERTICAL
        selectionBar.visibility = View.GONE
        val selLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        selLp.topMargin = dp(8)
        selectionBar.layoutParams = selLp
        filesCard.addView(selectionBar)
        selectionInfo = TextView(this)
        selectionInfo.setTextSize(12f)
        selectionInfo.setTextColor(Color.parseColor("#4E5969"))
        selectionBar.addView(selectionInfo)
        val selBtns = LinearLayout(this)
        selBtns.orientation = LinearLayout.HORIZONTAL
        selBtns.setPadding(0, dp(6), 0, 0)
        selectionBar.addView(selBtns)
        selBtns.addView(smallBtn("下载所选", true) { downloadSelected() })
        selBtns.addView(smallBtn("删除所选", false) { confirmDeleteSelected() })
        selBtns.addView(smallBtn("重命名", false) { promptRenameSelected() })
        selBtns.addView(smallBtn("取消", false) { exitSelection() })

        filesBox = LinearLayout(this)
        filesBox.orientation = LinearLayout.VERTICAL
        val flLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        flLp.topMargin = dp(2)
        filesBox.layoutParams = flLp
        filesCard.addView(filesBox)

        setContentView(root)
    }

    private fun appendStatus(msg: String) {
        ui.post {
            statusText.append(msg + "\n")
            scrollRoot.post { scrollRoot.fullScroll(View.FOCUS_DOWN) }
        }
    }

    // ---------- 列表渲染 ----------

    private fun renderList(rows: List<ListRow>) {
        ui.post {
            currentRows = rows
            selectionMode = false
            selectedFids.clear()
            selectionBar.visibility = View.GONE
            rebuildRows()
        }
    }

    private fun rebuildRows() {
        filesBox.removeAllViews()
        for (row in currentRows) {
            val selectable = row.fid != null && !pickSaveMode
            val checked = row.fid != null && selectedFids.contains(row.fid)
            val line = LinearLayout(this)
            line.orientation = LinearLayout.HORIZONTAL
            line.setPadding(dp(8), dp(8), dp(8), dp(8))
            line.gravity = android.view.Gravity.CENTER_VERTICAL
            if (selectionMode && checked) {
                val bg = GradientDrawable()
                bg.cornerRadius = dp(8).toFloat()
                bg.setColor(Color.parseColor("#E8F3FF"))
                line.background = bg
            }
            if (selectionMode && row.fid != null) {
                val cb = TextView(this)
                cb.text = if (checked) "\u2611" else "\u2610"
                cb.setTextSize(16f)
                cb.setTextColor(Color.parseColor("#1677FF"))
                cb.setPadding(0, 0, dp(8), 0)
                line.addView(cb)
            }
            val icon = TextView(this)
            icon.text = row.icon.ifEmpty { if (row.isDir) "\uD83D\uDCC1" else "\uD83D\uDCC4" }
            icon.setTextSize(20f)
            icon.setPadding(0, 0, dp(10), 0)
            line.addView(icon)
            val texts = LinearLayout(this)
            texts.orientation = LinearLayout.VERTICAL
            texts.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            val t1 = TextView(this)
            t1.text = row.title
            t1.setTextSize(14f)
            t1.isSingleLine = true
            t1.ellipsize = TextUtils.TruncateAt.END
            t1.setTextColor(Color.parseColor(if (row.onTap != null) "#1677FF" else "#1F2329"))
            texts.addView(t1)
            if (row.meta.isNotEmpty()) {
                val t2 = TextView(this)
                t2.text = row.meta
                t2.setTextSize(11f)
                t2.isSingleLine = true
                t2.ellipsize = TextUtils.TruncateAt.END
                t2.setTextColor(Color.parseColor("#86909C"))
                texts.addView(t2)
            }
            line.addView(texts)
            if (row.fid != null && selectable) {
                line.setOnLongClickListener {
                    if (!selectionMode) {
                        selectionMode = true
                        selectedFids.clear()
                        selectedFids.add(row.fid)
                        updateSelectionBar()
                        rebuildRows()
                    } else {
                        toggleSelection(row.fid)
                    }
                    true
                }
                line.setOnClickListener {
                    if (selectionMode) toggleSelection(row.fid)
                    else row.onTap?.invoke()
                }
                line.isClickable = true
            } else if (row.onTap != null) {
                line.setOnClickListener { row.onTap.invoke() }
                line.isClickable = true
            }
            filesBox.addView(line)
            val div = View(this)
            div.setBackgroundColor(Color.parseColor("#F2F3F5"))
            filesBox.addView(div, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
        }
    }

    private fun toggleSelection(fid: String) {
        if (!selectedFids.add(fid)) selectedFids.remove(fid)
        if (selectedFids.isEmpty()) exitSelection()
        else {
            updateSelectionBar()
            rebuildRows()
        }
    }

    private fun updateSelectionBar() {
        selectionBar.visibility = View.VISIBLE
        selectionInfo.text = "已选 " + selectedFids.size + " 项"
    }

    private fun exitSelection() {
        selectionMode = false
        selectedFids.clear()
        selectionBar.visibility = View.GONE
        rebuildRows()
    }

    // ---------- 网盘浏览 ----------

    private fun doDriveList() {
        if (cookie().isEmpty()) {
            appendStatus("请先登录后再查看网盘")
            return
        }
        if (working) return
        working = true
        pool.execute {
            try {
                val items = driveList(cookie(), driveFid)
                val rows = mutableListOf<ListRow>()
                val header = if (pickSaveMode) "选择转存目录：我的网盘" + drivePath else "我的网盘" + drivePath
                rows.add(ListRow(header, meta = if (pickSaveMode) "点击文件夹进入，确认后保存到此目录" else "", icon = "\uD83D\uDCC2"))
                if (items.isEmpty()) rows.add(ListRow("(空目录)", icon = ""))
                for (it in items) {
                    val isDir = it.optBoolean("dir")
                    val name = it.optString("file_name")
                    val fid = it.optString("fid")
                    val ts = it.optLong("updated_at", it.optLong("l_created_at", 0))
                    if (isDir) {
                        rows.add(ListRow(name, meta = "文件夹", icon = "\uD83D\uDCC1", fid = fid, name = name,
                            isDir = true, onTap = { enterDriveDir(fid, name) }))
                    } else {
                        val size = it.optLong("size")
                        val meta = fmtSize(size) + (if (ts > 0) " · " + fmtDate(ts) else "")
                        rows.add(ListRow(name, meta = meta, icon = fileIcon(name), fid = fid, name = name,
                            size = size, isDir = false,
                            onTap = if (pickSaveMode) null else ({ downloadDriveFile(fid, name, size) })))
                    }
                }
                listSource = "drive"
                pickInfo.text = "转存目录：我的网盘" + drivePath
                renderList(rows)
            } catch (e: Exception) {
                appendStatus("读取网盘失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private fun enterDriveDir(fid: String, name: String) {
        driveStack.addLast(Pair(driveFid, drivePath))
        driveFid = fid
        drivePath = drivePath + "/" + name
        doDriveList()
    }

    private fun goDriveUp() {
        if (driveStack.isEmpty()) {
            appendStatus("已在网盘根目录")
            return
        }
        val (fid, path) = driveStack.removeLast()
        driveFid = fid
        drivePath = path
        doDriveList()
    }

    // ---------- 转存目录 ----------

    private fun startPickSaveDir() {
        if (cookie().isEmpty()) {
            appendStatus("请先登录")
            return
        }
        pickSaveMode = true
        driveFid = savePdirFid
        drivePath = savePdirPath
        driveStack.clear()
        selectionBar.visibility = View.GONE
        pickBar.visibility = View.VISIBLE
        pickInfo.text = "转存目录：我的网盘" + drivePath
        doDriveList()
        appendStatus("请进入目标文件夹后点「保存到此处」")
    }

    private fun confirmPickSaveDir() {
        savePdirFid = driveFid
        savePdirPath = drivePath
        prefs.edit().putString("save_fid", savePdirFid).putString("save_path", savePdirPath).apply()
        pickSaveMode = false
        pickBar.visibility = View.GONE
        appendStatus("转存目录已设置：我的网盘" + savePdirPath)
        if (listSource == "drive") doDriveList()
    }

    private fun cancelPickSaveDir() {
        pickSaveMode = false
        pickBar.visibility = View.GONE
        appendStatus("已取消设置转存目录")
        if (listSource == "drive") doDriveList()
    }

    // ---------- 网盘文件操作 ----------

    private fun promptMkdir() {
        if (cookie().isEmpty()) {
            appendStatus("请先登录")
            return
        }
        inputDialog("新建文件夹", "文件夹名称", "") { name -> doMkdir(name) }
    }

    private fun doMkdir(name: String) {
        if (working) return
        working = true
        pool.execute {
            try {
                val body = JSONObject()
                    .put("pdir_fid", driveFid)
                    .put("file_name", name)
                    .put("dir", true)
                    .put("exclude_fids", JSONArray())
                val r = postJson("https://drive-pc.quark.cn/1/clouddrive/file?pr=ucpro&fr=pc&uc_param_str=",
                    body, cookie(), emptyMap())
                if (r != null && r.optInt("status") == 200) appendStatus("已新建文件夹: " + name)
                else appendStatus("新建失败: " + (r?.optString("message") ?: "无响应"))
            } catch (e: Exception) {
                appendStatus("新建失败: " + e.message)
            } finally {
                working = false
                if (listSource == "drive") doDriveList()
            }
        }
    }

    private fun promptRenameSelected() {
        if (listSource != "drive") {
            appendStatus("重命名仅支持网盘文件")
            return
        }
        if (selectedFids.size != 1) {
            appendStatus("请只选中 1 项再重命名")
            return
        }
        val fid = selectedFids.first()
        val row = currentRows.firstOrNull { it.fid == fid } ?: return
        inputDialog("重命名", "新名称", row.name ?: "" ) { newName -> doRename(fid, newName) }
    }

    private fun doRename(fid: String, newName: String) {
        if (working) return
        working = true
        pool.execute {
            try {
                val r = postJson("https://drive-pc.quark.cn/1/clouddrive/file/rename?pr=ucpro&fr=pc&uc_param_str=",
                    JSONObject().put("fid", fid).put("file_name", newName), cookie(), emptyMap())
                if (r != null && r.optInt("status") == 200) appendStatus("已重命名: " + newName)
                else appendStatus("重命名失败: " + (r?.optString("message") ?: "无响应"))
            } catch (e: Exception) {
                appendStatus("重命名失败: " + e.message)
            } finally {
                working = false
                ui.post { exitSelection() }
                if (listSource == "drive") doDriveList()
            }
        }
    }

    private fun confirmDeleteSelected() {
        if (listSource != "drive") {
            appendStatus("删除仅支持网盘文件")
            return
        }
        val fids = selectedFids.toList()
        if (fids.isEmpty()) return
        AlertDialog.Builder(this)
            .setTitle("删除确认")
            .setMessage("将删除网盘中的 " + fids.size + " 项（删除后可在回收站找回）")
            .setPositiveButton("删除") { _, _ -> doDeleteSelected(fids) }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun doDeleteSelected(fids: List<String>) {
        if (working) return
        working = true
        pool.execute {
            try {
                deleteFiles(cookie(), fids)
                appendStatus("已删除 " + fids.size + " 项")
            } catch (e: Exception) {
                appendStatus("删除失败: " + e.message)
            } finally {
                working = false
                ui.post { exitSelection() }
                if (listSource == "drive") doDriveList()
            }
        }
    }

    private fun inputDialog(title: String, hint: String, initial: String, onOk: (String) -> Unit) {
        val edit = EditText(this)
        edit.hint = hint
        edit.setText(initial)
        styleInput(edit)
        val container = LinearLayout(this)
        container.setPadding(dp(20), dp(8), dp(20), 0)
        container.addView(edit)
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(container)
            .setPositiveButton("确定") { _, _ ->
                val v = edit.text.toString().trim()
                if (v.isNotEmpty()) onOk(v)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun fmtSize(n: Long): String {
        if (n < 1024) return n.toString() + " B"
        val units = listOf("KB", "MB", "GB", "TB")
        var v = n / 1024.0
        var i = 0
        while (v >= 1024 && i < units.size - 1) {
            v /= 1024
            i += 1
        }
        return String.format(Locale.US, "%.1f %s", v, units[i])
    }

    private fun fmtDate(ms: Long): String {
        if (ms <= 0) return ""
        return SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ms))
    }

    private fun fileIcon(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "zip", "rar", "7z", "tar", "gz", "apk" -> "\uD83D\uDCE6"
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic" -> "\uD83D\uDDBC"
            "mp4", "mkv", "avi", "mov", "webm", "ts" -> "\uD83C\uDFAC"
            "mp3", "flac", "wav", "m4a", "aac", "ogg" -> "\uD83C\uDFB5"
            else -> "\uD83D\uDCC4"
        }
    }

    // ---------- 登录 ----------

    private fun doLogin() {
        if (working) return
        working = true
        pool.execute {
            try {
                qrLoginFlow()
            } finally {
                working = false
            }
        }
    }

    private fun qrLoginFlow() {
        var token: String = getQrToken() ?: run {
            appendStatus("获取登录二维码失败")
            return
        }
        for (attempt in 0 until 3) {
            val qrUrl = "https://su.quark.cn/4_eMHBJ?token=" + token +
                    "&client_id=532&ssb=weblogin&uc_param_str=&uc_biz_str=" +
                    enc("S:custom|OPT:SAREA@0|OPT:IMMERSIVE@1|OPT:BACK_BTN_STYLE@0")
            openQrUrl = qrUrl
            showQr(qrUrl)
            appendStatus("请扫码，或在夸克 App 中打开确认链接")
            var ticket: String? = null
            val deadline = System.currentTimeMillis() + 150_000
            while (System.currentTimeMillis() < deadline) {
                Thread.sleep(2000)
                val r = try {
                    getJson("https://uop.quark.cn/cas/ajax/getServiceTicketByQrcodeToken?client_id=532&v=1.2&token=" +
                            enc(token) + "&request_id=" + UUID.randomUUID(), null)
                } catch (e: Exception) {
                    null
                } ?: continue
                ticket = r.optJSONObject("data")?.optJSONObject("members")?.optString("service_ticket")
                if (!ticket.isNullOrEmpty()) break
                if (r.optInt("status") == 50004002) break
            }
            if (!ticket.isNullOrEmpty()) {
                if (exchangeTicket(ticket)) {
                    appendStatus("登录成功")
                    ui.post { qrImage.visibility = View.GONE }
                    return
                }
                appendStatus("换取登录会话失败，请重试")
                return
            }
            val newToken = getQrToken()
            if (newToken == null) {
                appendStatus("二维码刷新失败")
                return
            }
            token = newToken
            appendStatus("二维码已过期，已自动刷新")
        }
        appendStatus("登录超时")
        ui.post { qrImage.visibility = View.GONE }
    }

    private fun getQrToken(): String? {
        return try {
            val r = getJson("https://uop.quark.cn/cas/ajax/getTokenForQrcodeLogin?client_id=532&v=1.2&request_id=" +
                    UUID.randomUUID(), null)
            r?.optJSONObject("data")?.optJSONObject("members")?.optString("token")?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            null
        }
    }

    private fun showQr(url: String) {
        val bmp = Bitmap.createBitmap(560, 560, Bitmap.Config.ARGB_8888)
        try {
            val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 560, 560,
                mapOf(EncodeHintType.MARGIN to 2, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
            for (y in 0 until 560) {
                for (x in 0 until 560) {
                    bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            ui.post {
                qrImage.setImageBitmap(bmp)
                qrImage.visibility = View.VISIBLE
            }
        } catch (e: Exception) {
            appendStatus("生成二维码失败: " + e.message)
        }
    }

    private fun exchangeTicket(ticket: String): Boolean {
        return try {
            get("https://pan.quark.cn/account/info?st=" + enc(ticket) + "&lw=scan", loginClient)
            val urls = listOf(
                "https://pan.quark.cn/list",
                "https://drive-pc.quark.cn/1/clouddrive/file/sort?pr=ucpro&fr=pc&uc_param_str=&pdir_fid=0&_page=1&_size=50&_fetch_total=1&_sort=file_type:asc,updated_at:desc",
                "https://drive.quark.cn/1/clouddrive/member?pr=ucpro&fr=pc&uc_param_str=&fetch_subscribe=true"
            )
            for (u in urls) {
                try {
                    get(u, loginClient)
                } catch (_: Exception) {
                }
            }
            val jar = loginClient.cookieJar as AcceptAllJar
            val c = jar.cookieString()
            if (c.isBlank()) return false
            prefs.edit().putString("cookie", c).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun doLogout() {
        val c = cookie()
        pool.execute {
            if (c.isNotEmpty()) {
                try {
                    get("https://pan.quark.cn/account/logout?callback=" + enc("https://pan.quark.cn"), client, c)
                } catch (_: Exception) {
                }
            }
            prefs.edit().remove("cookie").apply()
            appendStatus("已退出登录")
        }
    }

    private fun checkSavedSession() {
        val c = cookie()
        if (c.isEmpty()) return
        pool.execute {
            val ok = try {
                val r = getJson("https://drive.quark.cn/1/clouddrive/member?pr=ucpro&fr=pc&uc_param_str=&fetch_subscribe=true", c)
                r != null && r.optInt("status") == 200
            } catch (e: Exception) {
                false
            }
            appendStatus(if (ok) "已加载登录会话，可直接解析下载" else "已保存的会话已失效，请重新登录")
        }
    }

    // ---------- 分享解析 ----------

    private fun doParse() {
        val url = urlEdit.text.toString().trim()
        if (url.isEmpty()) {
            appendStatus("请先粘贴分享链接")
            return
        }
        if (working) return
        working = true
        pool.execute {
            try {
                val (pwdId, passcode, startFid) = parseUrl(url) ?: run {
                    appendStatus("分享链接格式不正确")
                    return@execute
                }
                val realPwd = if (passcode.isEmpty()) pwdEdit.text.toString().trim() else passcode
                val r = postJson("https://drive-pc.quark.cn/1/clouddrive/share/sharepage/token",
                    JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), cookie(),
                    mapOf("Origin" to "https://pan.quark.cn", "Referer" to "https://pan.quark.cn/s/" + pwdId))
                if (r == null || r.optInt("status") != 200 || !r.has("data")) {
                    appendStatus("解析失败: " + (r?.optString("message") ?: "无响应"))
                    return@execute
                }
                val stoken = (r.optJSONObject("data") ?: return@execute).optString("stoken")
                val title = (r.optJSONObject("data") ?: return@execute).optString("title")
                val tree = walkShare(pwdId, stoken, startFid, "")
                listSource = "share"
                renderList(tree.map { e ->
                    if (e.isDir) ListRow(e.name, meta = e.path, icon = "\uD83D\uDCC1", isDir = true)
                    else ListRow(e.name, meta = e.path, icon = fileIcon(e.name), fid = e.fid, name = e.name,
                        size = 0, onTap = { downloadShareFile(e.fid) })
                })
                appendStatus("解析完成: " + title + " 共 " + tree.size + " 项，点击单个文件下载，长按多选")
            } catch (e: Exception) {
                appendStatus("解析失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private data class ShareEntry(val fid: String, val token: String, val name: String, val isDir: Boolean, val path: String)

    private fun walkShare(pwdId: String, stoken: String, pdirFid: String, rel: String): List<ShareEntry> {
        val out = mutableListOf<ShareEntry>()
        var page = 1
        while (true) {
            val url = "https://drive-pc.quark.cn/1/clouddrive/share/sharepage/detail".toHttpUrl().newBuilder()
                .addQueryParameter("pwd_id", pwdId)
                .addQueryParameter("stoken", stoken)
                .addQueryParameter("pdir_fid", pdirFid)
                .addQueryParameter("force", "0")
                .addQueryParameter("_page", page.toString())
                .addQueryParameter("_size", "100")
                .addQueryParameter("_fetch_total", "1")
                .addQueryParameter("_sort", "file_type:asc,file_name:asc")
                .addQueryParameter("ver", "2")
                .build()
            val r = getJson(url.toString(), cookie()) ?: return out
            val data = r.optJSONObject("data") ?: return out
            val items = data.optJSONArray("list") ?: JSONArray()
            val total = data.optJSONObject("metadata")?.optInt("_total") ?: items.length()
            for (i in 0 until items.length()) {
                val it = items.optJSONObject(i) ?: continue
                val isDir = it.optBoolean("dir")
                val path = if (rel.isEmpty()) it.optString("file_name") else rel + "/" + it.optString("file_name")
                out.add(ShareEntry(it.optString("fid"), it.optString("share_fid_token"), it.optString("file_name"), isDir, path))
                if (isDir) out.addAll(walkShare(pwdId, stoken, it.optString("fid"), path))
            }
            if (page * 100 >= total) break
            page += 1
        }
        return out
    }

    // ---------- 转存与下载 ----------

    private fun saveEntries(c: String, pwdId: String, stoken: String, entries: List<ShareEntry>, toPdirFid: String) {
        if (entries.isEmpty()) return
        val body = JSONObject()
            .put("fid_list", JSONArray(entries.map { it.fid }))
            .put("fid_token_list", JSONArray(entries.map { it.token }))
            .put("to_pdir_fid", toPdirFid)
            .put("pwd_id", pwdId)
            .put("stoken", stoken)
            .put("pdir_fid", "0")
            .put("scene", "link")
        val params = "pr=ucpro&fr=pc&uc_param_str=&app=clouddrive&__dt=" +
                (System.currentTimeMillis() % 240000 + 60000) + "&__t=" + (System.currentTimeMillis() / 1000)
        val r = postJson("https://drive-pc.quark.cn/1/clouddrive/share/sharepage/save?" + params, body, c,
            mapOf("Origin" to "https://pan.quark.cn", "Referer" to "https://pan.quark.cn/s/" + pwdId))
        val data = r?.optJSONObject("data") ?: return
        val taskId = data.optString("task_id")
        if (!data.optBoolean("task_sync") && taskId.isNotEmpty()) {
            var retry = 0
            while (true) {
                Thread.sleep(1000)
                val t = getJson("https://drive-pc.quark.cn/1/clouddrive/task?pr=ucpro&fr=pc&uc_param_str=&task_id=" +
                        enc(taskId) + "&retry_index=" + retry, c) ?: break
                val st = t.optJSONObject("data")?.optInt("status") ?: -1
                if (st == 2 || st == 3) break
                retry++
            }
        }
    }

    private fun resolveSaved(c: String, entries: List<ShareEntry>, before: List<JSONObject>, pdirFid: String):
            Pair<MutableMap<String, String>, MutableSet<String>> {
        val after = driveList(c, pdirFid)
        val beforeKeys = before.map { Pair(it.optString("file_name"), it.optBoolean("dir")) }.toSet()
        val afterMap = HashMap<Pair<String, Boolean>, MutableList<String>>()
        for (it in after) {
            afterMap.getOrPut(Pair(it.optString("file_name"), it.optBoolean("dir"))) { mutableListOf() }
                .add(it.optString("fid"))
        }
        val mapping = HashMap<String, String>()
        val created = HashSet<String>()
        for (e in entries) {
            val key = Pair(e.name, e.isDir)
            var chosen: String? = null
            var fresh = false
            val exact = afterMap[key]
            if (exact != null && exact.isNotEmpty() && key !in beforeKeys) {
                chosen = exact.removeAt(0)
                fresh = true
            } else {
                for ((k, fids) in afterMap) {
                    if (k.second == e.isDir && k.first.startsWith(e.name + "(") &&
                        k !in beforeKeys && fids.isNotEmpty()) {
                        chosen = fids.removeAt(0)
                        fresh = true
                        break
                    }
                }
                if (chosen == null && exact != null && exact.isNotEmpty()) {
                    chosen = exact.removeAt(0)
                }
            }
            if (chosen == null) {
                appendStatus("未在网盘定位到条目: " + e.name)
                continue
            }
            mapping[e.fid] = chosen
            if (fresh) created.add(chosen)
        }
        return Pair(mapping, created)
    }

    private fun driveList(c: String, pdirFid: String, page: Int = 1): List<JSONObject> {
        val url = "https://drive-pc.quark.cn/1/clouddrive/file/sort".toHttpUrl().newBuilder()
            .addQueryParameter("pr", "ucpro")
            .addQueryParameter("fr", "pc")
            .addQueryParameter("uc_param_str", "")
            .addQueryParameter("pdir_fid", pdirFid)
            .addQueryParameter("_page", page.toString())
            .addQueryParameter("_size", "100")
            .addQueryParameter("_fetch_total", "1")
            .addQueryParameter("_sort", "file_type:asc,file_name:asc")
            .build()
        val r = getJson(url.toString(), c) ?: return emptyList()
        val list = r.optJSONObject("data")?.optJSONArray("list") ?: JSONArray()
        val out = mutableListOf<JSONObject>()
        for (i in 0 until list.length()) list.optJSONObject(i)?.let { out.add(it) }
        return out
    }

    private fun walkDrive(c: String, fid: String, rel: String): List<Array<Any>> {
        val out = mutableListOf<Array<Any>>()
        var page = 1
        while (true) {
            val items = driveList(c, fid, page)
            if (items.isEmpty()) break
            for (it in items) {
                val path = if (rel.isEmpty()) it.optString("file_name") else rel + "/" + it.optString("file_name")
                if (it.optBoolean("dir")) {
                    out.addAll(walkDrive(c, it.optString("fid"), path))
                } else {
                    out.add(arrayOf(it.optString("fid"), path, it.optLong("size"), it.optString("file_name")))
                }
            }
            if (items.size < 100) break
            page += 1
        }
        return out
    }

    private fun downloadUrls(c: String, fids: List<String>): Map<String, String> {
        val out = HashMap<String, String>()
        var i = 0
        while (i < fids.size) {
            val batch = fids.subList(i, minOf(i + 50, fids.size))
            val r = postJson("https://drive-pc.quark.cn/1/clouddrive/file/download?pr=ucpro&fr=pc",
                JSONObject().put("fids", JSONArray(batch)), c, emptyMap())
            if (r?.optInt("code") == 23018) {
                appendStatus("账号触发风控(23018)，请稍后重试")
                break
            }
            val list = r?.optJSONArray("data") ?: JSONArray()
            for (j in 0 until list.length()) {
                val f = list.optJSONObject(j) ?: continue
                out[f.optString("fid")] = f.optString("download_url")
            }
            i += 50
        }
        return out
    }

    private fun downloadOne(c: String, url: String, rootDoc: DocumentFile, path: String, expectSize: Long): Boolean {
        for (attempt in 0 until 2) {
            try {
                var doc = rootDoc
                val parts = path.split("/")
                for (i in 0 until parts.size - 1) {
                    val name = parts[i]
                    var child = doc.findFile(name)
                    if (child == null || !child.isDirectory) child = doc.createDirectory(name)
                    doc = child ?: throw RuntimeException("无法创建目录: " + name)
                }
                val name = parts.last()
                var file = doc.findFile(name)
                if (file != null && file.isFile && file.length() == expectSize && expectSize > 0) {
                    return true
                }
                if (file != null && file.isFile) file.delete()
                file = doc.createFile("application/octet-stream", name)
                    ?: throw RuntimeException("无法创建文件: " + name)
                val req = Request.Builder().url(url)
                    .header("User-Agent", UA)
                    .header("Referer", "https://pan.quark.cn/")
                    .header("Cookie", c)
                    .get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw RuntimeException("HTTP " + resp.code)
                    val input = resp.body?.byteStream() ?: throw RuntimeException("空响应")
                    contentResolver.openOutputStream(file.uri)?.use { out ->
                        val buf = ByteArray(65536)
                        var n: Int
                        while (input.read(buf).also { n = it } != -1) out.write(buf, 0, n)
                    } ?: throw RuntimeException("无法写入: " + name)
                }
                if (expectSize > 0 && file.length() != expectSize) {
                    throw RuntimeException("大小不符")
                }
                return true
            } catch (e: Exception) {
                if (attempt == 0) {
                    appendStatus("重试: " + path + " (" + e.message + ")")
                    Thread.sleep(2000)
                } else {
                    appendStatus("下载失败: " + path + " (" + e.message + ")")
                }
            }
        }
        return false
    }

    private fun deleteFiles(c: String, fids: Collection<String>) {
        try {
            postJson("https://drive-pc.quark.cn/1/clouddrive/file/delete?pr=ucpro&fr=pc",
                JSONObject().put("action_type", 2).put("filelist", JSONArray(fids.toList())).put("exclude_fids", JSONArray()),
                c, emptyMap())
        } catch (e: Exception) {
            appendStatus("删除失败: " + e.message)
        }
    }

    private fun downloadDriveFile(fid: String, name: String, size: Long) {
        if (cookie().isEmpty()) {
            appendStatus("请先登录")
            return
        }
        val dirUri = requireDownloadDir() ?: return
        if (working) return
        working = true
        pool.execute {
            try {
                val c = cookie()
                val urls = downloadUrls(c, listOf(fid))
                val u = urls[fid]
                if (u == null) {
                    appendStatus("获取直链失败: " + name)
                    return@execute
                }
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    return@execute
                }
                appendStatus("开始下载: " + name)
                if (downloadOne(c, u, rootDoc, name, size)) appendStatus("完成: " + name)
                else appendStatus("失败: " + name)
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private fun downloadShareFile(fid: String) {
        val shareUrl = urlEdit.text.toString().trim()
        if (shareUrl.isEmpty()) {
            appendStatus("请先粘贴分享链接")
            return
        }
        if (cookie().isEmpty()) {
            appendStatus("请先登录")
            return
        }
        val dirUri = requireDownloadDir() ?: return
        if (working) return
        working = true
        pool.execute {
            try {
                val c = cookie()
                val (pwdId, passcode, startFid) = parseUrl(shareUrl) ?: run {
                    appendStatus("分享链接格式不正确")
                    return@execute
                }
                val realPwd = if (passcode.isEmpty()) pwdEdit.text.toString().trim() else passcode
                val r = postJson("https://drive-pc.quark.cn/1/clouddrive/share/sharepage/token",
                    JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), c,
                    mapOf("Origin" to "https://pan.quark.cn", "Referer" to "https://pan.quark.cn/s/" + pwdId))
                if (r == null || r.optInt("status") != 200 || !r.has("data")) {
                    appendStatus("解析失败: " + (r?.optString("message") ?: "无响应"))
                    return@execute
                }
                val stoken = (r.optJSONObject("data") ?: run {
                    appendStatus("解析失败")
                    return@execute
                }).optString("stoken")
                val tree = walkShare(pwdId, stoken, startFid, "")
                val entry = tree.firstOrNull { it.fid == fid } ?: run {
                    appendStatus("分享内容已变化，请重新解析")
                    return@execute
                }
                appendStatus("转存: " + entry.path)
                val before = driveList(c, savePdirFid)
                saveEntries(c, pwdId, stoken, listOf(entry), savePdirFid)
                val (mapping, created) = resolveSaved(c, listOf(entry), before, savePdirFid)
                val newFid = mapping[fid] ?: run {
                    appendStatus("转存失败")
                    return@execute
                }
                val urls = downloadUrls(c, listOf(newFid))
                val u = urls[newFid]
                if (u == null) {
                    if (!keepSaved.isChecked) deleteFiles(c, created)
                    appendStatus("获取直链失败")
                    return@execute
                }
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    if (!keepSaved.isChecked) deleteFiles(c, created)
                    return@execute
                }
                appendStatus("开始下载: " + entry.name)
                val ok = downloadOne(c, u, rootDoc, entry.name, 0)
                if (!keepSaved.isChecked && created.isNotEmpty()) deleteFiles(c, created)
                appendStatus(if (ok) "完成: " + entry.name else "失败: " + entry.name)
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private fun requireDownloadDir(): String? {
        val dirUri = prefs.getString("dir_uri", "") ?: ""
        if (dirUri.isEmpty()) {
            appendStatus("请先点「设置下载目录」选择保存位置")
            pickDir()
            return null
        }
        return dirUri
    }

    private fun pickDir() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(intent, 100)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK && data?.data != null) {
            try {
                contentResolver.takePersistableUriPermission(data.data!!,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Exception) {
            }
            prefs.edit().putString("dir_uri", data.dataString).apply()
            appendStatus("下载目录已设置，下载的文件将保存到此目录")
        }
    }

    private fun doDownload() {
        val url = urlEdit.text.toString().trim()
        if (url.isEmpty()) {
            appendStatus("请先粘贴分享链接")
            return
        }
        val dirUri = prefs.getString("dir_uri", "")
        if (dirUri.isNullOrEmpty()) {
            appendStatus("请先点「设置下载目录」选择保存位置")
            pickDir()
            return
        }
        if (cookie().isEmpty()) {
            appendStatus("请先登录")
            return
        }
        if (working) return
        working = true
        pool.execute {
            try {
                runDownload(url)
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private fun runDownload(url: String) {
        val c = cookie()
        val dirUri = prefs.getString("dir_uri", "") ?: ""
        val (pwdId, passcode, startFid) = parseUrl(url) ?: return
        val realPwd = if (passcode.isEmpty()) pwdEdit.text.toString().trim() else passcode
        val r = postJson("https://drive-pc.quark.cn/1/clouddrive/share/sharepage/token",
            JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), c,
            mapOf("Origin" to "https://pan.quark.cn", "Referer" to "https://pan.quark.cn/s/" + pwdId))
        if (r == null || r.optInt("status") != 200 || !r.has("data")) {
            appendStatus("解析失败: " + (r?.optString("message") ?: "无响应"))
            return
        }
        val stoken = (r.optJSONObject("data") ?: return).optString("stoken")
        val tops = walkShare(pwdId, stoken, startFid, "")
        if (tops.isEmpty()) {
            appendStatus("分享中没有文件")
            return
        }
        val entries = tops.filter { it.path == it.name }
        if (entries.isEmpty()) {
            appendStatus("分享中没有文件")
            return
        }

        val before = driveList(c, savePdirFid)
        appendStatus("转存到网盘" + (if (savePdirPath.isEmpty()) "根目录" else " " + savePdirPath) + "...")
        saveEntries(c, pwdId, stoken, entries, savePdirFid)
        val (mapping, created) = resolveSaved(c, entries, before, savePdirFid)

        val files = mutableListOf<Array<Any>>()
        for (e in entries) {
            val newFid = mapping[e.fid] ?: continue
            if (e.isDir) {
                files.addAll(walkDrive(c, newFid, e.name))
            } else {
                files.add(arrayOf(newFid, e.name, 0L, e.name))
            }
        }
        if (files.isEmpty()) {
            appendStatus("转存后未找到文件")
            return
        }
        appendStatus("共 " + files.size + " 个文件，获取直链...")
        val urls = downloadUrls(c, files.map { it[0] as String })

        val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
        if (rootDoc == null || !rootDoc.canWrite()) {
            appendStatus("下载目录不可用，请重新设置")
            return
        }
        var ok = 0
        var fail = 0
        for (f in files) {
            val fid = f[0] as String
            val path = f[1] as String
            val size = f[2] as Long
            val u = urls[fid]
            if (u == null) {
                fail++
                appendStatus("跳过(无直链): " + path)
                continue
            }
            if (downloadOne(c, u, rootDoc, path, size)) {
                ok++
                appendStatus("完成 $ok/" + files.size + ": " + path)
            } else {
                fail++
                appendStatus("失败: " + path)
            }
        }

        if (!keepSaved.isChecked) {
            if (created.isNotEmpty()) {
                deleteFiles(c, created)
                appendStatus("已清理网盘转存副本")
            }
        }
        appendStatus("下载完成: 成功 $ok 失败 $fail")
    }

    private fun downloadSelected() {
        val rows = currentRows.filter { it.fid != null && selectedFids.contains(it.fid) }
        if (rows.isEmpty()) return
        when (listSource) {
            "drive" -> downloadSelectedDrive(rows)
            "share" -> downloadSelectedShare(rows)
            else -> appendStatus("当前列表不支持下载")
        }
    }

    private fun downloadSelectedDrive(rows: List<ListRow>) {
        if (cookie().isEmpty()) {
            appendStatus("请先登录")
            return
        }
        val dirUri = requireDownloadDir() ?: return
        if (working) return
        working = true
        ui.post { exitSelection() }
        pool.execute {
            try {
                val c = cookie()
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    return@execute
                }
                val urls = downloadUrls(c, rows.map { it.fid!! })
                var ok = 0
                var fail = 0
                for (r in rows) {
                    val u = urls[r.fid!!]
                    if (u == null) {
                        fail++
                        appendStatus("跳过(无直链): " + r.name)
                        continue
                    }
                    appendStatus("开始: " + r.name)
                    if (downloadOne(c, u, rootDoc, r.name!!, r.size)) {
                        ok++
                        appendStatus("完成: " + r.name)
                    } else {
                        fail++
                        appendStatus("失败: " + r.name)
                    }
                }
                appendStatus("下载完成: 成功 $ok 失败 $fail")
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private fun downloadSelectedShare(rows: List<ListRow>) {
        val shareUrl = urlEdit.text.toString().trim()
        if (shareUrl.isEmpty()) {
            appendStatus("请先粘贴分享链接")
            return
        }
        if (cookie().isEmpty()) {
            appendStatus("请先登录")
            return
        }
        val dirUri = requireDownloadDir() ?: return
        if (working) return
        working = true
        ui.post { exitSelection() }
        pool.execute {
            try {
                val c = cookie()
                val (pwdId, passcode, startFid) = parseUrl(shareUrl) ?: run {
                    appendStatus("分享链接格式不正确")
                    return@execute
                }
                val realPwd = if (passcode.isEmpty()) pwdEdit.text.toString().trim() else passcode
                val r = postJson("https://drive-pc.quark.cn/1/clouddrive/share/sharepage/token",
                    JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), c,
                    mapOf("Origin" to "https://pan.quark.cn", "Referer" to "https://pan.quark.cn/s/" + pwdId))
                if (r == null || r.optInt("status") != 200 || !r.has("data")) {
                    appendStatus("解析失败: " + (r?.optString("message") ?: "无响应"))
                    return@execute
                }
                val stoken = (r.optJSONObject("data") ?: run {
                    appendStatus("解析失败")
                    return@execute
                }).optString("stoken")
                val tree = walkShare(pwdId, stoken, startFid, "")
                val wanted = rows.mapNotNull { row -> tree.firstOrNull { it.fid == row.fid } }
                if (wanted.isEmpty()) {
                    appendStatus("分享内容已变化，请重新解析")
                    return@execute
                }
                appendStatus("转存 " + wanted.size + " 个文件...")
                val before = driveList(c, savePdirFid)
                saveEntries(c, pwdId, stoken, wanted, savePdirFid)
                val (mapping, created) = resolveSaved(c, wanted, before, savePdirFid)
                val items = wanted.mapNotNull { e -> mapping[e.fid]?.let { Pair(it, e) } }
                if (items.isEmpty()) {
                    appendStatus("转存失败")
                    return@execute
                }
                val urls = downloadUrls(c, items.map { it.first })
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    if (!keepSaved.isChecked && created.isNotEmpty()) deleteFiles(c, created)
                    return@execute
                }
                var ok = 0
                var fail = 0
                for ((newFid, e) in items) {
                    val u = urls[newFid]
                    if (u == null) {
                        fail++
                        appendStatus("跳过(无直链): " + e.name)
                        continue
                    }
                    appendStatus("开始: " + e.name)
                    if (downloadOne(c, u, rootDoc, e.name, 0)) {
                        ok++
                        appendStatus("完成: " + e.name)
                    } else {
                        fail++
                        appendStatus("失败: " + e.name)
                    }
                }
                if (!keepSaved.isChecked && created.isNotEmpty()) deleteFiles(c, created)
                appendStatus("下载完成: 成功 $ok 失败 $fail")
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    // ---------- HTTP ----------

    private fun cookie(): String = prefs.getString("cookie", "") ?: ""

    private fun get(url: String, cl: OkHttpClient, c: String? = null): String? {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        if (c != null) b.header("Cookie", c)
        cl.newCall(b.get().build()).execute().use { resp ->
            return resp.body?.string()
        }
    }

    private fun getJson(url: String, c: String?): JSONObject? {
        val body = get(url, client, c) ?: return null
        return try {
            JSONObject(body)
        } catch (e: Exception) {
            null
        }
    }

    private fun postJson(url: String, body: JSONObject, c: String?, extra: Map<String, String>): JSONObject? {
        val b = Request.Builder().url(url)
            .header("User-Agent", UA)
            .header("Content-Type", "application/json")
        if (c != null && c.isNotEmpty()) b.header("Cookie", c)
        for ((k, v) in extra) b.header(k, v)
        b.post(body.toString().toRequestBody("application/json".toMediaType()))
        client.newCall(b.build()).execute().use { resp ->
            val text = resp.body?.string() ?: return null
            return try {
                JSONObject(text)
            } catch (e: Exception) {
                null
            }
        }
    }

    private fun parseUrl(url: String): Triple<String, String, String>? {
        val m = Regex("pan\\.quark\\.cn/s/([0-9a-zA-Z]+)").find(url) ?: return null
        val pwdId = m.groupValues[1]
        val pm = Regex("[?&]pwd=([0-9a-zA-Z]+)").find(url)
        val passcode = pm?.groupValues?.get(1) ?: ""
        val fm = Regex("#/list/share/([0-9a-zA-Z]+)").find(url)
        val startFid = fm?.groupValues?.get(1) ?: "0"
        return Triple(pwdId, passcode, startFid)
    }

    private fun enc(s: String): String {
        return java.net.URLEncoder.encode(s, "UTF-8")
    }

    companion object {
        private val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) quark-cloud-drive/3.14.2 Chrome/112.0.5615.165 " +
                "Electron/24.1.3.8 Safari/537.36 Channel/pckk_other_ch"
    }

    class AcceptAllJar : CookieJar {
        private val store = LinkedHashMap<String, Cookie>()

        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (c in cookies) store[c.domain + "|" + c.name] = c
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val out = mutableListOf<Cookie>()
            for (c in store.values) {
                val d = c.domain.removePrefix(".")
                if (url.host == d || url.host.endsWith("." + d)) out.add(c)
            }
            return out
        }

        fun cookieString(): String = store.values.joinToString("; ") { it.name + "=" + it.value }
    }
}
