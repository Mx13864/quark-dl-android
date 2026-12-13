package com.example.quarkdl

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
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
    private var openQrUrl: String = ""

    private var driveFiles: MutableList<Array<Any>> = mutableListOf() // [fid, path, size]
    private var driveFid = "0"
    private var drivePath = ""
    private val driveStack = ArrayDeque<Pair<String, String>>()
    private var working = false

    private class ListRow(val text: String, val fid: String? = null, val name: String? = null,
                          val size: Long = 0, val onTap: (() -> Unit)? = null)
    private var currentRows: List<ListRow> = emptyList()
    private val selectedFids = mutableSetOf<String>()
    private var selectionMode = false
    private var listSource = ""
    private lateinit var selectionBar: LinearLayout
    private lateinit var selectionInfo: TextView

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
        buildUi()
        checkSavedSession()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun card(parent: LinearLayout): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable()
        bg.cornerRadius = dp(16).toFloat()
        bg.setColor(Color.WHITE)
        c.background = bg
        c.elevation = dp(1).toFloat()
        c.setPadding(dp(14), dp(14), dp(14), dp(14))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(12)
        c.layoutParams = lp
        parent.addView(c)
        return c
    }

    private fun sectionLabel(text: String): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextSize(12f)
        t.setTextColor(Color.parseColor("#94A3B8"))
        t.setTypeface(null, android.graphics.Typeface.BOLD)
        return t
    }

    private fun row(parent: LinearLayout): LinearLayout {
        val r = LinearLayout(this)
        r.orientation = LinearLayout.HORIZONTAL
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(8)
        r.layoutParams = lp
        parent.addView(r)
        return r
    }

    private fun rowBtn(parent: LinearLayout, label: String, filled: Boolean,
                       color: String = "#2563EB", onClick: () -> Unit) {
        val b = Button(this)
        b.text = label
        b.isAllCaps = false
        b.textSize = 13f
        val bg = GradientDrawable()
        bg.cornerRadius = dp(10).toFloat()
        if (filled) {
            bg.setColor(Color.parseColor(color))
            b.setTextColor(Color.WHITE)
        } else {
            bg.setColor(Color.WHITE)
            bg.setStroke(dp(1), Color.parseColor("#CBD5E1"))
            b.setTextColor(Color.parseColor("#334155"))
        }
        b.background = bg
        b.setPadding(dp(4), dp(8), dp(4), dp(8))
        b.minHeight = 0
        b.minimumHeight = 0
        b.stateListAnimator = null
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        lp.setMargins(dp(4), 0, dp(4), 0)
        b.layoutParams = lp
        b.setOnClickListener { onClick() }
        parent.addView(b)
    }

    private fun styleInput(e: EditText) {
        val bg = GradientDrawable()
        bg.cornerRadius = dp(10).toFloat()
        bg.setColor(Color.parseColor("#F8FAFC"))
        bg.setStroke(dp(1), Color.parseColor("#E2E8F0"))
        e.background = bg
        e.setPadding(dp(12), dp(10), dp(12), dp(10))
        e.setTextSize(14f)
    }

    private fun buildUi() {
        val root = ScrollView(this)
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.parseColor("#F1F5F9"))
        scrollRoot = root
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(18), dp(16), dp(24))
        root.addView(col)

        val title = TextView(this)
        title.text = "夸克网盘下载"
        title.setTextSize(24f)
        title.setTextColor(Color.parseColor("#0F172A"))
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        col.addView(title)
        val sub = TextView(this)
        sub.text = "扫码登录 · 分享解析 · 网盘浏览"
        sub.setTextSize(12f)
        sub.setTextColor(Color.parseColor("#64748B"))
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
        val row1 = row(actionCard)
        rowBtn(row1, "登录", true, "#2563EB") { doLogin() }
        rowBtn(row1, "解析", false) { doParse() }
        rowBtn(row1, "下载全部", true, "#16A34A") { doDownload() }

        val row2 = row(actionCard)
        rowBtn(row2, "用夸克App确认登录", true, "#4F46E5") {
            if (openQrUrl.isNotEmpty()) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(openQrUrl)))
                } catch (e: Exception) {
                    appendStatus("无法打开夸克: " + e.message)
                }
            }
        }
        rowBtn(row2, "退出登录", false) { doLogout() }

        val row3 = row(actionCard)
        rowBtn(row3, "我的网盘", true, "#0D9488") {
            driveFid = "0"
            drivePath = ""
            driveStack.clear()
            doDriveList()
        }
        rowBtn(row3, "返回上级", false) { goDriveUp() }
        rowBtn(row3, "设置目录", false) { pickDir() }

        keepSaved = CheckBox(this)
        keepSaved.text = "下载后保留网盘转存副本"
        keepSaved.setTextColor(Color.parseColor("#334155"))
        keepSaved.setTextSize(13f)
        keepSaved.setPadding(0, dp(6), 0, 0)
        actionCard.addView(keepSaved)

        qrImage = ImageView(this)
        qrImage.visibility = View.GONE
        qrImage.scaleType = ImageView.ScaleType.FIT_CENTER
        val qrBg = GradientDrawable()
        qrBg.cornerRadius = dp(16).toFloat()
        qrBg.setColor(Color.WHITE)
        qrImage.background = qrBg
        qrImage.setPadding(dp(12), dp(12), dp(12), dp(12))
        val qrLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380))
        qrLp.topMargin = dp(12)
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
        clearBtn.setTextColor(Color.parseColor("#2563EB"))
        clearBtn.setPadding(dp(12), 0, 0, 0)
        clearBtn.setOnClickListener { statusText.text = "" }
        statusHeader.addView(clearBtn)
        statusCard.addView(statusHeader)
        statusText = TextView(this)
        statusText.setTextSize(12f)
        statusText.setTextColor(Color.parseColor("#475569"))
        statusText.setPadding(0, dp(4), 0, 0)
        statusCard.addView(statusText)

        val filesCard = card(col)
        filesCard.addView(sectionLabel("文件列表"))
        selectionBar = LinearLayout(this)
        selectionBar.orientation = LinearLayout.HORIZONTAL
        selectionBar.visibility = View.GONE
        val selLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        selLp.topMargin = dp(8)
        selectionBar.layoutParams = selLp
        filesCard.addView(selectionBar)
        selectionInfo = TextView(this)
        selectionInfo.setTextSize(12f)
        selectionInfo.setTextColor(Color.parseColor("#334155"))
        selectionInfo.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        selectionBar.addView(selectionInfo)
        selectionBar.addView(smallBtn("下载所选", true, "#2563EB") { downloadSelected() })
        selectionBar.addView(smallBtn("取消", false, "#2563EB") { exitSelection() })
        filesBox = LinearLayout(this)
        filesBox.orientation = LinearLayout.VERTICAL
        val flLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        flLp.topMargin = dp(4)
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
            val t = TextView(this)
            val selectable = row.fid != null
            val checked = selectable && selectedFids.contains(row.fid)
            t.text = (if (selectionMode && selectable) (if (checked) "\u2611 " else "\u2610 ") else "") + row.text
            t.setTextSize(12.5f)
            t.typeface = android.graphics.Typeface.MONOSPACE
            t.setPadding(dp(6), dp(9), dp(6), dp(9))
            if (selectionMode && selectable && checked) {
                val bg = GradientDrawable()
                bg.cornerRadius = dp(8).toFloat()
                bg.setColor(Color.parseColor("#DBEAFE"))
                t.background = bg
            }
            if (selectionMode && selectable) {
                t.setTextColor(Color.parseColor("#1E3A8A"))
            } else if (row.onTap != null) {
                t.setTextColor(Color.parseColor("#2563EB"))
            } else {
                t.setTextColor(Color.parseColor("#334155"))
            }
            if (selectable) {
                t.setOnLongClickListener {
                    if (!selectionMode) {
                        selectionMode = true
                        selectedFids.clear()
                        selectedFids.add(row.fid!!)
                        updateSelectionBar()
                        rebuildRows()
                    } else {
                        toggleSelection(row.fid!!)
                    }
                    true
                }
                t.setOnClickListener {
                    if (selectionMode) toggleSelection(row.fid!!)
                    else row.onTap?.invoke()
                }
            } else if (row.onTap != null) {
                t.setOnClickListener { row.onTap?.invoke() }
            }
            filesBox.addView(t)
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

    private fun smallBtn(label: String, filled: Boolean, color: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = label
        b.isAllCaps = false
        b.textSize = 12f
        val bg = GradientDrawable()
        bg.cornerRadius = dp(8).toFloat()
        if (filled) {
            bg.setColor(Color.parseColor(color))
            b.setTextColor(Color.WHITE)
        } else {
            bg.setColor(Color.WHITE)
            bg.setStroke(dp(1), Color.parseColor("#CBD5E1"))
            b.setTextColor(Color.parseColor("#334155"))
        }
        b.background = bg
        b.stateListAnimator = null
        b.minHeight = 0
        b.minimumHeight = 0
        b.setPadding(dp(8), dp(6), dp(8), dp(6))
        b.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun downloadSelected() {
        val rows = currentRows.filter { it.fid != null && selectedFids.contains(it.fid) }
        if (rows.isEmpty()) return
        when (listSource) {
            "drive" -> downloadSelectedDrive(rows)
            "share" -> downloadSelectedShare(rows)
        }
    }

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
                rows.add(ListRow("== 我的网盘" + drivePath + " =="))
                if (items.isEmpty()) rows.add(ListRow("(空目录)"))
                for (it in items) {
                    val isDir = it.optBoolean("dir")
                    val name = it.optString("file_name")
                    val fid = it.optString("fid")
                    if (isDir) {
                        rows.add(ListRow("[目录] " + name, onTap = { enterDriveDir(fid, name) }))
                    } else {
                        val size = it.optLong("size")
                        rows.add(ListRow("\u2193 " + name + "  (" + fmtSize(size) + ")", fid, name, size,
                            onTap = { downloadDriveFile(fid, name, size) }))
                    }
                }
                listSource = "drive"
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

    private fun fmtSize(n: Long): String {
        if (n < 1024) return n.toString() + " B"
        val units = listOf("KB", "MB", "GB", "TB")
        var v = n / 1024.0
        var i = 0
        while (v >= 1024 && i < units.size - 1) {
            v /= 1024
            i += 1
        }
        return String.format(java.util.Locale.US, "%.1f %s", v, units[i])
    }

    private fun cookie(): String = prefs.getString("cookie", "") ?: ""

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
                if (r.optInt("status") == 50004002) break // 二维码过期，重新生成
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

    // ---------- 解析 ----------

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
                val (pwdId, passcode, startFid) = parseUrl(url) ?: return@execute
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
                    if (e.isDir) ListRow("[D] " + e.path)
                    else ListRow("    " + e.path, e.fid, e.name, 0,
                        onTap = { downloadShareFile(e.fid) })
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

    // ---------- 下载 ----------

    private fun doDownload() {
        val url = urlEdit.text.toString().trim()
        if (url.isEmpty()) {
            appendStatus("请先粘贴分享链接")
            return
        }
        val dirUri = prefs.getString("dir_uri", "")
        if (dirUri.isNullOrEmpty()) {
            appendStatus("请选择下载目录")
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

    private fun requireDownloadDir(): String? {
        val dirUri = prefs.getString("dir_uri", "") ?: ""
        if (dirUri.isEmpty()) {
            appendStatus("请先点「设置目录」选择保存位置")
            pickDir()
            return null
        }
        return dirUri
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
                val before = driveList(c, "0")
                saveEntries(c, pwdId, stoken, listOf(entry))
                val (mapping, created) = resolveSaved(c, listOf(entry), before)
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
                val before = driveList(c, "0")
                saveEntries(c, pwdId, stoken, wanted)
                val (mapping, created) = resolveSaved(c, wanted, before)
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

    private fun runDownload(url: String) {
        val c = cookie()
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
        val top = walkShare(pwdId, stoken, startFid, "")
        if (top.isEmpty()) {
            appendStatus("分享中没有文件")
            return
        }

        val before = driveList(c, "0")
        appendStatus("转存到网盘...")
        saveEntries(c, pwdId, stoken, top)
        val (mapping, created) = resolveSaved(c, top, before)

        driveFiles.clear()
        for (e in top) {
            val newFid = mapping[e.fid] ?: continue
            if (e.isDir) {
                driveFiles.addAll(walkDrive(c, newFid, e.name))
            } else {
                driveFiles.add(arrayOf(newFid, e.name, 0L, e.name))
            }
        }
        if (driveFiles.isEmpty()) {
            appendStatus("转存后未找到文件")
            return
        }
        appendStatus("共 " + driveFiles.size + " 个文件，获取直链...")
        val urls = downloadUrls(c, driveFiles.map { it[0] as String })

        val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(prefs.getString("dir_uri", "")!!))
        if (rootDoc == null || !rootDoc.canWrite()) {
            appendStatus("下载目录不可用，请重新选择")
            return
        }
        var ok = 0
        var fail = 0
        for (f in driveFiles) {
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
                appendStatus("完成 $ok/" + driveFiles.size + ": " + path)
            } else {
                fail++
                appendStatus("失败: " + path)
            }
        }

        if (!keepSaved.isChecked && created.isNotEmpty()) {
            deleteFiles(c, created)
            appendStatus("已清理网盘转存副本")
        } else if (!keepSaved.isChecked) {
            appendStatus("转存命中网盘已有副本，未新建，无需清理")
        }
        appendStatus("下载完成: 成功 $ok 失败 $fail")
    }

    private fun resolveSaved(c: String, entries: List<ShareEntry>, before: List<JSONObject>):
            Pair<MutableMap<String, String>, MutableSet<String>> {
        val after = driveList(c, "0")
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

    private fun saveEntries(c: String, pwdId: String, stoken: String, entries: List<ShareEntry>) {
        if (entries.isEmpty()) return
        val body = JSONObject()
            .put("fid_list", JSONArray(entries.map { it.fid }))
            .put("fid_token_list", JSONArray(entries.map { it.token }))
            .put("to_pdir_fid", "0")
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
                    return true // 已存在且大小一致，跳过
                }
                if (file != null && file.isFile) file.delete()
                file = doc.createFile("application/zip", name)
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

    private fun deleteFiles(c: String, fids: Set<String>) {
        try {
            postJson("https://drive-pc.quark.cn/1/clouddrive/file/delete?pr=ucpro&fr=pc",
                JSONObject().put("action_type", 2).put("filelist", JSONArray(fids.toList())).put("exclude_fids", JSONArray()),
                c, emptyMap())
        } catch (e: Exception) {
            appendStatus("清理转存失败: " + e.message)
        }
    }

    // ---------- HTTP ----------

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
