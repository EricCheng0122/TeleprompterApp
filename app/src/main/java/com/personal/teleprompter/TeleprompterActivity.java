package com.personal.teleprompter;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.view.Choreographer;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.personal.teleprompter.data.TeleprompterDatabase;

public class TeleprompterActivity extends AppCompatActivity {

    private static final float DEFAULT_FONT_SIZE = 76f;
    private static final float DEFAULT_LINE_SPACING = 1.0f;
    private static final int DEFAULT_SCROLL_SPEED = 6;

    private TextView tvContent, tvTimer, tvScriptTitle;
    private ScrollView scrollView;
    private RelativeLayout bottomBar;
    private View topInfoBar;
    private ImageView btnPlayPause;
    private View guideLine;

    private long scriptId = -1;
    private String currentScriptName = "";
    private String currentDate = "";
    private TeleprompterDatabase db;

    private boolean isPlaying = false;
    private boolean isMirror = false;
    private boolean isHighlight = false;
    private boolean isBold = false;
    private boolean isLandscapeLocked = false;
    private boolean pausedByTouch = false;      // 触摸导致的暂停（松手要恢复）
    private long touchDownTime = 0;             // 按下时间（区分短按点击 vs 长按按住）
    private boolean touchLongHold = false;      // 是否判定为长按/滑动按住
    private int scrollSpeed = DEFAULT_SCROLL_SPEED;
    private float fontSize = DEFAULT_FONT_SIZE;
    private float lineSpacing = DEFAULT_LINE_SPACING;
    private int margin = 32;
    private int delaySeconds = 0;
    private int textColor = Color.WHITE;
    private bgColor bgColorVal = bgColor.BLACK;
    private String[] linesArray;
    private View progressBar;
    private TextView tvProgress;
    private ImageView btnLandscapeLock;

    private enum bgColor { BLACK, DARK, WHITE }

    private Handler handler;
    private Choreographer.FrameCallback scrollFrameCallback;
    private long lastFrameTimeNanos = 0L;
    private float scrollRemainderPx = 0f;
    private boolean isFrameCallbackPosted = false;
    private Runnable delayRunnable;
    private Runnable timerRunnable;
    private long startTime;

    private SharedPreferences prefs;
    private Runnable touchHoldCheckRunnable;
    private View.OnTouchListener contentTouchListener;

    // ===== 5分钟无操作 → 5秒倒计时 → 息屏 =====
    private static final long IDLE_TIMEOUT_MS = 5 * 60 * 1000;      // 5分钟
    private static final long LOCK_COUNTDOWN_MS = 5000;             // 5秒
    private Runnable idleRunnable;
    private AlertDialog idleDialog;
    private Runnable idleCountdownRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_teleprompter);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();

        prefs = getSharedPreferences("tp_settings", MODE_PRIVATE);
        fontSize = prefs.getFloat("font_size", DEFAULT_FONT_SIZE);
        lineSpacing = prefs.getFloat("line_spacing", DEFAULT_LINE_SPACING);
        margin = prefs.getInt("margin", 32);
        delaySeconds = prefs.getInt("delay", 0);
        scrollSpeed = prefs.getInt("speed", DEFAULT_SCROLL_SPEED);
        isMirror = prefs.getBoolean("mirror", false);
        isHighlight = prefs.getBoolean("highlight", false);
        isBold = prefs.getBoolean("bold", false);
        isLandscapeLocked = prefs.getBoolean("landscape_lock", false);
        textColor = prefs.getInt("text_color", Color.WHITE);
        bgColorVal = bgColor.values()[prefs.getInt("bg_color_val", 0)];
        applyLandscapeLock();

        String lines = getIntent().getStringExtra("lines");

        scriptId = getIntent().getLongExtra("id", -1);
        currentScriptName = getIntent().getStringExtra("name");
        if (currentScriptName == null) currentScriptName = "";
        currentDate = getIntent().getStringExtra("date");
        if (currentDate == null) currentDate = "";
        db = new TeleprompterDatabase(this);
        if (currentDate.isEmpty() && scriptId > 0) {
            TeleprompterDatabase.ScriptInfo initial = db.getScriptById(scriptId);
            if (initial != null && initial.date != null) {
                currentDate = initial.date;
            }
        }

        initViews();
        updateScriptTitle(currentScriptName);
        setupContent(lines);
        applySettings();
        setupControls();
        setupHandlers();

        // 底栏默认可见（暂停状态）
        bottomBar.setVisibility(View.VISIBLE);

        // 恢复上次阅读位置
        restoreReadPosition();

        // 初始化无操作息屏定时器
        if (idleRunnable == null) {
            idleRunnable = this::showIdleWarning;
        }
        resetIdleTimer();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 自动息屏退出后重新切回时，恢复屏幕常亮
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // 从编辑页返回后，重新加载脚本内容
        if (scriptId > 0 && db != null) {
            TeleprompterDatabase.ScriptInfo script = db.getScriptById(scriptId);
            if (script != null && script.lines != null) {
                currentScriptName = script.name != null ? script.name : "";
                if (script.date != null && !script.date.isEmpty()) {
                    currentDate = script.date;
                }
                updateScriptTitle(currentScriptName);
                linesArray = script.lines.split("\n");
                applySettings();
                restoreReadPosition();
            }
        }
        hideSystemUI();
        resetIdleTimer();
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveReadPosition();
        stopFrameScroll();
        // 离开页面时取消定时器和弹窗，避免后台触发
        handler.removeCallbacks(idleRunnable);
        if (idleCountdownRunnable != null) {
            handler.removeCallbacks(idleCountdownRunnable);
        }
        if (idleDialog != null && idleDialog.isShowing()) {
            idleDialog.dismiss();
        }
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        // 任何用户操作（点击/触摸/按键）都重置5分钟计时
        // 如果倒计时弹窗已显示，则不重置（让倒计时正常走完）
        if (idleDialog == null || !idleDialog.isShowing()) {
            resetIdleTimer();
        }
    }

    private void resetIdleTimer() {
        if (handler == null || idleRunnable == null) return;
        handler.removeCallbacks(idleRunnable);
        handler.postDelayed(idleRunnable, IDLE_TIMEOUT_MS);
    }

    private void showIdleWarning() {
        // 防止重复弹
        if (idleDialog != null && idleDialog.isShowing()) return;

        View contentView = LayoutInflater.from(this).inflate(R.layout.dialog_idle_warning, null);
        TextView tvMsg = contentView.findViewById(R.id.tv_idle_msg);

        idleDialog = new MaterialAlertDialogBuilder(this)
                .setTitle("即将息屏")
                .setView(contentView)
                .setPositiveButton("取消", (d, w) -> {
                    if (idleCountdownRunnable != null) {
                        handler.removeCallbacks(idleCountdownRunnable);
                    }
                    resetIdleTimer();
                })
                .setCancelable(false)
                .create();
        idleDialog.setCanceledOnTouchOutside(false);
        idleDialog.show();

        // 5秒倒计时
        final int[] countdown = {5};
        tvMsg.setText(countdown[0] + "秒后将自动息屏，点击取消可继续");
        idleCountdownRunnable = new Runnable() {
            @Override
            public void run() {
                countdown[0]--;
                if (countdown[0] > 0 && idleDialog != null && idleDialog.isShowing()) {
                    tvMsg.setText(countdown[0] + "秒后将自动息屏，点击取消可继续");
                    handler.postDelayed(this, 1000);
                } else {
                    if (idleDialog != null && idleDialog.isShowing()) {
                        idleDialog.dismiss();
                    }
                    lockScreen();
                }
            }
        };
        handler.postDelayed(idleCountdownRunnable, 1000);
    }

    /**
     * 息屏：移除 keep_screen_on flag 并退到桌面，系统会按默认超时熄屏
     */
    private void lockScreen() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // 暂停播放
        if (isPlaying) {
            isPlaying = false;
            btnPlayPause.setImageResource(R.drawable.ic_play);
            bottomBar.setVisibility(View.VISIBLE);
            stopFrameScroll();
            handler.removeCallbacks(timerRunnable);
        }
        // 退到后台，让系统接管息屏
        moveTaskToBack(true);
        Toast.makeText(this, "已息屏", Toast.LENGTH_SHORT).show();
    }

    /**
     * 恢复上次阅读位置
     */
    private void restoreReadPosition() {
        if (scriptId > 0) {
            int savedY = prefs.getInt("read_pos_" + scriptId, 0);
            scrollView.post(() -> {
                if (savedY > 0 && scrollView.getChildAt(0) != null) {
                    int max = scrollView.getChildAt(0).getHeight() - scrollView.getHeight();
                    if (max > 0 && savedY <= max) {
                        scrollView.scrollTo(0, savedY);
                    }
                }
                updateProgress();
            });
        } else {
            scrollView.post(() -> updateProgress());
        }
    }

    /**
     * 保存当前阅读位置
     */
    private void saveReadPosition() {
        if (scriptId > 0 && scrollView != null) {
            prefs.edit().putInt("read_pos_" + scriptId, scrollView.getScrollY()).apply();
        }
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    private void initViews() {
        tvContent = findViewById(R.id.tv_content);
        scrollView = findViewById(R.id.scroll_view);
        bottomBar = findViewById(R.id.bottom_bar);
        topInfoBar = findViewById(R.id.top_info_bar);
        btnPlayPause = findViewById(R.id.btn_play_pause);
        tvTimer = findViewById(R.id.tv_timer);
        guideLine = findViewById(R.id.guide_line);
        progressBar = findViewById(R.id.progress_bar);
        tvProgress = findViewById(R.id.tv_progress);
        tvScriptTitle = findViewById(R.id.tv_script_title);
        btnLandscapeLock = findViewById(R.id.btn_landscape_lock);

        // 滚动时更新进度条和行号
        scrollView.getViewTreeObserver().addOnScrollChangedListener(() -> updateProgress());
    }

    private void updateScriptTitle(String name) {
        if (tvScriptTitle != null) {
            tvScriptTitle.setText(name == null || name.trim().isEmpty() ? "未命名脚本" : name);
        }
    }

    private void applyLandscapeLock() {
        if (isLandscapeLocked) {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else {
            setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        }
    }

    private void updateProgress() {
        if (scrollView.getChildAt(0) == null || linesArray == null || linesArray.length == 0) return;
        int max = scrollView.getChildAt(0).getHeight() - scrollView.getHeight();
        int cur = scrollView.getScrollY();
        float ratio = max > 0 ? (float) cur / max : 0f;
        if (ratio < 0) ratio = 0f;
        if (ratio > 1) ratio = 1f;

        // 进度条宽度
        int trackWidth = scrollView.getWidth();
        if (trackWidth > 0 && progressBar.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
            RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) progressBar.getLayoutParams();
            lp.width = (int) (trackWidth * ratio);
            progressBar.setLayoutParams(lp);
        }

        // 当前行号：走 Layout 精确换算（字号大会折行，不能按行高硬除）
        int idx = currentLineIndexForScroll();
        tvProgress.setText((idx + 1) + " / " + linesArray.length);
    }

    private void setupContent(String lines) {
        if (lines != null) {
            linesArray = lines.split("\n");
        }
    }

    private int getBgColor() {
        switch (bgColorVal) {
            case DARK: return Color.parseColor("#1A1A2E");
            case WHITE: return Color.WHITE;
            default: return Color.BLACK;
        }
    }

    private int dimColor(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        double brightness = r * 0.299 + g * 0.587 + b * 0.114;
        if (brightness > 128) {
            // 亮色文字 → 暗化
            return Color.argb(100, r, g, b);
        } else {
            // 暗色文字 → 提亮
            return Color.argb(100, (r + 255) / 2, (g + 255) / 2, (b + 255) / 2);
        }
    }

    private void applySettings() {
        tvContent.setTextSize(fontSize);
        tvContent.setLineSpacing(0, lineSpacing);
        tvContent.setTextColor(textColor);
        tvContent.setPadding(margin, margin, margin, margin);
        scrollView.setBackgroundColor(getBgColor());
        guideLine.setBackgroundColor(textColor == Color.WHITE ? 0x33FFFFFF : 0x33000000);
        tvContent.setScaleX(isMirror ? -1f : 1f);
        tvContent.setTypeface(null, isBold ? Typeface.BOLD : Typeface.NORMAL);

        // 重建文字（含或不含高亮）
        if (linesArray != null) {
            if (isHighlight) {
                buildHighlightedText();
            } else {
                tvContent.setText(String.join("\n", linesArray));
            }
        }

        // 底栏颜色适配
        boolean darkBg = getBgColor() != Color.WHITE;
        bottomBar.setBackgroundColor(0x80000000);
        int barColor = darkBg ? Color.WHITE : Color.BLACK;
        tvTimer.setTextColor(barColor);
        ((TextView) findViewById(R.id.btn_back)).setTextColor(barColor);
        ((TextView) findViewById(R.id.btn_edit)).setTextColor(barColor);
        ((TextView) findViewById(R.id.btn_setting)).setTextColor(barColor);
        btnPlayPause.setColorFilter(barColor);
        btnLandscapeLock.setColorFilter(barColor);
        // 顶部信息栏始终使用深色半透明底，保证在所有配色下都清晰
        topInfoBar.setBackgroundColor(0x66000000);
        tvScriptTitle.setTextColor(Color.WHITE);
        tvProgress.setTextColor(0xD9FFFFFF);
        progressBar.setBackgroundColor(0xCCFFFFFF);

        // 底部加半屏额外空白，让最后一行能滚到屏幕中上方（引导线位置）
        applyBottomPaddingExtra();
        updateProgress();
    }

    /**
     * 给文字底部加半屏高度的空白，让最后一行能滚动到屏幕中上方
     * 需要等 ScrollView 高度测量完再设置
     */
    private void applyBottomPaddingExtra() {
        scrollView.post(() -> {
            int svHeight = scrollView.getHeight();
            if (svHeight > 0) {
                int extraBottom = svHeight / 2;
                tvContent.setPadding(margin, margin, margin, margin + extraBottom);
            }
        });
    }

    private void buildHighlightedText() {
        if (linesArray == null || linesArray.length == 0) return;
        String fullText = String.join("\n", linesArray);
        SpannableStringBuilder builder = new SpannableStringBuilder(fullText);
        int dimColor = dimColor(textColor);

        int start = 0;
        for (int i = 0; i < linesArray.length; i++) {
            int end = start + linesArray[i].length();
            if (i % 2 == 0 && end > start) {
                builder.setSpan(new ForegroundColorSpan(dimColor),
                        start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            start = end + 1; // +1 for \n
        }
        tvContent.setText(builder);
    }

    /** 屏幕中心位置对应的逻辑行号（已考虑自动折行） */
    private int currentLineIndexForScroll() {
        if (linesArray == null || linesArray.length == 0) return 0;
        if (tvContent.getLayout() == null) return 0;
        int svHeight = scrollView.getHeight();
        if (svHeight <= 0) return 0;
        int centerY = scrollView.getScrollY() + svHeight / 2 - tvContent.getPaddingTop();
        if (centerY < 0) centerY = 0;
        int visualLine = tvContent.getLayout().getLineForVertical(centerY);
        int offset = tvContent.getLayout().getLineStart(visualLine);
        return lineIndexForOffset(offset);
    }

    /** 字符 offset 落在第几个逻辑行 */
    private int lineIndexForOffset(int offset) {
        if (linesArray == null || linesArray.length == 0) return 0;
        int acc = 0;
        for (int i = 0; i < linesArray.length; i++) {
            int end = acc + linesArray[i].length();
            if (offset <= end) return i;
            acc = end + 1;
        }
        return linesArray.length - 1;
    }

    private void setupControls() {
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_edit).setOnClickListener(v -> {
            if (isPlaying) togglePlay();
            Intent intent = new Intent(this, EditActivity.class);
            intent.putExtra("id", scriptId);
            intent.putExtra("name", currentScriptName);
            intent.putExtra("lines", linesArray != null ? String.join("\n", linesArray) : "");
            startActivity(intent);
        });
        View btnShotNext = findViewById(R.id.btn_shot_next);
        if (btnShotNext != null) {
            btnShotNext.setOnClickListener(v -> markShotAndFinish());
        }
        findViewById(R.id.btn_setting).setOnClickListener(v -> showSettingsDialog());
        btnPlayPause.setOnClickListener(v -> togglePlay());

        // 横屏锁定按钮
        btnLandscapeLock.setOnClickListener(v -> {
            isLandscapeLocked = !isLandscapeLocked;
            applyLandscapeLock();
            updateLandscapeLockIcon();
            prefs.edit().putBoolean("landscape_lock", isLandscapeLocked).apply();
            Toast.makeText(this, isLandscapeLocked ? "已锁定横屏" : "已解锁旋转", Toast.LENGTH_SHORT).show();
        });
        updateLandscapeLockIcon();

        // 全屏点击 = 播放/暂停（短按）
        scrollView.setOnClickListener(v -> togglePlay());
        tvContent.setOnClickListener(v -> togglePlay());

        // 按住屏幕 = 暂停滚动；松手 = 继续滚动（不动 isPlaying 状态，不弹底栏）
        contentTouchListener = (v, event) -> {
            int action = event.getAction();
            if (action == MotionEvent.ACTION_DOWN) {
                touchDownTime = System.currentTimeMillis();
                touchLongHold = false;
                pausedByTouch = false;
                // 200ms 后还没松手，判定为"按住操作"→暂停滚动
                if (touchHoldCheckRunnable == null) {
                    touchHoldCheckRunnable = () -> triggerTouchPause();
                } else {
                    handler.removeCallbacks(touchHoldCheckRunnable);
                }
                handler.postDelayed(touchHoldCheckRunnable, 200);
            } else if (action == MotionEvent.ACTION_MOVE) {
                // 一旦发生滑动，立刻按长按处理（不用等200ms）
                if (!touchLongHold) {
                    handler.removeCallbacks(touchHoldCheckRunnable);
                    triggerTouchPause();
                }
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                handler.removeCallbacks(touchHoldCheckRunnable);
                if (touchLongHold) {
                    // 长按/滑动松开 → 如果是触摸导致的暂停，恢复滚动（不弹底栏）
                    if (pausedByTouch) {
                        resumeScrollOnly();
                    }
                    touchLongHold = false;
                    pausedByTouch = false;
                }
            }
            return false; // 不拦截，让 onClick 正常处理短按
        };
        scrollView.setOnTouchListener(contentTouchListener);
        tvContent.setOnTouchListener(contentTouchListener);
    }

    /**
     * 触摸导致的暂停：只停止滚动，不切换 isPlaying 状态，不显示底栏
     */
    private void triggerTouchPause() {
        if (isPlaying && !touchLongHold) {
            stopFrameScroll();
            pausedByTouch = true;
            touchLongHold = true;
        } else {
            touchLongHold = true;
        }
    }

    /**
     * 松手恢复滚动：直接恢复 VSync 帧回调，不切换状态、不隐藏底栏
     */
    private void resumeScrollOnly() {
        if (isPlaying) {
            startFrameScroll();
        }
    }

    private float getScrollSpeedPxPerSec() {
        // 保持与原 1~10 档完全一致的实际速度曲线（5 档 ≈ 165px/s，6 档 ≈ 231px/s）
        if (scrollSpeed <= 5) {
            return scrollSpeed * 33.0f;
        } else {
            return (2 + (scrollSpeed - 5)) / 0.013f;
        }
    }

    private void startFrameScroll() {
        if (scrollFrameCallback == null || isFrameCallbackPosted) return;
        lastFrameTimeNanos = 0L;
        scrollRemainderPx = 0f;
        isFrameCallbackPosted = true;
        Choreographer.getInstance().postFrameCallback(scrollFrameCallback);
    }

    private void stopFrameScroll() {
        if (scrollFrameCallback != null && isFrameCallbackPosted) {
            Choreographer.getInstance().removeFrameCallback(scrollFrameCallback);
            isFrameCallbackPosted = false;
        }
        lastFrameTimeNanos = 0L;
    }

    /**
     * 标记当前脚本为已拍，并直接返回脚本列表方便现场选下一条
     */
    private void markShotAndFinish() {
        if (isPlaying) togglePlay();
        saveReadPosition();
        if (scriptId > 0 && db != null) {
            db.setShot(scriptId, true);
            Toast.makeText(this, "已标记为已拍 ✓", Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    private void updateLandscapeLockIcon() {
        btnLandscapeLock.setImageResource(isLandscapeLocked ? R.drawable.ic_lock_on : R.drawable.ic_lock_off);
    }

    private void setupHandlers() {
        handler = new Handler(Looper.getMainLooper());

        // 使用 Choreographer 按 VSync 帧同步 + 亚像素累计位移，在 90Hz/120Hz 高刷屏上满帧丝滑滚动
        scrollFrameCallback = new Choreographer.FrameCallback() {
            @Override
            public void doFrame(long frameTimeNanos) {
                if (!isPlaying || pausedByTouch) {
                    isFrameCallbackPosted = false;
                    lastFrameTimeNanos = 0L;
                    return;
                }
                if (lastFrameTimeNanos != 0L) {
                    float dtSec = (frameTimeNanos - lastFrameTimeNanos) / 1_000_000_000f;
                    // 防止切后台或卡顿恢复时一次性跳太远
                    if (dtSec > 0.05f) dtSec = 0.05f;
                    if (dtSec > 0f) {
                        scrollRemainderPx += getScrollSpeedPxPerSec() * dtSec;
                        int dy = (int) scrollRemainderPx;
                        if (dy >= 1) {
                            scrollRemainderPx -= dy;
                            scrollView.scrollBy(0, dy);
                        }
                    }
                }
                lastFrameTimeNanos = frameTimeNanos;

                if (scrollView.getChildAt(0) != null) {
                    int max = scrollView.getChildAt(0).getHeight() - scrollView.getHeight();
                    if (scrollView.getScrollY() >= max - 5) {
                        isFrameCallbackPosted = false;
                        togglePlay();
                        return;
                    }
                }
                Choreographer.getInstance().postFrameCallback(this);
            }
        };

        timerRunnable = new Runnable() {
            @Override public void run() {
                long elapsed = (SystemClock.elapsedRealtime() - startTime) / 1000;
                int mm = (int)(elapsed / 60);
                int ss = (int)(elapsed % 60);
                tvTimer.setText(String.format("%02d:%02d", mm, ss));
                handler.postDelayed(this, 500);
            }
        };
    }

    private void togglePlay() {
        isPlaying = !isPlaying;
        if (isPlaying) {
            btnPlayPause.setImageResource(R.drawable.ic_pause);
            // 一旦开始播放，清除触摸暂停标记（避免因主动恢复播放后，松手又被错误暂停）
            pausedByTouch = false;
            touchLongHold = false;
            handler.removeCallbacks(touchHoldCheckRunnable);
            // 到底了先回顶
            if (scrollView.getChildAt(0) != null) {
                int max = scrollView.getChildAt(0).getHeight() - scrollView.getHeight();
                if (scrollView.getScrollY() >= max - 5) {
                    scrollView.fullScroll(ScrollView.FOCUS_UP);
                }
            }
            // 隐藏底栏
            hideReadingChrome();
            // 延迟启动
            if (delaySeconds > 0) {
                Toast.makeText(this, delaySeconds + "秒后开始", Toast.LENGTH_SHORT).show();
                delayRunnable = () -> { if (isPlaying) startScrollAndTimer(); };
                handler.postDelayed(delayRunnable, delaySeconds * 1000L);
            } else {
                startScrollAndTimer();
            }
        } else {
            btnPlayPause.setImageResource(R.drawable.ic_play);
            // 显示底栏
            showReadingChrome();
            stopFrameScroll();
            handler.removeCallbacks(delayRunnable);
            handler.removeCallbacks(timerRunnable);
        }
    }

    private void startScrollAndTimer() {
        startTime = SystemClock.elapsedRealtime();
        handler.post(timerRunnable);
        startFrameScroll();
    }

    /** 播放时只保留字幕，顶部脚本名和底部控制栏改为覆盖式并自动隐藏 */
    private void hideReadingChrome() {
        if (topInfoBar != null) topInfoBar.setVisibility(View.GONE);
        if (bottomBar != null) bottomBar.setVisibility(View.GONE);
    }

    private void showReadingChrome() {
        if (topInfoBar != null) topInfoBar.setVisibility(View.VISIBLE);
        if (bottomBar != null) bottomBar.setVisibility(View.VISIBLE);
    }

    private void showSettingsDialog() {
        View dv = LayoutInflater.from(this).inflate(R.layout.dialog_setting, null);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle("设置")
                .setView(dv)
                .setNegativeButton("关闭", null)
                .create();

        // 字号 (12 ~ 100)
        TextView tvFont = dv.findViewById(R.id.tv_font_val);
        tvFont.setText(String.valueOf((int) fontSize));
        dv.findViewById(R.id.btn_font_minus).setOnClickListener(v -> {
            if (fontSize > 12) { fontSize -= 1; tvFont.setText(String.valueOf((int) fontSize)); applySettings(); saveSettings(); }
        });
        dv.findViewById(R.id.btn_font_plus).setOnClickListener(v -> {
            if (fontSize < 100) { fontSize += 1; tvFont.setText(String.valueOf((int) fontSize)); applySettings(); saveSettings(); }
        });

        // 字号快捷按钮（贴合 1~3 米实拍常用大字号）
        int[] presetIds = {R.id.btn_font_preset_20, R.id.btn_font_preset_19, R.id.btn_font_preset_17, R.id.btn_font_preset_15};
        int[] presetVals = {60, 76, 88, 100};
        for (int i = 0; i < presetIds.length; i++) {
            final int val = presetVals[i];
            TextView presetBtn = dv.findViewById(presetIds[i]);
            if (presetBtn != null) {
                presetBtn.setOnClickListener(v -> {
                    fontSize = val;
                    tvFont.setText(String.valueOf((int) fontSize));
                    applySettings();
                    saveSettings();
                });
            }
        }

        // 速度
        TextView tvSpeed = dv.findViewById(R.id.tv_speed_val);
        tvSpeed.setText(String.valueOf(scrollSpeed));
        dv.findViewById(R.id.btn_speed_minus).setOnClickListener(v -> {
            if (scrollSpeed > 1) { scrollSpeed--; tvSpeed.setText(String.valueOf(scrollSpeed)); saveSettings(); }
        });
        dv.findViewById(R.id.btn_speed_plus).setOnClickListener(v -> {
            if (scrollSpeed < 10) { scrollSpeed++; tvSpeed.setText(String.valueOf(scrollSpeed)); saveSettings(); }
        });

        // 行距
        TextView tvSpace = dv.findViewById(R.id.tv_space_val);
        tvSpace.setText(String.format("%.1f", lineSpacing));
        dv.findViewById(R.id.btn_space_minus).setOnClickListener(v -> {
            if (lineSpacing > 0.5f) { lineSpacing -= 0.1f; tvSpace.setText(String.format("%.1f", lineSpacing)); applySettings(); saveSettings(); }
        });
        dv.findViewById(R.id.btn_space_plus).setOnClickListener(v -> {
            if (lineSpacing < 3.0f) { lineSpacing += 0.1f; tvSpace.setText(String.format("%.1f", lineSpacing)); applySettings(); saveSettings(); }
        });

        TextView btnResetDefaults = dv.findViewById(R.id.btn_reset_defaults);
        if (btnResetDefaults != null) {
            btnResetDefaults.setOnClickListener(v -> {
                fontSize = DEFAULT_FONT_SIZE;
                lineSpacing = DEFAULT_LINE_SPACING;
                scrollSpeed = DEFAULT_SCROLL_SPEED;
                tvFont.setText(String.valueOf((int) fontSize));
                tvSpace.setText(String.format(java.util.Locale.US, "%.1f", lineSpacing));
                tvSpeed.setText(String.valueOf(scrollSpeed));
                applySettings();
                saveSettings();
                Toast.makeText(this, "已恢复默认字号、行间距和速度", Toast.LENGTH_SHORT).show();
            });
        }

        // 边距
        TextView tvMargin = dv.findViewById(R.id.tv_margin_val);
        tvMargin.setText(String.valueOf(margin));
        dv.findViewById(R.id.btn_margin_minus).setOnClickListener(v -> {
            if (margin > 0) { margin -= 4; tvMargin.setText(String.valueOf(margin)); applySettings(); saveSettings(); }
        });
        dv.findViewById(R.id.btn_margin_plus).setOnClickListener(v -> {
            if (margin < 80) { margin += 4; tvMargin.setText(String.valueOf(margin)); applySettings(); saveSettings(); }
        });

        // 延迟
        TextView tvDelay = dv.findViewById(R.id.tv_delay_val);
        tvDelay.setText(String.valueOf(delaySeconds));
        dv.findViewById(R.id.btn_delay_minus).setOnClickListener(v -> {
            if (delaySeconds > 0) { delaySeconds--; tvDelay.setText(String.valueOf(delaySeconds)); saveSettings(); }
        });
        dv.findViewById(R.id.btn_delay_plus).setOnClickListener(v -> {
            if (delaySeconds < 15) { delaySeconds++; tvDelay.setText(String.valueOf(delaySeconds)); saveSettings(); }
        });

        // 颜色
        int[][] colors = {
            {Color.WHITE, 0},         // 白/黑
            {Color.WHITE, 1},         // 白/深蓝
            {Color.BLACK, 2},         // 黑/白
            {Color.parseColor("#FFD54F"), 0},  // 黄/黑
            {Color.parseColor("#66BB6A"), 0},  // 绿/黑
            {Color.parseColor("#42A5F5"), 2},  // 蓝/白
        };
        int[] colorIds = {R.id.color_white_black, R.id.color_white_dark, R.id.color_black_white,
            R.id.color_yellow_black, R.id.color_green_black, R.id.color_blue_white};

        // 刷新选中态
        java.util.function.Consumer<Integer> refreshColorSelection = selectedIdx -> {
            for (int i = 0; i < colorIds.length; i++) {
                TextView btn = dv.findViewById(colorIds[i]);
                if (btn == null) continue;
                if (i == selectedIdx) {
                    // 选中态只叠加边框，保留按钮本身的配色
                    btn.setForeground(AppCompatResources.getDrawable(
                            TeleprompterActivity.this, R.drawable.color_btn_selected_bg));
                    if (btn.getText().length() > 0 && btn.getText().charAt(btn.getText().length() - 1) != '✓') {
                        btn.setText(btn.getText() + " ✓");
                    }
                } else {
                    btn.setForeground(null);
                    CharSequence cs = btn.getText();
                    if (cs != null && cs.length() > 0 && cs.charAt(cs.length() - 1) == '✓') {
                        btn.setText(cs.subSequence(0, cs.length() - 2));
                    }
                }
            }
        };

        // 找当前选中的索引
        int curSel = -1;
        for (int i = 0; i < colors.length; i++) {
            if (colors[i][0] == textColor && colors[i][1] == bgColorVal.ordinal()) {
                curSel = i; break;
            }
        }
        refreshColorSelection.accept(curSel);

        for (int i = 0; i < colorIds.length; i++) {
            final int idx = i;
            dv.findViewById(colorIds[i]).setOnClickListener(v -> {
                textColor = colors[idx][0];
                bgColorVal = bgColor.values()[colors[idx][1]];
                applySettings();
                saveSettings();
                refreshColorSelection.accept(idx);
            });
        }

        // 镜像
        SwitchCompat swMirror = dv.findViewById(R.id.switch_mirror);
        swMirror.setChecked(isMirror);
        swMirror.setOnCheckedChangeListener((b, c) -> { isMirror = c; applySettings(); saveSettings(); });

        // 高亮
        SwitchCompat swHL = dv.findViewById(R.id.switch_highlight);
        swHL.setChecked(isHighlight);
        swHL.setOnCheckedChangeListener((b, c) -> {
            isHighlight = c;
            applySettings();
            saveSettings();
        });

        // 加粗
        SwitchCompat swBold = dv.findViewById(R.id.switch_bold);
        swBold.setChecked(isBold);
        swBold.setOnCheckedChangeListener((b, c) -> {
            isBold = c;
            applySettings();
            saveSettings();
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.94f);
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.86f);
            dialog.getWindow().setLayout(width, height);
        }
    }

    private void saveSettings() {
        prefs.edit()
            .putFloat("font_size", fontSize)
            .putFloat("line_spacing", lineSpacing)
            .putInt("margin", margin)
            .putInt("delay", delaySeconds)
            .putInt("speed", scrollSpeed)
            .putInt("text_color", textColor)
            .putInt("bg_color_val", bgColorVal.ordinal())
            .putBoolean("mirror", isMirror)
            .putBoolean("highlight", isHighlight)
            .putBoolean("bold", isBold)
            .putBoolean("landscape_lock", isLandscapeLocked)
            .apply();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUI();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopFrameScroll();
        if (handler != null) {
            handler.removeCallbacks(timerRunnable);
            handler.removeCallbacks(delayRunnable);
            handler.removeCallbacks(idleRunnable);
            if (idleCountdownRunnable != null) {
                handler.removeCallbacks(idleCountdownRunnable);
            }
            if (touchHoldCheckRunnable != null) {
                handler.removeCallbacks(touchHoldCheckRunnable);
            }
        }
        if (idleDialog != null && idleDialog.isShowing()) {
            idleDialog.dismiss();
        }
    }

    @Override
    @SuppressLint("MissingSuperCall")
    public void onBackPressed() {
        if (isPlaying) {
            togglePlay();
        } else if (bottomBar.getVisibility() == View.VISIBLE) {
            finish();
        } else {
            showReadingChrome();
        }
    }
}
