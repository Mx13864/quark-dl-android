package com.example.quarkdl

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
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
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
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
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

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
    private lateinit var progressText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var loginBadge: TextView
    private var openQrUrl = ""

    private var driveFid = "0"
    private var drivePath = ""
    private val driveStack = ArrayDeque<Pair<String, String>>()
    private var working = false

    private class PanCfg(
        val name: String,
        val api: String,
        val web: String,
        val pr: String,
        val ua: String,
        val cookieKey: String,
        val saveFidKey: String,
        val savePathKey: String,
        val extraQuery: String,
        val csrf: Boolean
    )

    private val panQuark = PanCfg(
        "夸克", "https://drive-pc.quark.cn", "https://pan.quark.cn", "ucpro",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) quark-cloud-drive/3.14.2 Chrome/112.0.5615.165 Electron/24.1.3.8 Safari/537.36 Channel/pckk_other_ch",
        "cookie", "save_fid", "save_path", "", false
    )
    private val panUc = PanCfg(
        "UC", "https://pc-api.uc.cn", "https://drive.uc.cn", "UCBrowser",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) uc-cloud-drive/2.5.20 Chrome/100.0.4896.160 Electron/18.3.5.4-b478491100 Safari/537.36 Channel/ucpan_other_ch",
        "cookie_uc", "save_fid_uc", "save_path_uc", "&sys=win32&ve=1.8.8", true
    )
    private val lanzouUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    private val panLanzou = PanCfg(
        "蓝奏", "https://pan.lanzouo.com", "https://pan.lanzouo.com", "ucpro", lanzouUa,
        "cookie_lanzou", "save_fid_lanzou", "save_path_lanzou", "", false
    )
    private val xlUa = "Mozilla/5.0 (Linux; Android 12; Pixel 5) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    private val desktopUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    private val XL_CLIENT_ID = "Xp6vsxz_7IYVw2BB"
    private val XL_CLIENT_SECRET = "Xp6vsy4tN9toTVdMSpomVdXpRmES"
    private val XL_APP_VERSION = "8.31.0.9726"
    private val XL_PKG = "com.xunlei.downloadprovider"
    private val XL_DEVICE_SALT = "4034a062aaa22f906fca4fefe9fb3a3021"
    private val XL_SMS_UA = "android-ok-http-client/xl-acc-sdk/version-5.0.12.512000"
    private val XL_APP_UA = "ANDROID-com.xunlei.downloadprovider/8.31.0.9726 netWorkType/5G appid/40 deviceName/Xiaomi_M2004j7ac deviceModel/M2004J7AC OSVersion/12 protocolVersion/301 platformVersion/10 sdkVersion/512000 Oauth2Client/0.9 (Linux 4_14_186-perf-gddfs8vbb238b) (JAVA 0)"
    private val XL_SALTS = arrayOf(
        "9uJNVj/wLmdwKrJaVj/omlQ", "Oz64Lp0GigmChHMf/6TNfxx7O9PyopcczMsnf",
        "Eb+L7Ce+Ej48u", "jKY0", "ASr0zCl6v8W4aidjPK5KHd1Lq3t+vBFf41dqv5+fnOd",
        "wQlozdg6r1qxh0eRmt3QgNXOvSZO6q/GXK", "gmirk+ciAvIgA/cxUUCema47jr/YToixTT+Q6O",
        "5IiCoM9B1/788ntB", "P07JH0h6qoM6TSUAK2aL9T5s2QBVeY9JWvalf", "+oK0AN"
    )
    private var xlCreditKey = ""
    private var xlSmsToken = ""
    private var xlPendingMobile = ""
    private var xlUserId = ""
    private val panXunlei = PanCfg(
        "迅雷", "https://api-pan.xunlei.com", "https://pan.xunlei.com", "ucpro", xlUa,
        "cookie_xl", "save_fid_xl", "save_path_xl", "", false
    )
    private var pan = panQuark
    private lateinit var panQuarkChip: Button
    private lateinit var panUcChip: Button
    private lateinit var panLanzouChip: Button
    private lateinit var panXlChip: Button
    private var lanzouUrl = ""
    private var lanzouName = ""
    private var lanzouSize = 0L
    private var lanzouShareUrl = ""
    private var dlUa = ""
    private var dlReferer = ""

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
        val isHeader: Boolean = false,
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

    private val chunkPool = Executors.newFixedThreadPool(8)
    private val rangeGate = RangeGate()
    private var lastProgMs = 0L
    private var lastProgBytes = 0L
    private var lastProgLabel = ""

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .addNetworkInterceptor(CookieRefreshInterceptor())
        .build()

    private inner class CookieRefreshInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val resp = chain.proceed(chain.request())
            try {
                val updates = HashMap<String, String>()
                for (h in resp.headers.values("Set-Cookie")) {
                    val kv = h.substringBefore(';')
                    val idx = kv.indexOf('=')
                    if (idx > 0) updates[kv.substring(0, idx).trim()] = kv.substring(idx + 1).trim()
                }
                if (updates.isNotEmpty()) mergeCookie(updates)
            } catch (_: Exception) {
            }
            return resp
        }
    }

    private fun mergeCookie(updates: Map<String, String>) {
        if (pan === panXunlei || pan === panLanzou) return
        val cur = prefs.getString(pan.cookieKey, "") ?: ""
        if (cur.isEmpty() || updates.isEmpty()) return
        val map = LinkedHashMap<String, String>()
        for (p in cur.split("; ")) {
            val idx = p.indexOf('=')
            if (idx > 0) map[p.substring(0, idx)] = p.substring(idx + 1)
        }
        var changed = false
        for ((k, v) in updates) {
            if (v.isEmpty()) continue
            if (map[k] != v) {
                map[k] = v
                changed = true
            }
        }
        if (changed) {
            prefs.edit().putString(pan.cookieKey, map.entries.joinToString("; ") { it.key + "=" + it.value }).apply()
        }
    }

    private fun refreshPuus(c: String) {
        if (c.isEmpty()) return
        try {
            getJson(pan.api + "/1/clouddrive/config?" + q(), c)
        } catch (_: Exception) {
        }
    }

    private val loginClient = OkHttpClient.Builder()
        .cookieJar(AcceptAllJar())
        .followRedirects(true)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("quarkdl", MODE_PRIVATE)
        pan = when (prefs.getString("provider", "夸克") ?: "夸克") {
            "UC" -> panUc
            "蓝奏" -> panLanzou
            "迅雷" -> panXunlei
            else -> panQuark
        }
        savePdirFid = prefs.getString(pan.saveFidKey, "0") ?: "0"
        savePdirPath = prefs.getString(pan.savePathKey, "") ?: ""
        buildUi()
        checkSavedSession()
    }

    // ---------- 基础样式 ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun card(parent: LinearLayout): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        val bg = GradientDrawable()
        bg.cornerRadius = dp(16).toFloat()
        bg.setColor(Color.WHITE)
        c.background = bg
        c.setPadding(dp(16), dp(14), dp(16), dp(14))
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.topMargin = dp(10)
        c.layoutParams = lp
        parent.addView(c)
        return c
    }

    private fun sectionLabel(text: String): TextView {
        val t = TextView(this)
        t.text = text
        t.setTextSize(13f)
        t.setTextColor(Color.parseColor("#8A8A8E"))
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
        bg.cornerRadius = dp(14).toFloat()
        if (filled) {
            bg.setColor(Color.parseColor("#3482FF"))
            b.setTextColor(Color.WHITE)
        } else {
            bg.setColor(Color.parseColor("#F2F3F7"))
            b.setTextColor(Color.parseColor("#1B1B1F"))
        }
        b.background = bg
        b.setPadding(dp(4), dp(10), dp(4), dp(10))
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
        bg.cornerRadius = dp(10).toFloat()
        if (filled) {
            bg.setColor(Color.parseColor("#3482FF"))
            b.setTextColor(Color.WHITE)
        } else {
            bg.setColor(Color.parseColor("#F2F3F7"))
            b.setTextColor(Color.parseColor("#1B1B1F"))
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
        bg.cornerRadius = dp(12).toFloat()
        bg.setColor(Color.parseColor("#F2F3F7"))
        e.background = bg
        e.setPadding(dp(12), dp(10), dp(12), dp(10))
        e.setTextSize(14f)
    }

    private fun setLoginBadge(ok: Boolean) {
        val p = pan
        ui.post {
            val bg = GradientDrawable()
            bg.cornerRadius = dp(20).toFloat()
            if (p === panLanzou) {
                bg.setColor(Color.parseColor("#E8F1FF"))
                loginBadge.setTextColor(Color.parseColor("#3482FF"))
                loginBadge.text = "免登录"
                loginBadge.background = bg
                return@post
            }
            if (ok) {
                bg.setColor(Color.parseColor("#E6F7EC"))
                loginBadge.setTextColor(Color.parseColor("#2FB457"))
                loginBadge.text = "已登录"
            } else {
                bg.setColor(Color.parseColor("#F2F3F7"))
                loginBadge.setTextColor(Color.parseColor("#8A8A8E"))
                loginBadge.text = "未登录"
            }
            loginBadge.background = bg
        }
    }

    private fun pasteFromClipboard() {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val txt = cm.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""
            if (txt.isNotEmpty()) urlEdit.setText(txt) else appendStatus("剪贴板为空")
        } catch (e: Exception) {
            appendStatus("读取剪贴板失败: " + e.message)
        }
    }

    private fun buildUi() {
        val root = ScrollView(this)
        root.fitsSystemWindows = true
        root.setBackgroundColor(Color.parseColor("#F5F5F7"))
        scrollRoot = root
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(14), dp(14), dp(14), dp(24))
        root.addView(col)

        // 头栏：Logo + 标题 + 登录状态
        val header = LinearLayout(this)
        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = android.view.Gravity.CENTER_VERTICAL
        col.addView(header)
        val logo = TextView(this)
        logo.text = "夸"
        logo.setTextSize(20f)
        logo.setTextColor(Color.WHITE)
        logo.setTypeface(null, android.graphics.Typeface.BOLD)
        logo.gravity = android.view.Gravity.CENTER
        val logoBg = GradientDrawable()
        logoBg.cornerRadius = dp(14).toFloat()
        logoBg.setColor(Color.parseColor("#3482FF"))
        logo.background = logoBg
        logo.layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        header.addView(logo)
        val titles = LinearLayout(this)
        titles.orientation = LinearLayout.VERTICAL
        val tLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        tLp.leftMargin = dp(10)
        titles.layoutParams = tLp
        header.addView(titles)
        val title = TextView(this)
        title.text = "夸克网盘"
        title.setTextSize(22f)
        title.setTextColor(Color.parseColor("#1B1B1F"))
        title.setTypeface(null, android.graphics.Typeface.BOLD)
        titles.addView(title)
        val sub = TextView(this)
        sub.text = "分享下载 · 网盘管理"
        sub.setTextSize(11f)
        sub.setTextColor(Color.parseColor("#8A8A8E"))
        titles.addView(sub)
        loginBadge = TextView(this)
        loginBadge.text = "未登录"
        loginBadge.setTextSize(11f)
        loginBadge.setPadding(dp(10), dp(4), dp(10), dp(4))
        header.addView(loginBadge)

        val panRow = LinearLayout(this)
        panRow.orientation = LinearLayout.HORIZONTAL
        val panRowBg = GradientDrawable()
        panRowBg.cornerRadius = dp(18).toFloat()
        panRowBg.setColor(Color.parseColor("#ECEDF2"))
        panRow.background = panRowBg
        panRow.setPadding(dp(3), dp(3), dp(3), dp(3))
        val panLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        panLp.topMargin = dp(12)
        panRow.layoutParams = panLp
        col.addView(panRow)
        panQuarkChip = Button(this)
        panQuarkChip.text = "夸克网盘"
        panQuarkChip.setOnClickListener { switchPan(panQuark) }
        panRow.addView(panQuarkChip)
        panUcChip = Button(this)
        panUcChip.text = "UC 网盘"
        panUcChip.setOnClickListener { switchPan(panUc) }
        val ucLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        ucLp.leftMargin = dp(8)
        panUcChip.layoutParams = ucLp
        panRow.addView(panUcChip)
        panLanzouChip = Button(this)
        panLanzouChip.text = "蓝奏云"
        panLanzouChip.setOnClickListener { switchPan(panLanzou) }
        val lzLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lzLp.leftMargin = dp(8)
        panLanzouChip.layoutParams = lzLp
        panRow.addView(panLanzouChip)
        panXlChip = Button(this)
        panXlChip.text = "迅雷"
        panXlChip.setOnClickListener { switchPan(panXunlei) }
        val xlLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        xlLp.leftMargin = dp(8)
        panXlChip.layoutParams = xlLp
        panRow.addView(panXlChip)

        // 分享链接
        val inputCard = card(col)
        inputCard.addView(sectionLabel("🔗 分享链接"))
        val urlRow = LinearLayout(this)
        urlRow.orientation = LinearLayout.HORIZONTAL
        urlRow.gravity = android.view.Gravity.CENTER_VERTICAL
        val urlLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        urlLp.topMargin = dp(8)
        urlRow.layoutParams = urlLp
        inputCard.addView(urlRow)
        urlEdit = EditText(this)
        urlEdit.hint = "https://pan.quark.cn/s/xxx"
        urlEdit.isSingleLine = true
        styleInput(urlEdit)
        urlRow.addView(urlEdit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val pasteBtn = smallBtn("粘贴", false) { pasteFromClipboard() }
        val pasteLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pasteLp.leftMargin = dp(8)
        pasteBtn.layoutParams = pasteLp
        urlRow.addView(pasteBtn)
        pwdEdit = EditText(this)
        pwdEdit.hint = "提取码（链接带 ?pwd= 时可留空）"
        pwdEdit.isSingleLine = true
        styleInput(pwdEdit)
        val pwdLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pwdLp.topMargin = dp(8)
        pwdEdit.layoutParams = pwdLp
        inputCard.addView(pwdEdit)

        // 操作
        val actionCard = card(col)
        actionCard.addView(sectionLabel("分享"))
        val r1 = row(actionCard)
        rowBtn(r1, "解析", true) { doParse() }
        rowBtn(r1, "下载全部", true) { doDownload() }
        val r2 = row(actionCard)
        rowBtn(r2, "登录", true) { doLogin() }
        rowBtn(r2, "退出登录", false) { doLogout() }
        rowBtn(r2, "用夸克App确认", false) {
            if (openQrUrl.isNotEmpty()) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(openQrUrl)))
                } catch (e: Exception) {
                    appendStatus("无法打开夸克: " + e.message)
                }
            }
        }
        val netLabel = sectionLabel("网盘")
        val netLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        netLp.topMargin = dp(8)
        netLabel.layoutParams = netLp
        actionCard.addView(netLabel)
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
        val r4 = row(actionCard)
        rowBtn(r4, "新建文件夹", false) { promptMkdir() }
        rowBtn(r4, "转存位置", false) { startPickSaveDir() }
        rowBtn(r4, "下载目录", false) { pickDir() }

        keepSaved = CheckBox(this)
        keepSaved.text = "下载后保留网盘转存副本"
        keepSaved.setTextColor(Color.parseColor("#1B1B1F"))
        keepSaved.setTextSize(13f)
        keepSaved.setPadding(0, dp(6), 0, 0)
        actionCard.addView(keepSaved)

        // 二维码
        qrImage = ImageView(this)
        qrImage.visibility = View.GONE
        qrImage.scaleType = ImageView.ScaleType.FIT_CENTER
        val qrBg = GradientDrawable()
        qrBg.cornerRadius = dp(12).toFloat()
        qrBg.setColor(Color.WHITE)
        qrBg.setStroke(dp(1), Color.parseColor("#EDEDF0"))
        qrImage.background = qrBg
        qrImage.setPadding(dp(12), dp(12), dp(12), dp(12))
        val qrLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380))
        qrLp.topMargin = dp(10)
        qrImage.layoutParams = qrLp
        col.addView(qrImage)

        // 状态日志
        val statusCard = card(col)
        val statusHeader = LinearLayout(this)
        statusHeader.orientation = LinearLayout.HORIZONTAL
        statusHeader.addView(sectionLabel("🧾 状态日志"))
        val headerSpacer = View(this)
        headerSpacer.layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        statusHeader.addView(headerSpacer)
        val clearBtn = TextView(this)
        clearBtn.text = "清空"
        clearBtn.setTextSize(12f)
        clearBtn.setTextColor(Color.parseColor("#3482FF"))
        clearBtn.setPadding(dp(12), 0, 0, 0)
        clearBtn.setOnClickListener { statusText.text = "" }
        statusHeader.addView(clearBtn)
        statusCard.addView(statusHeader)
        statusText = TextView(this)
        statusText.setTextSize(12f)
        statusText.setTextColor(Color.parseColor("#5A5A5E"))
        statusText.setPadding(0, dp(4), 0, 0)
        statusCard.addView(statusText)

        // 文件列表
        val filesCard = card(col)
        filesCard.addView(sectionLabel("📃 文件列表"))

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        progressBar.max = 100
        progressBar.progressTintList = ColorStateList.valueOf(Color.parseColor("#3482FF"))
        progressBar.visibility = View.GONE
        val pbLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pbLp.topMargin = dp(6)
        progressBar.layoutParams = pbLp
        filesCard.addView(progressBar)

        progressText = TextView(this)
        progressText.setTextSize(12f)
        progressText.setTextColor(Color.parseColor("#3482FF"))
        progressText.visibility = View.GONE
        val prLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        prLp.topMargin = dp(2)
        progressText.layoutParams = prLp
        filesCard.addView(progressText)

        pickBar = LinearLayout(this)
        pickBar.orientation = LinearLayout.VERTICAL
        pickBar.visibility = View.GONE
        val pickLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pickLp.topMargin = dp(8)
        pickBar.layoutParams = pickLp
        filesCard.addView(pickBar)
        pickInfo = TextView(this)
        pickInfo.setTextSize(12f)
        pickInfo.setTextColor(Color.parseColor("#5A5A5E"))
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
        selectionInfo.setTextColor(Color.parseColor("#5A5A5E"))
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

        val footer = TextView(this)
        footer.text = "接口来自夸克网页端 · 仅供个人学习使用"
        footer.setTextSize(10f)
        footer.setTextColor(Color.parseColor("#B5B5BA"))
        footer.gravity = android.view.Gravity.CENTER
        val footerLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        footerLp.topMargin = dp(16)
        footer.layoutParams = footerLp
        col.addView(footer)

        updatePanChips()
        setLoginBadge(false)
        setContentView(root)
    }

    private fun appendStatus(msg: String) {
        ui.post {
            statusText.append(msg + "\n")
            scrollRoot.post { scrollRoot.fullScroll(View.FOCUS_DOWN) }
        }
    }

    // ---------- 列表渲染 ----------

    private fun renderList(rows: List<ListRow>) {        ui.post {
            currentRows = rows
            selectionMode = false
            selectedFids.clear()
            selectionBar.visibility = View.GONE
            rebuildRows()
        }
    }

    private fun rebuildRows() {
        filesBox.removeAllViews()
        if (currentRows.isEmpty()) {
            val hint = TextView(this)
            hint.text = "暂无内容：粘贴分享链接后点「解析」，或点「我的网盘」"
            hint.setTextSize(12f)
            hint.setTextColor(Color.parseColor("#8A8A8E"))
            hint.setPadding(dp(4), dp(14), dp(4), dp(14))
            filesBox.addView(hint)
            return
        }
        for (row in currentRows) {
            if (row.isHeader) {
                val cap = TextView(this)
                cap.text = row.title
                cap.setTextSize(12f)
                cap.setTextColor(Color.parseColor("#8A8A8E"))
                cap.setPadding(dp(4), dp(6), dp(4), dp(8))
                filesBox.addView(cap)
                continue
            }
            val selectable = row.fid != null && !pickSaveMode
            val checked = row.fid != null && selectedFids.contains(row.fid)
            val line = LinearLayout(this)
            line.orientation = LinearLayout.HORIZONTAL
            line.setPadding(dp(8), dp(8), dp(8), dp(8))
            line.gravity = android.view.Gravity.CENTER_VERTICAL
            if (selectionMode && checked) {
                val bg = GradientDrawable()
                bg.cornerRadius = dp(8).toFloat()
                bg.setColor(Color.parseColor("#E8F1FF"))
                line.background = bg
            }
            if (selectionMode && row.fid != null) {
                val cb = TextView(this)
                cb.text = if (checked) "\u2611" else "\u2610"
                cb.setTextSize(16f)
                cb.setTextColor(Color.parseColor("#3482FF"))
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
            t1.setTextSize(15f)
            t1.isSingleLine = true
            t1.ellipsize = TextUtils.TruncateAt.END
            t1.setTextColor(Color.parseColor(if (row.onTap != null) "#3482FF" else "#1B1B1F"))
            texts.addView(t1)
            if (row.meta.isNotEmpty()) {
                val t2 = TextView(this)
                t2.text = row.meta
                t2.setTextSize(12f)
                t2.isSingleLine = true
                t2.ellipsize = TextUtils.TruncateAt.END
                t2.setTextColor(Color.parseColor("#8A8A8E"))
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
            div.setBackgroundColor(Color.parseColor("#EDEDF0"))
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
        if (pan === panXunlei) {
            appendStatus("迅雷暂不支持网盘浏览，请使用分享下载")
            return
        }
        if (pan === panLanzou) {
            appendStatus("蓝奏云免登录下载分享，无需网盘浏览；请直接粘贴分享链接")
            return
        }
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
                rows.add(ListRow(header, isHeader = true))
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
        if (pan === panXunlei) {
            appendStatus("迅雷临时转存目录固定为「XLD转存」")
            return
        }
        if (pan === panLanzou) {
            appendStatus("蓝奏云无需设置转存目录")
            return
        }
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
        prefs.edit().putString(pan.saveFidKey, savePdirFid).putString(pan.savePathKey, savePdirPath).apply()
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
        if (pan === panXunlei) {
            appendStatus("迅雷暂不支持网盘管理")
            return
        }
        if (pan === panLanzou) {
            appendStatus("蓝奏云不支持网盘管理")
            return
        }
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
                val r = postJson(pan.api + "/1/clouddrive/file?" + q(),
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
                val r = postJson(pan.api + "/1/clouddrive/file/rename?" + q(),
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
        if (pan === panLanzou) {
            appendStatus("蓝奏云分享下载免登录，直接粘贴链接解析即可")
            return
        }
        if (working) return
        if (pan === panUc) {
            ucWebLogin()
            return
        }
        if (pan === panXunlei) {
            xlSmsLoginDialog()
            return
        }
        working = true
        pool.execute {
            try {
                qrLoginFlow()
            } finally {
                working = false
            }
        }
    }

    private fun loginWebClient(): WebViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
            val u = request.url.toString()
            return !(u.startsWith("http://") || u.startsWith("https://"))
        }

        override fun onPageFinished(view: WebView, url: String) {
            // 页面自带的 user-scalable=no 会禁用双指缩放，这里覆盖回可缩放
            view.evaluateJavascript(
                "(function(){var c='width=device-width, initial-scale=1, maximum-scale=4, user-scalable=yes';var m=document.querySelector('meta[name=\"viewport\"]');if(m){m.setAttribute('content',c);}else{var n=document.createElement('meta');n.name='viewport';n.content=c;document.head.appendChild(n);}})()",
                null
            )
        }
    }

    private fun ucWebLogin() {
        val web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.loadWithOverviewMode = true
        web.settings.useWideViewPort = true
        web.settings.userAgentString = desktopUa
        web.settings.setSupportZoom(true)
        web.settings.builtInZoomControls = true
        web.settings.displayZoomControls = false
        web.minimumHeight = dp(480)
        web.webViewClient = loginWebClient()
        CookieManager.getInstance().setAcceptCookie(true)
        web.loadUrl(pan.web + "/")
        val dlg = AlertDialog.Builder(this)
            .setTitle("登录 UC 网盘")
            .setView(web)
            .setPositiveButton("完成", null)
            .setNegativeButton("取消", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                pool.execute {
                    val c = CookieManager.getInstance().getCookie(pan.web) ?: ""
                    if (!c.contains("__puus") && !c.contains("__pus")) {
                        appendStatus("未检测到 UC 登录态，请先在页面中完成登录")
                        return@execute
                    }
                    prefs.edit().putString(pan.cookieKey, c).apply()
                    try {
                        getJson(pan.api + "/1/clouddrive/config?" + q(), c)
                    } catch (_: Exception) {
                    }
                    val ok = try {
                        val r = getJson(pan.api + "/1/clouddrive/member?" + q() + "&fetch_subscribe=true", c)
                        r != null && r.optInt("status") == 200
                    } catch (e: Exception) {
                        false
                    }
                    setLoginBadge(ok)
                    appendStatus(if (ok) "UC 登录成功" else "UC 登录态校验失败，请重试")
                    if (ok) ui.post { dlg.dismiss() }
                }
            }
        }
        appendStatus("在页面中登录 UC 账号，完成后点「完成」")
        dlg.show()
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
                    setLoginBadge(true)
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
            prefs.edit().putString(pan.cookieKey, c).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun doLogout() {
        if (pan === panLanzou) {
            appendStatus("蓝奏云免登录，无需退出")
            return
        }
        if (pan === panXunlei) {
            prefs.edit().remove("cookie_xl").apply()
            setLoginBadge(false)
            appendStatus("已退出迅雷登录")
            return
        }
        val c = cookie()
        pool.execute {
            if (c.isNotEmpty() && pan === panQuark) {
                try {
                    get("https://pan.quark.cn/account/logout?callback=" + enc("https://pan.quark.cn"), client, c)
                } catch (_: Exception) {
                }
            }
            prefs.edit().remove(pan.cookieKey).apply()
            setLoginBadge(false)
            appendStatus("已退出登录")
        }
    }

    private fun checkSavedSession() {
        if (pan === panXunlei) {
            if (prefs.getString("cookie_xl", "").isNullOrEmpty()) {
                setLoginBadge(false)
                return
            }
            pool.execute {
                val ok = xlValid()
                setLoginBadge(ok)
                appendStatus(if (ok) "迅雷已登录" else "迅雷未登录或会话失效，请重新登录")
            }
            return
        }
        val c = cookie()
        if (c.isEmpty()) {
            setLoginBadge(false)
            return
        }
        pool.execute {
            val ok = try {
                val r = getJson(pan.api + "/1/clouddrive/member?" + q() + "&fetch_subscribe=true", c)
                r != null && r.optInt("status") == 200
            } catch (e: Exception) {
                false
            }
            setLoginBadge(ok)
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
        detectPan(url)
        if (pan === panLanzou) {
            doLanzouParse(url)
            return
        }
        if (pan === panXunlei) {
            xlParse(url)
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
                val r = postJson(pan.api + "/1/clouddrive/share/sharepage/token",
                    JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), cookie(),
                    originHeaders(pwdId))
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

    private data class ShareEntry(val fid: String, val token: String, val name: String, val isDir: Boolean, val path: String, val size: Long = 0)

    private fun walkShare(pwdId: String, stoken: String, pdirFid: String, rel: String): List<ShareEntry> {
        val out = mutableListOf<ShareEntry>()
        var page = 1
        while (true) {
            val url = pan.api + "/1/clouddrive/share/sharepage/detail?pwd_id=" + java.net.URLEncoder.encode(pwdId, "UTF-8") +
                "&stoken=" + java.net.URLEncoder.encode(stoken, "UTF-8") +
                "&pdir_fid=" + java.net.URLEncoder.encode(pdirFid, "UTF-8") +
                "&force=0&_page=" + page + "&_size=100&_fetch_total=1&_sort=file_type:asc,file_name:asc&ver=2"
            val r = getJson(url, cookie()) ?: return out
            val data = r.optJSONObject("data") ?: return out
            val items = data.optJSONArray("list") ?: JSONArray()
            val total = data.optJSONObject("metadata")?.optInt("_total") ?: items.length()
            for (i in 0 until items.length()) {
                val it = items.optJSONObject(i) ?: continue
                val isDir = it.optBoolean("dir")
                val path = if (rel.isEmpty()) it.optString("file_name") else rel + "/" + it.optString("file_name")
                out.add(ShareEntry(it.optString("fid"), it.optString("share_fid_token"), it.optString("file_name"), isDir, path, it.optLong("size")))
                if (isDir) out.addAll(walkShare(pwdId, stoken, it.optString("fid"), path))
            }
            if (page * 100 >= total) break
            page += 1
        }
        return out
    }

    /** 免转存直链：直接带 fids_token/pwd_id/stoken 调 file/download，多入口择优（参考 GeZi） */
    private fun shareDirectUrls(c: String, pwdId: String, stoken: String, items: List<ShareEntry>): Map<String, String> {
        val out = HashMap<String, String>()
        var i = 0
        while (i < items.size) {
            val batch = items.subList(i, minOf(i + 50, items.size))
            var got = false
            for (qv in listOf("entry=ft&" + q(), q(), "pr=" + pan.pr + "&fr=android&uc_param_str=" + pan.extraQuery)) {
                try {
                    val body = JSONObject()
                        .put("fids", JSONArray(batch.map { it.fid }))
                        .put("fids_token", JSONArray(batch.map { it.token }))
                        .put("pwd_id", pwdId)
                        .put("stoken", stoken)
                    val r = postJson(pan.api + "/1/clouddrive/file/download?" + qv, body, c, emptyMap())
                    val list = r?.optJSONArray("data") ?: continue
                    val map = HashMap<String, String>()
                    for (j in 0 until list.length()) {
                        val f = list.optJSONObject(j) ?: continue
                        val fid = f.optString("fid")
                        val u = f.optString("download_url")
                        if (fid.isNotEmpty() && u.isNotEmpty()) map[fid] = u
                    }
                    if (map.isNotEmpty()) {
                        out.putAll(map)
                        got = true
                        break
                    }
                } catch (_: Exception) {
                }
            }
            if (!got) return out
            i += 50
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
        val params = q() + "&app=clouddrive&__dt=" +
                (System.currentTimeMillis() % 240000 + 60000) + "&__t=" + (System.currentTimeMillis() / 1000)
        val r = postJson(pan.api + "/1/clouddrive/share/sharepage/save?" + params, body, c,
            originHeaders(pwdId))
        val data = r?.optJSONObject("data") ?: return
        val taskId = data.optString("task_id")
        if (!data.optBoolean("task_sync") && taskId.isNotEmpty()) {
            var retry = 0
            while (true) {
                Thread.sleep(1000)
                val t = getJson(pan.api + "/1/clouddrive/task?" + q() + "&task_id=" +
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
        val url = pan.api + "/1/clouddrive/file/sort?" + q() +
                "&pdir_fid=" + java.net.URLEncoder.encode(pdirFid, "UTF-8") +
                "&_page=" + page + "&_size=100&_fetch_total=1&_sort=file_type:asc,file_name:asc"
        val r = getJson(url, c) ?: return emptyList()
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
            val r = postJson(pan.api + "/1/clouddrive/file/download?" + q(),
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

    private class RangeGate {
        private var count = 0
        private var firstMs = 0L

        fun reset() {
            synchronized(this) {
                count = 0
                firstMs = 0
            }
        }

        /** true = 窗口内已超容忍次数（3次），应回退单流 */
        fun observe(): Boolean {
            synchronized(this) {
                val now = System.currentTimeMillis()
                if (count == 0 || now - firstMs > 60_000) {
                    count = 0
                    firstMs = now
                }
                count++
                return count > 3
            }
        }
    }

    private fun updateProgress(label: String, done: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (label != lastProgLabel) {
            lastProgLabel = label
            lastProgMs = 0
            lastProgBytes = 0
        }
        if (total > 0 && done < total && now - lastProgMs < 400) return
        val speed = if (lastProgMs > 0 && now > lastProgMs) (done - lastProgBytes) * 1000 / (now - lastProgMs) else 0
        lastProgMs = now
        lastProgBytes = done
        val pct = if (total > 0) done * 100 / total else -1
        val text = label + "  " + (if (pct >= 0) "$pct%  " else "") + fmtSize(done) +
                (if (total > 0) "/" + fmtSize(total) else "") +
                (if (speed > 0) "  " + fmtSize(speed) + "/s" else "")
        ui.post {
            progressText.visibility = View.VISIBLE
            progressText.text = text
            progressBar.visibility = View.VISIBLE
            if (total > 0) {
                progressBar.isIndeterminate = false
                progressBar.max = 100
                progressBar.progress = (done * 100 / total).toInt().coerceIn(0, 100)
            } else {
                progressBar.isIndeterminate = true
            }
        }
    }

    private fun hideProgress() {
        ui.post {
            progressText.text = ""
            progressText.visibility = View.GONE
            progressBar.visibility = View.GONE
        }
    }

    private fun buildGet(url: String, c: String, range: String? = null): Request {
        val ua = if (dlUa.isNotEmpty()) dlUa else pan.ua
        val ref = if (dlReferer.isNotEmpty()) dlReferer else pan.web + "/"
        val b = Request.Builder().url(url)
            .header("User-Agent", ua)
            .header("Referer", ref)
        if (c.isNotEmpty()) b.header("Cookie", c)
        if (range != null) b.header("Range", range)
        return b.get().build()
    }

    private fun downloadOne(c: String, urlProvider: () -> String?, rootDoc: DocumentFile, path: String, expectSize: Long): Boolean {
        val uri: Uri
        try {
            var doc = rootDoc
            val parts = path.split("/")
            for (i in 0 until parts.size - 1) {
                val dirName = parts[i]
                var child = doc.findFile(dirName)
                if (child == null || !child.isDirectory) child = doc.createDirectory(dirName)
                doc = child ?: throw RuntimeException("无法创建目录: " + dirName)
            }
            val name = parts.last()
            var file = doc.findFile(name)
            if (file != null && file.isFile && file.length() == expectSize && expectSize > 0) {
                return true
            }
            if (file != null && file.isFile) file.delete()
            file = doc.createFile("application/octet-stream", name)
                ?: throw RuntimeException("无法创建文件: " + name)
            uri = file.uri
        } catch (e: Exception) {
            appendStatus("下载失败: " + path + " (" + e.message + ")")
            return false
        }
        rangeGate.reset()
        val useMulti = expectSize >= 8L * 1024 * 1024 && cacheDir.usableSpace > expectSize + 64L * 1024 * 1024
        if (useMulti) {
            if (downloadMulti(c, urlProvider, uri, expectSize, path)) {
                hideProgress()
                return true
            }
            appendStatus("分片下载未完成，回退单线程: " + path)
        }
        val ok = downloadSingle(c, urlProvider, uri, expectSize, path)
        hideProgress()
        return ok
    }

    private fun downloadSingle(c: String, urlProvider: () -> String?, uri: Uri, expectSize: Long, label: String): Boolean {
        repeat(2) { attempt ->
            try {
                var u = urlProvider() ?: throw RuntimeException("直链获取失败")
                var refreshed = false
                while (true) {
                    val resp = client.newCall(buildGet(u, c)).execute()
                    if (resp.code == 401 || resp.code == 403 || resp.code == 412) {
                        resp.close()
                        if (!refreshed) {
                            refreshed = true
                            u = urlProvider() ?: throw RuntimeException("刷新直链失败")
                            continue
                        }
                        throw RuntimeException("HTTP " + resp.code)
                    }
                    resp.use { r ->
                        if (!r.isSuccessful) throw RuntimeException("HTTP " + r.code)
                        val input = r.body?.byteStream() ?: throw RuntimeException("空响应")
                        val total = if (expectSize > 0) expectSize else (r.body?.contentLength() ?: -1)
                        var done = 0L
                        contentResolver.openOutputStream(uri)?.use { out ->
                            val buf = ByteArray(65536)
                            var n: Int
                            while (input.read(buf).also { n = it } != -1) {
                                out.write(buf, 0, n)
                                done += n
                                updateProgress(label, done, total)
                            }
                        } ?: throw RuntimeException("无法写入")
                    }
                    val got = DocumentFile.fromSingleUri(this, uri)?.length() ?: -1
                    if (expectSize > 0 && got != expectSize) throw RuntimeException("大小不符")
                    return true
                }
            } catch (e: Exception) {
                if (attempt == 0) {
                    appendStatus("重试: " + label + " (" + e.message + ")")
                    Thread.sleep(1500)
                } else {
                    appendStatus("下载失败: " + label + " (" + e.message + ")")
                }
            }
        }
        return false
    }

    private fun downloadMulti(c: String, urlProvider: () -> String?, uri: Uri, size: Long, label: String): Boolean {
        val count = when {
            size >= 96L * 1024 * 1024 -> 6
            size >= 32L * 1024 * 1024 -> 4
            else -> 2
        }
        val chunkSize = (size + count - 1) / count
        val dir = File(cacheDir, "qdl_chunks")
        dir.mkdirs()
        val done = AtomicLong(0)
        val downgrade = AtomicLong(0)
        val futures = (0 until count).map { i ->
            val startPos = i * chunkSize
            val endPos = minOf(size - 1, startPos + chunkSize - 1)
            chunkPool.submit(java.util.concurrent.Callable {
                downloadChunk(c, urlProvider, startPos, endPos, File(dir, "part_$i"), done, size, label, downgrade)
            })
        }
        val allOk = futures.all { it.get() } && downgrade.get() == 0L
        if (!allOk) {
            dir.listFiles()?.forEach { it.delete() }
            return false
        }
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                for (i in 0 until count) {
                    val part = File(dir, "part_$i")
                    part.inputStream().use { it.copyTo(out, 65536) }
                    part.delete()
                }
            } ?: return false
        } catch (e: Exception) {
            dir.listFiles()?.forEach { it.delete() }
            appendStatus("合并分片失败: " + e.message)
            return false
        }
        return DocumentFile.fromSingleUri(this, uri)?.length() == size
    }

    private fun downloadChunk(c: String, urlProvider: () -> String?, startPos: Long, endPos: Long,
                              dest: File, done: AtomicLong, size: Long, label: String,
                              downgrade: AtomicLong): Boolean {
        var tries = 0
        while (tries < 3) {
            tries++
            var retry = false
            try {
                val u = urlProvider() ?: return false
                client.newCall(buildGet(u, c, "bytes=$startPos-$endPos")).execute().use { resp ->
                    if (resp.code == 200) {
                        // 服务端忽略了 Range：偶发容忍，窗口内超限则整体降级单流
                        if (rangeGate.observe()) {
                            downgrade.incrementAndGet()
                            return false
                        }
                        retry = true
                        return@use
                    }
                    if (resp.code != 206) {
                        retry = true
                        return@use
                    }
                    val input = resp.body?.byteStream() ?: throw RuntimeException("空响应")
                    dest.outputStream().use { out ->
                        val buf = ByteArray(65536)
                        var n: Int
                        while (input.read(buf).also { n = it } != -1) {
                            out.write(buf, 0, n)
                            updateProgress(label, done.addAndGet(n.toLong()), size)
                        }
                    }
                }
                if (!retry && dest.length() == endPos - startPos + 1) return true
                if (dest.length() == endPos - startPos + 1) return true
                retry = true
            } catch (e: Exception) {
                retry = true
            }
            if (retry) Thread.sleep(600)
        }
        return false
    }

    private fun deleteFiles(c: String, fids: Collection<String>) {
        try {
            postJson(pan.api + "/1/clouddrive/file/delete?" + q(),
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
                if (urls[fid] == null) {
                    appendStatus("获取直链失败: " + name)
                    return@execute
                }
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    return@execute
                }
                appendStatus("开始下载: " + name)
                if (downloadOne(c, { downloadUrls(c, listOf(fid))[fid] }, rootDoc, name, size)) appendStatus("完成: " + name)
                else appendStatus("失败: " + name)
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                working = false
                hideProgress()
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
                refreshPuus(c)
                val (pwdId, passcode, startFid) = parseUrl(shareUrl) ?: run {
                    appendStatus("分享链接格式不正确")
                    return@execute
                }
                val realPwd = if (passcode.isEmpty()) pwdEdit.text.toString().trim() else passcode
                val r = postJson(pan.api + "/1/clouddrive/share/sharepage/token",
                    JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), c,
                    originHeaders(pwdId))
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
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    return@execute
                }
                var savedFid: String? = null
                var created: Set<String> = emptySet()
                if (shareDirectUrls(c, pwdId, stoken, listOf(entry))[fid] == null) {
                    appendStatus("直链获取失败，回退转存...")
                    val before = driveList(c, savePdirFid)
                    saveEntries(c, pwdId, stoken, listOf(entry), savePdirFid)
                    val (mapping, cr) = resolveSaved(c, listOf(entry), before, savePdirFid)
                    created = cr
                    savedFid = mapping[fid] ?: run {
                        appendStatus("转存失败")
                        return@execute
                    }
                    if (downloadUrls(c, listOf(savedFid))[savedFid] == null) {
                        if (!keepSaved.isChecked) deleteFiles(c, created)
                        appendStatus("获取直链失败")
                        return@execute
                    }
                }
                appendStatus("开始下载: " + entry.name)
                val sf = savedFid
                val ok = downloadOne(c, {
                    if (sf == null) shareDirectUrls(c, pwdId, stoken, listOf(entry))[fid]
                    else downloadUrls(c, listOf(sf))[sf]
                }, rootDoc, entry.name, entry.size)
                if (!keepSaved.isChecked && created.isNotEmpty()) deleteFiles(c, created)
                appendStatus(if (ok) "完成: " + entry.name else "失败: " + entry.name)
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                working = false
                hideProgress()
            }
        }
    }

    private fun requireDownloadDir(): String? {
        val dirUri = prefs.getString("dir_uri", "") ?: ""
        if (dirUri.isEmpty()) {
            appendStatus("请先点「下载目录」选择保存位置")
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
            appendStatus("请先点「下载目录」选择保存位置")
            pickDir()
            return
        }
        if (pan === panLanzou) {
            downloadLanzou()
            return
        }
        if (pan === panXunlei) {
            if (xlEntries.isNotEmpty() && xlShareId.isNotEmpty()) {
                xlDownloadEntries(xlEntries.filter { !it.isDir })
            } else {
                appendStatus("请先点「解析」获取文件列表，再点「下载全部」")
            }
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
        refreshPuus(c)
        val (pwdId, passcode, startFid) = parseUrl(url) ?: return
        val realPwd = if (passcode.isEmpty()) pwdEdit.text.toString().trim() else passcode
        val r = postJson(pan.api + "/1/clouddrive/share/sharepage/token",
            JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), c,
            originHeaders(pwdId))
        if (r == null || r.optInt("status") != 200 || !r.has("data")) {
            appendStatus("解析失败: " + (r?.optString("message") ?: "无响应"))
            return
        }
        val stoken = (r.optJSONObject("data") ?: return).optString("stoken")
        val tree = walkShare(pwdId, stoken, startFid, "").filter { !it.isDir }
        if (tree.isEmpty()) {
            appendStatus("分享中没有文件")
            return
        }
        val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
        if (rootDoc == null || !rootDoc.canWrite()) {
            appendStatus("下载目录不可用，请重新设置")
            return
        }
        appendStatus("共 " + tree.size + " 个文件，获取直链...")
        val direct = shareDirectUrls(c, pwdId, stoken, tree)
        val missing = tree.filter { direct[it.fid] == null }
        var created: Set<String> = emptySet()
        val savedMap = HashMap<String, String>()
        if (missing.isNotEmpty()) {
            appendStatus(missing.size.toString() + " 个文件免转存取链失败，回退转存...")
            val before = driveList(c, savePdirFid)
            saveEntries(c, pwdId, stoken, missing, savePdirFid)
            val (mapping, cr) = resolveSaved(c, missing, before, savePdirFid)
            created = cr
            for (m in missing) mapping[m.fid]?.let { savedMap[m.fid] = it }
        }
        var ok = 0
        var fail = 0
        for ((idx, e) in tree.withIndex()) {
            val savedFid = savedMap[e.fid]
            if (direct[e.fid] == null && savedFid == null) {
                fail++
                appendStatus("跳过(无直链): " + e.path)
                continue
            }
            appendStatus("开始 (" + (idx + 1) + "/" + tree.size + "): " + e.path)
            val sf = savedFid
            val okOne = downloadOne(c, {
                if (sf != null) downloadUrls(c, listOf(sf))[sf]
                else shareDirectUrls(c, pwdId, stoken, listOf(e))[e.fid]
            }, rootDoc, e.path, e.size)
            if (okOne) {
                ok++
                appendStatus("完成: " + e.path)
            } else {
                fail++
                appendStatus("失败: " + e.path)
            }
        }
        if (!keepSaved.isChecked && created.isNotEmpty()) deleteFiles(c, created)
        appendStatus("下载完成: 成功 $ok 失败 $fail")
        hideProgress()
    }

    private fun downloadSelected() {
        val rows = currentRows.filter { it.fid != null && selectedFids.contains(it.fid) }
        if (rows.isEmpty()) return
        when (listSource) {
            "drive" -> downloadSelectedDrive(rows)
            "share" -> downloadSelectedShare(rows)
            "lanzou" -> downloadLanzou()
            "xunlei" -> {
                val wanted = rows.mapNotNull { r -> xlEntries.firstOrNull { it.fid == r.fid } }
                xlDownloadEntries(wanted)
            }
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
                    val fid = r.fid!!
                    if (urls[fid] == null) {
                        fail++
                        appendStatus("跳过(无直链): " + r.name)
                        continue
                    }
                    appendStatus("开始: " + r.name)
                    if (downloadOne(c, { downloadUrls(c, listOf(fid))[fid] }, rootDoc, r.name!!, r.size)) {
                        ok++
                        appendStatus("完成: " + r.name)
                    } else {
                        fail++
                        appendStatus("失败: " + r.name)
                    }
                }
                appendStatus("下载完成: 成功 $ok 失败 $fail")
                hideProgress()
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
                refreshPuus(c)
                val (pwdId, passcode, startFid) = parseUrl(shareUrl) ?: run {
                    appendStatus("分享链接格式不正确")
                    return@execute
                }
                val realPwd = if (passcode.isEmpty()) pwdEdit.text.toString().trim() else passcode
                val r = postJson(pan.api + "/1/clouddrive/share/sharepage/token",
                    JSONObject().put("pwd_id", pwdId).put("passcode", realPwd), c,
                    originHeaders(pwdId))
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
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    return@execute
                }
                val direct = shareDirectUrls(c, pwdId, stoken, wanted)
                val missing = wanted.filter { direct[it.fid] == null }
                var created: Set<String> = emptySet()
                val savedMap = HashMap<String, String>()
                if (missing.isNotEmpty()) {
                    appendStatus(missing.size.toString() + " 个文件免转存取链失败，回退转存...")
                    val before = driveList(c, savePdirFid)
                    saveEntries(c, pwdId, stoken, missing, savePdirFid)
                    val (mapping, cr) = resolveSaved(c, missing, before, savePdirFid)
                    created = cr
                    for (m in missing) mapping[m.fid]?.let { savedMap[m.fid] = it }
                }
                var ok = 0
                var fail = 0
                for (e in wanted) {
                    val savedFid = savedMap[e.fid]
                    if (direct[e.fid] == null && savedFid == null) {
                        fail++
                        appendStatus("跳过(无直链): " + e.name)
                        continue
                    }
                    appendStatus("开始: " + e.name)
                    val sf = savedFid
                    val okOne = downloadOne(c, {
                        if (sf != null) downloadUrls(c, listOf(sf))[sf]
                        else shareDirectUrls(c, pwdId, stoken, listOf(e))[e.fid]
                    }, rootDoc, e.name, e.size)
                    if (okOne) {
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
                hideProgress()
            }
        }
    }

    // ---------- 多网盘 ----------

    private fun q(): String = "pr=" + pan.pr + "&fr=pc&uc_param_str=" + pan.extraQuery

    private fun originHeaders(pwdId: String? = null): Map<String, String> =
        mapOf("Origin" to pan.web, "Referer" to (if (pwdId != null) pan.web + "/s/" + pwdId else pan.web + "/"))

    private fun csrfHeaders(c: String?): Map<String, String> {
        if (!pan.csrf || c.isNullOrEmpty()) return emptyMap()
        for (part in c.split("; ")) {
            if (part.startsWith("ctoken=")) return mapOf("x-csrf-token" to part.substringAfter("="))
        }
        return emptyMap()
    }

    private fun styleChip(b: Button, selected: Boolean) {
        val bg = GradientDrawable()
        bg.cornerRadius = dp(15).toFloat()
        if (selected) {
            bg.setColor(Color.parseColor("#3482FF"))
            b.setTextColor(Color.WHITE)
        } else {
            bg.setColor(Color.TRANSPARENT)
            b.setTextColor(Color.parseColor("#5A5A5E"))
        }
        b.background = bg
        b.stateListAnimator = null
        b.minHeight = 0
        b.minimumHeight = 0
        b.textSize = 13f
        b.isAllCaps = false
        b.setPadding(dp(12), dp(6), dp(12), dp(6))
        b.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    private fun updatePanChips() {
        styleChip(panQuarkChip, pan === panQuark)
        styleChip(panUcChip, pan === panUc)
        styleChip(panLanzouChip, pan === panLanzou)
        styleChip(panXlChip, pan === panXunlei)
    }

    private fun switchPan(target: PanCfg) {
        if (target === pan) return
        pan = target
        prefs.edit().putString("provider", pan.name).apply()
        savePdirFid = prefs.getString(pan.saveFidKey, "0") ?: "0"
        savePdirPath = prefs.getString(pan.savePathKey, "") ?: ""
        pickSaveMode = false
        driveFid = "0"
        drivePath = ""
        driveStack.clear()
        selectionMode = false
        selectedFids.clear()
        ui.post {
            selectionBar.visibility = View.GONE
            pickBar.visibility = View.GONE
            updatePanChips()
        }
        checkSavedSession()
        appendStatus(if (pan === panLanzou) "已切换到蓝奏云（免登录，粘贴分享链接即可）" else "已切换到 " + pan.name + " 网盘")
    }

    private fun detectPan(url: String) {
        val host = Regex("^https?://([^/]+)").find(url)?.groupValues?.get(1)?.lowercase() ?: return
        when {
            host.endsWith("uc.cn") && pan !== panUc -> switchPan(panUc)
            host.endsWith("quark.cn") && pan !== panQuark -> switchPan(panQuark)
            host.contains("lanzou") && pan !== panLanzou -> switchPan(panLanzou)
            host.endsWith("xunlei.com") && pan !== panXunlei -> switchPan(panXunlei)
        }
    }

    // ---------- 蓝奏云（免登录） ----------

    private class LanzouRes(val name: String, val size: Long, val url: String)

    private fun removeHtmlComments(html: String): String = html.replace(Regex("<!--[\\s\\S]*?-->"), "")

    private fun acwScV2(arg1: String): String {
        val v1 = intArrayOf(15, 35, 29, 24, 33, 16, 1, 38, 10, 9, 19, 31, 40, 27, 22, 23, 25, 13, 6, 11, 39, 18, 20, 8, 14, 21, 32, 26, 2, 30, 7, 4, 17, 5, 3, 28, 34, 37, 12, 36)
        val v2 = Array(40) { "" }
        for (i in arg1.indices) {
            for (j in v1.indices) if (v1[j] == i + 1) v2[j] = arg1[i].toString()
        }
        val mixed = v2.joinToString("")
        val key = "3000176000856006061501533003690027800375"
        val sb = StringBuilder()
        var i = 0
        while (i + 2 <= minOf(mixed.length, key.length)) {
            val a = mixed.substring(i, i + 2).toInt(16)
            val b = key.substring(i, i + 2).toInt(16)
            sb.append(String.format("%02x", a xor b))
            i += 2
        }
        return sb.toString()
    }

    private fun parseLanzouSize(txt: String?): Long {
        if (txt == null) return 0
        val t = txt.replace(",", "").trim()
        val num = Regex("[\\d.]+").find(t)?.value?.toDoubleOrNull() ?: return 0
        return when (t.lastOrNull()?.uppercaseChar()) {
            'K' -> (num * 1024).toLong()
            'M' -> (num * 1024 * 1024).toLong()
            'B' -> num.toLong()
            else -> 0
        }
    }

    private fun lanzouFetch(lc: OkHttpClient, url: String, referer: String): String {
        val req = Request.Builder().url(url)
            .header("User-Agent", lanzouUa)
            .header("Referer", referer)
            .get().build()
        lc.newCall(req).execute().use { return it.body?.string() ?: "" }
    }

    private fun lanzouResolve(shareUrl: String, pwd: String, errs: MutableList<String>): LanzouRes? {
        val host = Regex("^https?://[^/]+").find(shareUrl)?.value ?: run {
            errs.add("链接格式不正确")
            return null
        }
        if (Regex("lanzou[a-z]*\\.com/(s/)?b[a-zA-Z0-9]{5,}").containsMatchIn(shareUrl)) {
            errs.add("暂不支持文件夹分享，请使用单文件分享链接")
            return null
        }
        val jar = AcceptAllJar()
        var lc = OkHttpClient.Builder().cookieJar(jar).followRedirects(true).build()
        var html = lanzouFetch(lc, shareUrl, host + "/")
        if (html.contains("acw_sc__v2")) {
            val arg1 = Regex("arg1='([0-9A-Z]+)'").find(html)?.groupValues?.get(1) ?: ""
            if (arg1.isNotEmpty()) {
                val hostName = Regex("^https?://([^/]+)").find(shareUrl)?.groupValues?.get(1) ?: ""
                try {
                    jar.saveFromResponse(shareUrl.toHttpUrl(), listOf(
                        Cookie.Builder().domain(hostName).path("/").name("acw_sc__v2").value(acwScV2(arg1)).build()
                    ))
                } catch (_: Exception) {
                }
                html = lanzouFetch(lc, shareUrl, host + "/")
            }
        }
        html = removeHtmlComments(html)
        if (html.contains("文件取消") || html.contains("文件不存在")) {
            errs.add("文件已取消或不存在")
            return null
        }
        var name = "lanzou_file"
        var size = 0L
        val pwdProtected = html.contains("id=\"pwdload\"") || html.contains("id=\"passwddiv\"")
        val ajaxUrl: String
        val form: okhttp3.FormBody.Builder
        if (pwdProtected) {
            if (pwd.isEmpty()) {
                errs.add("该分享需要提取码，请在提取码框填写")
                return null
            }
            val sign = Regex("sign=(\\w+?)&").find(html)?.groupValues?.get(1) ?: run {
                errs.add("解析提取码页面失败")
                return null
            }
            ajaxUrl = host + "/ajaxm.php"
            form = okhttp3.FormBody.Builder()
                .add("action", "downprocess").add("sign", sign).add("p", pwd)
        } else {
            val para = Regex("<iframe.*?src=\"(.+?)\"").find(html)?.groupValues?.get(1) ?: run {
                errs.add("解析分享页失败")
                return null
            }
            val signPage = removeHtmlComments(lanzouFetch(lc, host + para, shareUrl))
            var sig = Regex("'sign':(.+?),").find(signPage)?.groupValues?.get(1) ?: run {
                errs.add("解析签名失败")
                return null
            }
            if (sig.length < 20) {
                val varName = sig.trim().trim('\'', '"')
                sig = Regex("var\\s+" + Regex.escape(varName) + "\\s*=\\s*'(.+?)';").find(signPage)?.groupValues?.get(1) ?: run {
                    errs.add("解析签名变量失败")
                    return null
                }
            }
            name = listOf(
                Regex("<title>(.+?) - 蓝奏云</title>"),
                Regex("<div class=\"filethetext\".+?>([^<>]+?)</div>"),
                Regex("var filename = '(.+?)';"),
                Regex("id=\"filenajax\">(.+?)</div>")
            ).firstNotNullOfOrNull { it.find(html)?.groupValues?.get(1) } ?: "lanzou_file"
            name = name.replace("*", "_")
            size = parseLanzouSize(Regex("大小.+?(\\d[\\d.,]+\\s?[BKM]?)<").find(html)?.groupValues?.get(1))
            ajaxUrl = host + "/ajaxm.php"
            form = okhttp3.FormBody.Builder()
                .add("action", "downprocess").add("sign", sig).add("ves", "1")
            if (shareUrl.contains("?webpage=")) {
                val webSign = Regex("var a?websigna?\\s*=\\s*'(.+?)';").find(signPage)?.groupValues?.get(1) ?: ""
                val webKey = Regex("var c?websignkeyc?\\s*=\\s*'(.+?)';").find(signPage)?.groupValues?.get(1) ?: ""
                form.add("websign", webSign).add("websignkey", webKey)
            }
        }
        val postReq = Request.Builder().url(ajaxUrl)
            .header("User-Agent", lanzouUa)
            .header("Referer", shareUrl)
            .post(form.build()).build()
        val respText = lc.newCall(postReq).execute().use { it.body?.string() ?: "" }
        val js = try {
            JSONObject(respText)
        } catch (e: Exception) {
            null
        } ?: run {
            errs.add("直链接口返回异常")
            return null
        }
        if (js.optInt("zt") != 1) {
            errs.add("提取码错误或文件不可用")
            return null
        }
        if (pwdProtected) {
            val inf = js.optString("inf").replace("*", "_")
            if (inf.isNotEmpty()) name = inf
            try {
                val second = removeHtmlComments(lanzouFetch(lc, shareUrl, host + "/"))
                val sz = Regex("大小.+?(\\d[\\d.,]+\\s?[BKM]?)<").find(second)?.groupValues?.get(1)
                size = parseLanzouSize(sz)
            } catch (_: Exception) {
            }
        }
        val dom = js.optString("dom")
        val rel = js.optString("url")
        val fakeUrl = dom + "/file/" + rel
        val noRedirect = lc.newBuilder().followRedirects(false).build()
        val dlReq = Request.Builder().url(fakeUrl)
            .header("User-Agent", lanzouUa)
            .header("Referer", shareUrl)
            .get().build()
        noRedirect.newCall(dlReq).execute().use { resp ->
            val loc = resp.header("Location")
            if (resp.code in 300..399 && !loc.isNullOrEmpty()) {
                return LanzouRes(name, size, loc)
            }
            val body = resp.body?.string() ?: ""
            if (body.contains("网络异常")) {
                val fileToken = Regex("'file':'(.+?)'").find(body)?.groupValues?.get(1)
                val fileSign = Regex("'sign':'(.+?)'").find(body)?.groupValues?.get(1)
                if (fileToken != null && fileSign != null) {
                    Thread.sleep(2000)
                    val cf = okhttp3.FormBody.Builder()
                        .add("file", fileToken).add("el", "2").add("sign", fileSign).build()
                    val checkReq = Request.Builder().url("https://vip.d0.baidupan.com/file/ajax.php")
                        .header("User-Agent", lanzouUa)
                        .post(cf).build()
                    val checkBody = lc.newCall(checkReq).execute().use { it.body?.string() ?: "" }
                    val u = try {
                        JSONObject(checkBody).optString("url")
                    } catch (e: Exception) {
                        ""
                    }
                    if (u.isNotEmpty()) return LanzouRes(name, size, u)
                }
                errs.add("触发验证码，请稍后重试")
                return null
            }
            errs.add("未获取到直链（HTTP " + resp.code + "）")
            return null
        }
    }

    private fun doLanzouParse(shareUrl: String) {
        if (working) return
        working = true
        pool.execute {
            try {
                val pwd = pwdEdit.text.toString().trim()
                val errs = mutableListOf<String>()
                val res = lanzouResolve(shareUrl, pwd, errs) ?: run {
                    appendStatus("蓝奏云解析失败: " + errs.joinToString())
                    return@execute
                }
                lanzouUrl = res.url
                lanzouName = res.name
                lanzouSize = res.size
                lanzouShareUrl = shareUrl
                listSource = "lanzou"
                renderList(listOf(ListRow(res.name, meta = fmtSize(res.size) + " · 蓝奏云直链已获取",
                    icon = fileIcon(res.name), fid = "lanzou", name = res.name, size = res.size,
                    onTap = { downloadLanzou() })))
                appendStatus("解析完成: " + res.name + " (" + fmtSize(res.size) + ")")
            } catch (e: Exception) {
                appendStatus("解析失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private fun downloadLanzou() {
        val shareUrl = lanzouShareUrl.ifEmpty { urlEdit.text.toString().trim() }
        if (shareUrl.isEmpty()) {
            appendStatus("请先粘贴蓝奏云分享链接")
            return
        }
        val dirUri = requireDownloadDir() ?: return
        if (working) return
        working = true
        pool.execute {
            try {
                val pwd = pwdEdit.text.toString().trim()
                val res = if (lanzouUrl.isNotEmpty() && lanzouShareUrl == shareUrl) {
                    LanzouRes(lanzouName, lanzouSize, lanzouUrl)
                } else {
                    val errs = mutableListOf<String>()
                    val r = lanzouResolve(shareUrl, pwd, errs)
                    if (r == null) {
                        appendStatus("蓝奏云解析失败: " + errs.joinToString())
                        return@execute
                    }
                    lanzouUrl = r.url
                    lanzouName = r.name
                    lanzouSize = r.size
                    lanzouShareUrl = shareUrl
                    r
                }
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    return@execute
                }
                dlUa = lanzouUa
                dlReferer = shareUrl
                appendStatus("开始下载: " + res.name)
                val ok = downloadOne("", {
                    if (lanzouUrl.isNotEmpty()) lanzouUrl
                    else {
                        val e2 = mutableListOf<String>()
                        lanzouResolve(shareUrl, pwd, e2)?.also {
                            lanzouUrl = it.url
                        }?.url
                    }
                }, rootDoc, res.name, res.size)
                appendStatus(if (ok) "完成: " + res.name else "失败: " + res.name)
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                dlUa = ""
                dlReferer = ""
                working = false
                hideProgress()
            }
        }
    }

    // ---------- 迅雷云盘 ----------

    private data class XlEntry(val fid: String, val name: String, val size: Long, val isDir: Boolean, val path: String, val direct: String?)

    private var xlShareId = ""
    private var xlPwd = ""
    private var xlPct = ""
    private var xlEntries: List<XlEntry> = emptyList()

    private fun xlAuth(): JSONObject? {
        val raw = prefs.getString("cookie_xl", "") ?: ""
        if (raw.isEmpty()) return null
        return try {
            JSONObject(raw)
        } catch (e: Exception) {
            null
        }
    }

    private fun xlSaveAuth(token: String, clientId: String, deviceId: String, captcha: String) {
        val o = JSONObject().put("token", token).put("clientId", clientId).put("deviceId", deviceId).put("captcha", captcha)
        prefs.edit().putString("cookie_xl", o.toString()).apply()
    }

    private fun xlQuery(auth: JSONObject, extra: Map<String, String> = emptyMap()): String {
        val sb = StringBuilder()
        fun add(k: String, v: String) {
            if (sb.isNotEmpty()) sb.append('&')
            sb.append(k).append('=').append(enc(v))
        }
        for ((k, v) in extra) add(k, v)
        add("device_id", auth.optString("deviceId"))
        add("client_id", auth.optString("clientId"))
        return sb.toString()
    }

    private fun xlValid(): Boolean {
        val auth = xlAuth() ?: return false
        return try {
            val r = xlCall("/drive/v1/files", xlQuery(auth, mapOf("parent_id" to "", "limit" to "1", "page_token" to "")))
            r != null && (r.has("files") || !r.has("error"))
        } catch (e: Exception) {
            false
        }
    }

    private fun xlCall(path: String, query: String, method: String = "GET", body: JSONObject? = null, retryCaptcha: Boolean = true): JSONObject? {
        val auth = xlAuth() ?: return null
        val url = "https://api-pan.xunlei.com" + path + (if (query.isNotEmpty()) "?" + query else "")
        val b = Request.Builder().url(url)
            .header("User-Agent", xlUa)
            .header("Authorization", "Bearer " + auth.optString("token"))
            .header("X-Client-Version", "8.31.0.9726")
            .header("Referer", "https://pan.xunlei.com/")
            .header("Origin", "https://pan.xunlei.com")
        val cap = auth.optString("captcha")
        if (cap.isNotEmpty()) b.header("x-captcha-token", cap)
        if (method == "POST" && body != null) {
            b.header("Content-Type", "application/json")
            b.post(body.toString().toRequestBody("application/json".toMediaType()))
        } else {
            b.get()
        }
        val code: Int
        val text: String
        client.newCall(b.build()).execute().use { r ->
            code = r.code
            text = r.body?.string() ?: ""
        }
        val js = try {
            JSONObject(text)
        } catch (e: Exception) {
            null
        }
        val captchaNeeded = code == 403 && text.contains("captcha", true)
        if (captchaNeeded && retryCaptcha) {
            val fresh = xlInitCaptcha(method + ":" + path)
            if (fresh.isNotEmpty()) {
                return xlCall(path, query, method, body, false)
            }
        }
        return js
    }

    private fun md5Hex(v: String): String {
        val d = java.security.MessageDigest.getInstance("MD5").digest(v.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { String.format("%02x", it) }
    }

    private fun sha1Hex(v: String): String {
        val d = java.security.MessageDigest.getInstance("SHA-1").digest(v.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { String.format("%02x", it) }
    }

    private fun xlDeviceSign(deviceId: String): String {
        val inner = deviceId + XL_PKG + XL_DEVICE_SALT
        return "div101." + deviceId + md5Hex(sha1Hex(inner))
    }

    private fun xlCaptchaSign(deviceId: String, ts: String): String {
        var digest = XL_CLIENT_ID + XL_APP_VERSION + XL_PKG + deviceId + ts
        for (salt in XL_SALTS) digest = md5Hex(digest + salt)
        return "1." + digest
    }

    private fun xlDeviceId(): String {
        val saved = prefs.getString("xl_device", "") ?: ""
        if (saved.length == 32) return saved
        val bytes = ByteArray(16)
        java.security.SecureRandom().nextBytes(bytes)
        val id = bytes.joinToString("") { String.format("%02x", it) }
        prefs.edit().putString("xl_device", id).apply()
        return id
    }

    private fun xlBaseBody(deviceId: String, sdkVersion: String, creditKey: String = ""): JSONObject {
        val seq = (10000000 + kotlin.random.Random.nextInt(89999999)).toString()
        return JSONObject()
            .put("protocolVersion", "301")
            .put("sequenceNo", seq)
            .put("platformVersion", "10")
            .put("isCompressed", "0")
            .put("appid", "40")
            .put("clientVersion", XL_APP_VERSION)
            .put("peerID", md5Hex("gezi-peer:" + deviceId))
            .put("appName", "ANDROID-" + XL_PKG)
            .put("sdkVersion", sdkVersion)
            .put("devicesign", xlDeviceSign(deviceId))
            .put("netWorkType", "WIFI")
            .put("providerName", "NONE")
            .put("deviceModel", "M2004J7AC")
            .put("deviceName", "Xiaomi_M2004j7ac")
            .put("OSVersion", "12")
            .put("creditkey", creditKey)
            .put("hl", "zh-CN")
    }

    private fun xlAuthPost(path: String, body: JSONObject, ua: String, captchaToken: String = ""): JSONObject? {
        val deviceId = xlDeviceId()
        val b = Request.Builder().url("https://xluser-ssl.xunlei.com" + path)
            .header("User-Agent", ua)
            .header("Accept", "application/json;charset=UTF-8")
            .header("X-Client-Id", XL_CLIENT_ID)
            .header("X-Device-Id", deviceId)
            .header("X-Client-Version", XL_APP_VERSION)
            .header("Content-Type", "application/json")
        if (captchaToken.isNotEmpty()) b.header("X-Captcha-Token", captchaToken)
        b.post(body.toString().toRequestBody("application/json".toMediaType()))
        return try {
            client.newCall(b.build()).execute().use { r ->
                val txt = r.body?.string() ?: ""
                try {
                    JSONObject(txt)
                } catch (e: Exception) {
                    null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun xlInitCaptcha(action: String): String {
        val auth = xlAuth() ?: return ""
        val deviceId = auth.optString("deviceId")
        val ts = System.currentTimeMillis().toString()
        val body = JSONObject()
            .put("client_id", XL_CLIENT_ID)
            .put("action", action)
            .put("device_id", deviceId)
            .put("redirect_uri", "xlaccsdk01://xunlei.com/callback?state=harbor")
            .put("meta", JSONObject()
                .put("client_version", XL_APP_VERSION)
                .put("package_name", XL_PKG)
                .put("timestamp", ts)
                .put("captcha_sign", xlCaptchaSign(deviceId, ts))
                .put("user_id", auth.optString("userId")))
            .put("captcha_token", auth.optString("captcha"))
        val r = xlAuthPost("/v1/shield/captcha/init", body, XL_APP_UA) ?: return ""
        val fresh = r.optString("captcha_token")
        if (fresh.isNotEmpty()) {
            auth.put("captcha", fresh)
            prefs.edit().putString("cookie_xl", auth.toString()).apply()
        }
        return fresh
    }

    private fun xlSendSms(mobile: String): Boolean {
        if (!Regex("^1\\d{10}$").matches(mobile)) {
            appendStatus("请输入正确的 11 位手机号")
            return false
        }
        xlCreditKey = ""
        xlSmsToken = ""
        val deviceId = xlDeviceId()
        val body = xlBaseBody(deviceId, "231500")
            .put("mobile", mobile)
            .put("register", "0")
        val r = xlAuthPost("/xluser.core.login/v3/sendsms", body, XL_SMS_UA)
        if (r == null) {
            appendStatus("短信发送失败：无响应")
            return false
        }
        val errCode = r.optString("errorCode")
        val err = r.optString("error")
        val ck = r.optString("creditkey")
        if (!(errCode.isEmpty() || errCode == "0") || !(err.isEmpty() || err == "success") || ck.isEmpty()) {
            appendStatus("短信发送失败: " + (r.optString("errorDesc").ifEmpty { r.optString("error_description").ifEmpty { r.optString("message").ifEmpty { "服务端拒绝" } } }))
            return false
        }
        xlCreditKey = ck
        xlSmsToken = r.optString("token")
        xlPendingMobile = mobile
        appendStatus("验证码已发送，请查收短信")
        return true
    }

    private fun xlSmsLogin(mobile: String, code: String): Boolean {
        if (xlCreditKey.isEmpty()) {
            appendStatus("请先点「发送验证码」")
            return false
        }
        if (mobile != xlPendingMobile) {
            appendStatus("手机号与发送验证码时不一致，请重新发送")
            return false
        }
        if (!Regex("^\\d{4,8}$").matches(code)) {
            appendStatus("请输入正确的短信验证码")
            return false
        }
        val deviceId = xlDeviceId()
        val body = xlBaseBody(deviceId, "231500", xlCreditKey)
            .put("mobile", xlPendingMobile)
            .put("smsCode", code)
            .put("token", xlSmsToken)
            .put("register", "0")
        val r = xlAuthPost("/xluser.core.login/v3/smslogin", body, XL_SMS_UA)
        if (r == null) {
            appendStatus("登录失败：无响应")
            return false
        }
        return xlFinishLogin(r, mobile)
    }

    private fun xlPasswordLogin(account: String, password: String): Boolean {
        if (account.isEmpty() || password.isEmpty()) {
            appendStatus("请输入账号和密码")
            return false
        }
        val deviceId = xlDeviceId()
        val body = xlBaseBody(deviceId, "513006")
            .put("userName", account)
            .put("passWord", password)
            .put("verifyKey", "")
            .put("verifyCode", "")
            .put("isMd5Pwd", "0")
        val r = xlAuthPost("/xluser.core.login/v3/login", body,
            "android-ok-http-client/xl-acc-sdk/version-5.0.13.513006")
        if (r == null) {
            appendStatus("登录失败：无响应")
            return false
        }
        return xlFinishLogin(r, account)
    }

    private fun xlFinishLogin(r: JSONObject, username: String): Boolean {
        val sessionId = r.optString("sessionID")
        val userId = r.optString("userID")
        if (sessionId.isEmpty()) {
            val verifyType = r.optString("verifyType")
            val msg = if (r.optString("error") == "review_panel" || verifyType.isNotEmpty()) {
                "迅雷要求安全验证，请改用短信验证码登录"
            } else {
                r.optString("errorDesc").ifEmpty {
                    r.optString("error_description").ifEmpty {
                        r.optString("message").ifEmpty { "账号或密码错误" }
                    }
                }
            }
            appendStatus("登录失败: " + msg)
            return false
        }
        xlUserId = userId
        val deviceId = xlDeviceId()
        val ts = System.currentTimeMillis().toString()
        val captchaBody = JSONObject()
            .put("action", "POST:/auth/signin/token")
            .put("captcha_token", "")
            .put("client_id", XL_CLIENT_ID)
            .put("device_id", deviceId)
            .put("redirect_uri", "xlaccsdk01://xunlei.com/callback?state=harbor")
            .put("meta", JSONObject()
                .put("username", username)
                .put("client_version", XL_APP_VERSION)
                .put("package_name", XL_PKG)
                .put("timestamp", ts)
                .put("captcha_sign", xlCaptchaSign(deviceId, ts))
                .put("user_id", userId))
        val cRes = xlAuthPost("/v1/shield/captcha/init", captchaBody, XL_APP_UA)
        val captchaToken = cRes?.optString("captcha_token") ?: ""
        if (captchaToken.isEmpty()) {
            appendStatus("安全验证初始化失败，请重试")
            return false
        }
        val tokenBody = JSONObject()
            .put("client_id", XL_CLIENT_ID)
            .put("client_secret", XL_CLIENT_SECRET)
            .put("provider", "access_end_point_token")
            .put("signin_token", sessionId)
        val tRes = xlAuthPost("/v1/auth/signin/token", tokenBody, XL_APP_UA, captchaToken)
        val access = tRes?.optString("access_token") ?: ""
        if (access.isEmpty()) {
            appendStatus("登录凭证获取失败，请重试")
            return false
        }
        val auth = JSONObject()
            .put("token", access)
            .put("clientId", XL_CLIENT_ID)
            .put("deviceId", deviceId)
            .put("captcha", "")
            .put("userId", userId)
        prefs.edit().putString("cookie_xl", auth.toString()).apply()
        val ok = xlValid()
        setLoginBadge(ok)
        appendStatus(if (ok) "迅雷登录成功" else "迅雷登录成功但校验失败，可稍后重试")
        return ok
    }

    private fun xlSmsLoginDialog() {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(20), dp(8), dp(20), 0)
        val account = EditText(this)
        account.hint = "手机号 / 邮箱 / 用户名"
        account.inputType = android.text.InputType.TYPE_CLASS_TEXT
        styleInput(account)
        col.addView(account)
        val codeRow = LinearLayout(this)
        codeRow.orientation = LinearLayout.HORIZONTAL
        codeRow.gravity = android.view.Gravity.CENTER_VERTICAL
        val rowLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        rowLp.topMargin = dp(8)
        codeRow.layoutParams = rowLp
        col.addView(codeRow)
        val code = EditText(this)
        code.hint = "短信验证码"
        code.inputType = android.text.InputType.TYPE_CLASS_NUMBER
        styleInput(code)
        codeRow.addView(code, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sendBtn = smallBtn("发送验证码", false) {
            val m = account.text.toString().trim()
            pool.execute { xlSendSms(m) }
        }
        val sendLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        sendLp.leftMargin = dp(8)
        sendBtn.layoutParams = sendLp
        codeRow.addView(sendBtn)
        val pwd = EditText(this)
        pwd.hint = "密码"
        pwd.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        styleInput(pwd)
        pwd.visibility = View.GONE
        val pwdLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pwdLp.topMargin = dp(8)
        pwd.layoutParams = pwdLp
        col.addView(pwd)
        val pwdMode = CheckBox(this)
        pwdMode.text = "使用账号密码登录"
        pwdMode.setTextSize(13f)
        pwdMode.setTextColor(Color.parseColor("#5A5A5E"))
        pwdMode.setPadding(0, dp(8), 0, 0)
        col.addView(pwdMode)
        pwdMode.setOnCheckedChangeListener { _, checked ->
            codeRow.visibility = if (checked) View.GONE else View.VISIBLE
            pwd.visibility = if (checked) View.VISIBLE else View.GONE
        }
        val dlg = AlertDialog.Builder(this)
            .setTitle("迅雷登录")
            .setView(col)
            .setPositiveButton("登录", null)
            .setNegativeButton("取消", null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val acc = account.text.toString().trim()
                val codeText = code.text.toString().trim()
                val pwdText = pwd.text.toString()
                pool.execute {
                    val ok = if (pwdMode.isChecked) xlPasswordLogin(acc, pwdText) else xlSmsLogin(acc, codeText)
                    if (ok) ui.post { dlg.dismiss() }
                }
            }
        }
        dlg.show()
        appendStatus("支持短信验证码登录或账号密码登录")
    }

    private fun xlParseShareId(url: String): String? =
        Regex("pan\\.xunlei\\.com/s/([0-9a-zA-Z_-]+)").find(url)?.groupValues?.get(1)

    private fun xlWalk(shareId: String, pwd: String, parentId: String, rel: String, pctIn: String?): Pair<List<XlEntry>, String> {
        var pct = pctIn ?: ""
        val out = mutableListOf<XlEntry>()
        var pageToken = ""
        for (page in 0 until 100) {
            val auth = xlAuth() ?: return Pair(out, pct)
            val isRoot = parentId.isEmpty()
            val extra = mutableMapOf(
                "share_id" to shareId,
                "limit" to "100",
                "page_token" to pageToken
            )
            if (isRoot) extra["pass_code"] = pwd
            else {
                extra["parent_id"] = parentId
                extra["pass_code_token"] = pct
            }
            val path = if (isRoot) "/drive/v1/share" else "/drive/v1/share/detail"
            val r = xlCall(path, xlQuery(auth, extra)) ?: return Pair(out, pct)
            if (isRoot) {
                val status = r.optString("share_status")
                if (status == "PASS_CODE_EMPTY" || status == "PASS_CODE_NEED") {
                    appendStatus("该迅雷分享需要提取码，请填写后重试")
                    return Pair(out, pct)
                }
                if (pct.isEmpty()) pct = r.optString("pass_code_token")
                if (pwd.isNotEmpty()) {
                    val err = r.optString("error")
                    if (err.isNotEmpty()) {
                        appendStatus("分享解析失败: " + (r.optString("error_description").ifEmpty { err }))
                        return Pair(out, pct)
                    }
                }
            }
            val files = r.optJSONArray("files") ?: return Pair(out, pct)
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val isDir = f.optString("kind").contains("folder")
                val name = f.optString("name")
                val p = if (rel.isEmpty()) name else rel + "/" + name
                val direct = f.optString("web_content_link")
                    .ifEmpty { f.optJSONObject("link")?.optString("url") ?: "" }
                    .ifEmpty { null }
                out.add(XlEntry(f.optString("id"), name, f.optLong("size"), isDir, p, direct))
                if (isDir) {
                    out.addAll(xlWalk(shareId, pwd, f.optString("id"), p, pct).first)
                }
            }
            val next = r.optString("page_token")
            if (next.isEmpty() || next == pageToken) break
            pageToken = next
        }
        return Pair(out, pct)
    }

    private fun xlEnsureTempFolder(): String? {
        val auth = xlAuth() ?: return null
        val r = xlCall("/drive/v1/files", xlQuery(auth, mapOf("parent_id" to "", "limit" to "100", "page_token" to "")))
        val files = r?.optJSONArray("files") ?: JSONArray()
        for (i in 0 until files.length()) {
            val f = files.optJSONObject(i) ?: continue
            if (f.optString("name") == "XLD转存" && f.optString("kind").contains("folder")) {
                return f.optString("id")
            }
        }
        val body = JSONObject().put("name", "XLD转存").put("parent_id", "").put("kind", "drive#folder")
        val c = xlCall("/drive/v1/files", xlQuery(auth), "POST", body) ?: return null
        val node = c.optJSONObject("file") ?: c
        return node.optString("id").ifEmpty { null }
    }

    private fun xlRestore(shareId: String, pwd: String, pct: String, fileFid: String, parentId: String): String? {
        val auth = xlAuth() ?: return null
        val body = JSONObject()
            .put("share_id", shareId)
            .put("pass_code", pwd)
            .put("pass_code_token", pct)
            .put("parent_id", parentId)
            .put("ancestor_ids", JSONArray())
            .put("file_ids", JSONArray().put(fileFid))
            .put("specify_parent_id", true)
        val r = xlCall("/drive/v1/share/restore", xlQuery(auth), "POST", body) ?: return null
        val trace = r.optJSONObject("params")?.optString("trace_file_ids") ?: ""
        if (trace.isNotEmpty()) {
            try {
                val m = JSONObject(trace)
                val mapped = m.optString(fileFid)
                if (mapped.isNotEmpty()) return mapped
            } catch (_: Exception) {
            }
        }
        for (key in listOf("recycle_files", "restore_files", "files")) {
            val arr = r.optJSONArray(key)
            if (arr != null && arr.length() > 0) {
                val id = arr.optJSONObject(0)?.optString("id") ?: ""
                if (id.isNotEmpty()) return id
            }
        }
        return r.optString("file_id").ifEmpty { null }
    }

    private fun xlFileLink(fid: String): String? {
        val auth = xlAuth() ?: return null
        fun pick(r: JSONObject?): String? {
            if (r == null) return null
            val direct = r.optString("web_content_link")
            if (direct.isNotEmpty()) return direct
            val link = r.optJSONObject("link")?.optString("url") ?: ""
            return link.ifEmpty { null }
        }
        val q1 = xlQuery(auth, mapOf(
            "_magic" to "2021",
            "usage" to "PLAY",
            "thumbnail_size" to "SIZE_LARGE",
            "with" to "[\"hdr10\",\"subtitle_files\",\"task\",\"public_share_tag\"]"
        ))
        val r1 = xlCall("/drive/v1/files/" + enc(fid), q1)
        pick(r1)?.let { return it }
        val r2 = xlCall("/drive/v1/files/" + enc(fid), xlQuery(auth))
        return pick(r2)
    }

    private fun xlBatchDelete(ids: List<String>) {
        if (ids.isEmpty()) return
        val auth = xlAuth() ?: return
        val body = JSONObject().put("ids", JSONArray(ids)).put("space", "")
        xlCall("/drive/v1/files:batchDelete", xlQuery(auth), "POST", body)
    }

    private fun xlParse(url: String) {
        val shareId = xlParseShareId(url) ?: run {
            appendStatus("无法从链接解析迅雷分享 ID")
            return
        }
        if (working) return
        working = true
        pool.execute {
            try {
                if (!xlValid()) {
                    appendStatus("迅雷未登录，请先登录")
                    return@execute
                }
                val pwd = pwdEdit.text.toString().trim()
                val (entries, pct) = xlWalk(shareId, pwd, "", "", null)
                if (entries.isEmpty()) {
                    appendStatus("分享中没有文件（如需提取码请填写后重试）")
                    return@execute
                }
                xlShareId = shareId
                xlPwd = pwd
                xlPct = pct
                xlEntries = entries
                listSource = "xunlei"
                renderList(entries.map { e ->
                    if (e.isDir) ListRow(e.name, meta = e.path, icon = "\uD83D\uDCC1", isDir = true)
                    else ListRow(e.name, meta = fmtSize(e.size) + " · " + (if (e.direct != null) "分享直链" else "需转存取链"),
                        icon = fileIcon(e.name), fid = e.fid, name = e.name, size = e.size,
                        onTap = { xlDownloadEntries(listOf(e)) })
                })
                appendStatus("解析完成: 共 " + entries.count { !it.isDir } + " 个文件，点击单个下载，长按多选")
            } catch (e: Exception) {
                appendStatus("解析失败: " + e.message)
            } finally {
                working = false
            }
        }
    }

    private fun xlDownloadEntries(entries: List<XlEntry>) {
        val files = entries.filter { !it.isDir }
        if (files.isEmpty()) {
            appendStatus("没有可下载的文件")
            return
        }
        val dirUri = requireDownloadDir() ?: return
        if (working) return
        working = true
        ui.post { exitSelection() }
        pool.execute {
            try {
                if (!xlValid()) {
                    appendStatus("迅雷未登录，请先登录")
                    return@execute
                }
                val rootDoc = DocumentFile.fromTreeUri(this, Uri.parse(dirUri))
                if (rootDoc == null || !rootDoc.canWrite()) {
                    appendStatus("下载目录不可用，请重新设置")
                    return@execute
                }
                dlUa = xlUa
                dlReferer = "https://pan.xunlei.com/"
                var tempFolder: String? = null
                val storedIds = mutableListOf<String>()
                var ok = 0
                var fail = 0
                for (e in files) {
                    try {
                        var url = e.direct
                        if (url == null) {
                            if (tempFolder == null) tempFolder = xlEnsureTempFolder()
                            val folder = tempFolder
                            if (folder == null) {
                                fail++
                                appendStatus("创建临时转存目录失败")
                                continue
                            }
                            val stored = xlRestore(xlShareId, xlPwd, xlPct, e.fid, folder)
                            if (stored == null) {
                                fail++
                                appendStatus("转存失败: " + e.path)
                                continue
                            }
                            storedIds.add(stored)
                            url = xlFileLink(stored)
                            if (url == null) {
                                fail++
                                appendStatus("取直链失败: " + e.path)
                                continue
                            }
                        }
                        appendStatus("开始: " + e.path)
                        val current = url
                        val okOne = downloadOne("", { current }, rootDoc, e.path, e.size)
                        if (okOne) {
                            ok++
                            appendStatus("完成: " + e.path)
                        } else {
                            fail++
                            appendStatus("失败: " + e.path)
                        }
                    } catch (ex: Exception) {
                        fail++
                        appendStatus("失败: " + e.path + " (" + ex.message + ")")
                    }
                }
                if (!keepSaved.isChecked && storedIds.isNotEmpty()) {
                    xlBatchDelete(storedIds)
                }
                appendStatus("下载完成: 成功 $ok 失败 $fail")
            } catch (e: Exception) {
                appendStatus("下载失败: " + e.message)
            } finally {
                dlUa = ""
                dlReferer = ""
                working = false
                hideProgress()
            }
        }
    }

    // ---------- HTTP ----------

    private fun cookie(): String = prefs.getString(pan.cookieKey, "") ?: ""

    private fun get(url: String, cl: OkHttpClient, c: String? = null): String? {
        val b = Request.Builder().url(url).header("User-Agent", pan.ua)
            .header("Referer", pan.web + "/").header("Origin", pan.web)
        if (c != null) {
            b.header("Cookie", c)
            for ((k, v) in csrfHeaders(c)) b.header(k, v)
        }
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
            .header("User-Agent", pan.ua)
            .header("Content-Type", "application/json")
            .header("Referer", pan.web + "/")
            .header("Origin", pan.web)
        if (c != null && c.isNotEmpty()) b.header("Cookie", c)
        for ((k, v) in extra) b.header(k, v)
        for ((k, v) in csrfHeaders(c)) b.header(k, v)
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
        detectPan(url)
        val m = Regex("([0-9a-zA-Z.-]+\\.(?:quark|uc)\\.cn)/s/([0-9a-zA-Z_-]+)").find(url) ?: return null
        val pwdId = m.groupValues[2]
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
