package edu.scau.schedule

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import edu.scau.schedule.data.GradeParser
import edu.scau.schedule.data.ScheduleParser
import edu.scau.schedule.data.ScheduleRepository
import edu.scau.schedule.model.ScheduleData
import edu.scau.schedule.scraper.ScauGradeExtractor
import edu.scau.schedule.scraper.ScauScheduleExtractor

class JwxtSyncActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var etUrl: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var tvExtractStatus: TextView
    private lateinit var btnExtract: TextView
    private lateinit var btnUaToggle: TextView
    private lateinit var repository: ScheduleRepository

    private var useDesktopUa = true
    private var syncMode = MODE_SCHEDULE

    private val quickEntries = listOf(
        "校外VPN(教务)" to "https://jwxt-scau-edu-cn-s.vpn.scau.edu.cn:8118/",
        "校外VPN(门户)" to "https://i-scau-edu-cn-s.vpn.scau.edu.cn:8118/",
        "校外VPN首页" to "https://vpn.scau.edu.cn/",
        "校内教务(jwxt)" to "https://jwxt.scau.edu.cn/",
        "校内直连(jwzf)" to "https://jwzf.scau.edu.cn/"
    )

    companion object {
        const val EXTRA_MODE = "sync_mode"
        const val MODE_SCHEDULE = "schedule"
        const val MODE_GRADES = "grades"

        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_jwxt_sync)

        repository = ScheduleRepository(this)
        syncMode = intent.getStringExtra(EXTRA_MODE) ?: MODE_SCHEDULE
        webView = findViewById(R.id.webView)
        etUrl = findViewById(R.id.etUrl)
        progressBar = findViewById(R.id.progressBar)
        tvExtractStatus = findViewById(R.id.tvExtractStatus)
        btnExtract = findViewById(R.id.btnExtract)
        btnUaToggle = findViewById(R.id.btnUaToggle)

        if (syncMode == MODE_GRADES) {
            btnExtract.text = "一键提取成绩"
            tvExtractStatus.text = "登录华农教务系统后，点击右侧一键提取成绩"
        }

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnRefresh).setOnClickListener { webView.reload() }
        btnUaToggle.setOnClickListener {
            useDesktopUa = !useDesktopUa
            applyUa()
            webView.reload()
        }

        etUrl.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                loadUserUrl(etUrl.text.toString())
                true
            } else {
                false
            }
        }

        btnExtract.setOnClickListener { triggerExtract() }

        setupQuickLinks()
        setupWebView()
        loadUserUrl(quickEntries.first().second)
    }

    private fun setupQuickLinks() {
        val row = findViewById<LinearLayout>(R.id.quickLinksRow)
        val density = resources.displayMetrics.density
        for ((label, url) in quickEntries) {
            val chip = TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(ContextCompat.getColor(this@JwxtSyncActivity, R.color.brand_primary_dark))
                background = ContextCompat.getDrawable(this@JwxtSyncActivity, R.drawable.bg_today_header)
                setPadding((10 * density).toInt(), (5 * density).toInt(), (10 * density).toInt(), (5 * density).toInt())
                setOnClickListener { loadUserUrl(url) }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * density).toInt() }
            row.addView(chip, lp)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            javaScriptCanOpenWindowsAutomatically = true
        }
        applyUa()

        webView.addJavascriptInterface(JsBridge(), "ScauBridge")

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.progress = newProgress
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrBlank()) {
                    etUrl.setText(url)
                    if (url.contains("/jwglxt/")) {
                        tvExtractStatus.text = "已进入教务系统，随时可点右侧「一键提取课表」"
                        tvExtractStatus.setTextColor(
                            ContextCompat.getColor(this@JwxtSyncActivity, R.color.brand_primary)
                        )
                    }
                }
            }
        }
    }

    private fun applyUa() {
        webView.settings.userAgentString = if (useDesktopUa) DESKTOP_UA else MOBILE_UA
        btnUaToggle.text = if (useDesktopUa) "电脑版" else "手机版"
    }

    private fun loadUserUrl(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val fullUrl = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        etUrl.setText(fullUrl)
        webView.loadUrl(fullUrl)
    }

    private fun triggerExtract() {
        tvExtractStatus.text = if (syncMode == MODE_GRADES) "正在提取成绩数据..." else "正在提取课表数据..."
        tvExtractStatus.setTextColor(Color.parseColor("#60707D"))
        val script = if (syncMode == MODE_GRADES) {
            ScauGradeExtractor.INJECT_SCRIPT
        } else {
            ScauScheduleExtractor.INJECT_SCRIPT
        }
        webView.evaluateJavascript(script, null)
    }

    inner class JsBridge {
        @JavascriptInterface
        fun onExtractResult(rawJson: String) {
            runOnUiThread {
                if (syncMode == MODE_GRADES) {
                    handleGradeResult(rawJson)
                } else {
                    handleScheduleResult(rawJson)
                }
            }
        }
    }

    private fun handleGradeResult(rawJson: String) {
        try {
            val items = GradeParser.parseExtractedPayload(rawJson)
            AlertDialog.Builder(this)
                .setTitle("提取成绩成功")
                .setMessage("共识别 ${items.size} 条课程成绩记录。\n\n是否保存到本机离线查看？")
                .setPositiveButton("保存成绩") { _, _ ->
                    repository.saveGrades(items)
                    setResult(RESULT_OK)
                    finish()
                }
                .setNegativeButton("取消", null)
                .show()
            tvExtractStatus.text = "提取成功：${items.size} 条成绩"
        } catch (e: Exception) {
            val msg = e.message ?: "提取成绩失败，请确认已登录教务系统"
            tvExtractStatus.text = msg
            tvExtractStatus.setTextColor(Color.parseColor("#DC2626"))
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    private fun handleScheduleResult(rawJson: String) {
        try {
            val parsed = ScheduleParser.parseExtractedPayload(rawJson)
            val uniqueNames = parsed.courses.map { it.name }.toSet().size
            val old = repository.load()

            AlertDialog.Builder(this)
                .setTitle("提取成功")
                .setMessage(
                    "学期：${parsed.termName}\n" +
                        "共识别 $uniqueNames 门课程（${parsed.courses.size} 个上课时段）。\n\n" +
                        "是否保存并替换当前离线课表？"
                )
                .setPositiveButton("保存课表") { _, _ ->
                    val newData = ScheduleData(
                        termName = parsed.termName,
                        totalWeeks = old.totalWeeks,
                        semesterStartDate = old.semesterStartDate.ifBlank {
                            ScheduleRepository.defaultSemesterStartMonday()
                        },
                        updatedAt = System.currentTimeMillis(),
                        isSample = false,
                        courses = parsed.courses
                    )
                    repository.save(newData)
                    setResult(RESULT_OK)
                    finish()
                }
                .setNegativeButton("取消", null)
                .show()

            tvExtractStatus.text = "提取成功：$uniqueNames 门课"
        } catch (e: Exception) {
            val msg = e.message ?: "提取失败，请确认已打开课表页面"
            tvExtractStatus.text = msg
            tvExtractStatus.setTextColor(Color.parseColor("#DC2626"))
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
