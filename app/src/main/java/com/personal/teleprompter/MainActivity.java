package com.personal.teleprompter;

import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.personal.teleprompter.data.TeleprompterDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final String IMPORT_PREFS = "import_settings";
    private static final String KEY_SCAN_TREE = "scan_tree_uri";

    private TeleprompterDatabase db;
    private DateAdapter adapter;
    private TextView tvEmpty;
    private View btnScanFolder;
    private SharedPreferences importPrefs;
    private boolean scanning;

    private final ActivityResultLauncher<String[]> openFileLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    importJson(uri);
                }
            });

    private final ActivityResultLauncher<Uri> openFolderLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
                if (uri == null) return;
                try {
                    getContentResolver().takePersistableUriPermission(
                            uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) {
                    // Some document providers do not offer persistent grants.
                }
                importPrefs.edit().putString(KEY_SCAN_TREE, uri.toString()).apply();
                Toast.makeText(this, "文件夹已记住，以后点击即可扫描", Toast.LENGTH_LONG).show();
                scanFolder(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        db = new TeleprompterDatabase(this);
        importPrefs = getSharedPreferences(IMPORT_PREFS, MODE_PRIVATE);
        tvEmpty = findViewById(R.id.tv_empty);
        btnScanFolder = findViewById(R.id.btn_scan_folder);

        RecyclerView recyclerView = findViewById(R.id.recycler_dates);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new DateAdapter();
        recyclerView.setAdapter(adapter);

        findViewById(R.id.btn_search_entry).setOnClickListener(v -> {
            startActivity(new Intent(MainActivity.this, SearchActivity.class));
        });

        ExtendedFloatingActionButton fabImport = findViewById(R.id.fab_import);
        fabImport.setOnClickListener(v -> {
            openFileLauncher.launch(new String[]{"application/json", "text/plain", "*/*"});
        });
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView rv, int dx, int dy) {
                if (dy > 8 && fabImport.isExtended()) {
                    fabImport.shrink();
                } else if (dy < -8 && !fabImport.isExtended()) {
                    fabImport.extend();
                }
            }
        });

        btnScanFolder.setOnClickListener(v -> scanSavedFolder());
        btnScanFolder.setOnLongClickListener(v -> {
            importPrefs.edit().remove(KEY_SCAN_TREE).apply();
            Toast.makeText(this, "请重新选择要扫描的文件夹", Toast.LENGTH_SHORT).show();
            openFolderLauncher.launch(null);
            return true;
        });

        loadData();
        handleIncomingImport(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        loadData();
        handleIncomingImport(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadData();
    }

    private void loadData() {
        List<TeleprompterDatabase.DateInfo> dates = db.getAllDates();
        adapter.setDates(dates);
        tvEmpty.setVisibility(dates.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void importJson(Uri uri) {
        try {
            String raw = readText(uri);
            JsonInfo info = parseJsonInfo(raw);
            TeleprompterDatabase.DateInfo existing = findDate(info.date);
            if (existing == null) {
                performJsonImport(raw, info);
                return;
            }

            new MaterialAlertDialogBuilder(this)
                    .setTitle("覆盖已有日期？")
                    .setMessage("日期 " + info.date + " 已有 " + existing.scriptCount
                            + " 个脚本。重新导入会覆盖当天脚本，并清除已拍摄状态。")
                    .setPositiveButton("覆盖导入", (d, w) -> performJsonImport(raw, info))
                    .setNegativeButton("取消", null)
                    .show();
        } catch (Exception e) {
            Toast.makeText(this, "导入失败：" + readableMessage(e), Toast.LENGTH_LONG).show();
        }
    }

    private void performJsonImport(String raw, JsonInfo info) {
        try {
            db.importFromJson(raw);
            loadData();
            Toast.makeText(this, "已导入 " + info.date + "：" + info.scriptCount + " 个脚本",
                    Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "导入失败：" + readableMessage(e), Toast.LENGTH_LONG).show();
        }
    }

    private String readText(Uri uri) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = getContentResolver().openInputStream(uri);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
        }
        return sb.toString();
    }

    private JsonInfo parseJsonInfo(String raw) throws Exception {
        JSONObject json = new JSONObject(raw);
        String date = json.optString("date", "").trim();
        JSONArray scripts = json.optJSONArray("scripts");
        if (date.isEmpty()) throw new Exception("JSON 缺少 date 字段");
        if (scripts == null) throw new Exception("JSON 缺少 scripts 数组");
        return new JsonInfo(date, scripts.length());
    }

    private TeleprompterDatabase.DateInfo findDate(String date) {
        for (TeleprompterDatabase.DateInfo info : db.getAllDates()) {
            if (date.equals(info.date)) return info;
        }
        return null;
    }

    private String readableMessage(Exception e) {
        String message = e.getMessage();
        return message == null || message.trim().isEmpty() ? e.getClass().getSimpleName() : message;
    }

    private void handleIncomingImport(Intent intent) {
        if (intent == null) return;

        Uri uri = null;
        if (Intent.ACTION_VIEW.equals(intent.getAction())) {
            uri = intent.getData();
        } else if (Intent.ACTION_SEND.equals(intent.getAction())) {
            uri = getSharedUri(intent);
        }
        if (uri == null && intent.getClipData() != null
                && intent.getClipData().getItemCount() > 0) {
            uri = intent.getClipData().getItemAt(0).getUri();
        }

        if (uri != null) {
            // Consume the intent so a configuration change cannot import the same file twice.
            setIntent(new Intent());
            importJson(uri);
        }
    }

    @SuppressWarnings("deprecation")
    private Uri getSharedUri(Intent intent) {
        Object stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        if (stream instanceof Uri) return (Uri) stream;
        ClipData clipData = intent.getClipData();
        if (clipData != null && clipData.getItemCount() > 0) {
            return clipData.getItemAt(0).getUri();
        }
        return null;
    }

    private void scanSavedFolder() {
        if (scanning) return;
        String saved = importPrefs.getString(KEY_SCAN_TREE, null);
        if (saved == null || saved.isEmpty()) {
            openFolderLauncher.launch(null);
            return;
        }
        scanFolder(Uri.parse(saved));
    }

    private void scanFolder(Uri treeUri) {
        if (scanning) return;
        scanning = true;
        btnScanFolder.setEnabled(false);
        Toast.makeText(this, "正在扫描文件夹...", Toast.LENGTH_SHORT).show();

        new Thread(() -> {
            int imported = 0;
            int skippedOld = 0;
            int skippedExisting = 0;
            int failed = 0;
            String latestDate = null;
            String fatalError = null;
            boolean permissionLost = false;

            Set<String> knownDates = new HashSet<>();
            for (TeleprompterDatabase.DateInfo dateInfo : db.getAllDates()) {
                knownDates.add(dateInfo.date);
            }

            try {
                String rootId = DocumentsContract.getTreeDocumentId(treeUri);
                Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootId);
                String[] projection = {
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE
                };

                try (Cursor cursor = getContentResolver().query(
                        childrenUri, projection, null, null, null)) {
                    if (cursor == null) throw new Exception("无法读取所选文件夹");

                    int idCol = cursor.getColumnIndexOrThrow(
                            DocumentsContract.Document.COLUMN_DOCUMENT_ID);
                    int nameCol = cursor.getColumnIndexOrThrow(
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME);
                    int mimeCol = cursor.getColumnIndexOrThrow(
                            DocumentsContract.Document.COLUMN_MIME_TYPE);

                    while (cursor.moveToNext()) {
                        String name = cursor.getString(nameCol);
                        String mime = cursor.getString(mimeCol);
                        String lowerName = name == null ? "" : name.toLowerCase(Locale.ROOT);
                        boolean isJson = lowerName.endsWith(".json")
                                || "application/json".equals(mime);
                        if (!isJson) continue;

                        Uri fileUri = DocumentsContract.buildDocumentUriUsingTree(
                                treeUri, cursor.getString(idCol));
                        try {
                            String raw = readText(fileUri);
                            JsonInfo info = parseJsonInfo(raw);
                            if (isBeforeToday(info.date)) {
                                skippedOld++;
                                continue;
                            }
                            if (knownDates.contains(info.date)) {
                                skippedExisting++;
                                continue;
                            }

                            db.importFromJson(raw);
                            knownDates.add(info.date);
                            imported++;
                            if (latestDate == null || info.date.compareTo(latestDate) > 0) {
                                latestDate = info.date;
                            }
                        } catch (Exception ignored) {
                            failed++;
                        }
                    }
                }
            } catch (SecurityException e) {
                permissionLost = true;
            } catch (Exception e) {
                fatalError = readableMessage(e);
            }

            final int importedCount = imported;
            final int skippedOldCount = skippedOld;
            final int skippedCount = skippedExisting;
            final int failedCount = failed;
            final String newestDate = latestDate;
            final String scanError = fatalError;
            final boolean needFolderAgain = permissionLost;

            runOnUiThread(() -> {
                scanning = false;
                btnScanFolder.setEnabled(true);
                if (isFinishing() || isDestroyed()) return;

                if (needFolderAgain) {
                    importPrefs.edit().remove(KEY_SCAN_TREE).apply();
                    Toast.makeText(this, "文件夹访问权限已失效，请重新选择",
                            Toast.LENGTH_LONG).show();
                    openFolderLauncher.launch(null);
                    return;
                }

                loadData();
                if (scanError != null) {
                    new MaterialAlertDialogBuilder(this)
                            .setTitle("扫描失败")
                            .setMessage(scanError)
                            .setPositiveButton("知道了", null)
                            .show();
                    return;
                }
                showScanResult(importedCount, skippedOldCount, skippedCount, failedCount, newestDate);
            });
        }, "teleprompter-folder-scan").start();
    }

    private boolean isBeforeToday(String date) {
        if (date == null || date.length() != 4) return false;
        try {
            int month = Integer.parseInt(date.substring(0, 2));
            int day = Integer.parseInt(date.substring(2, 4));
            if (month < 1 || month > 12 || day < 1 || day > 31) return false;

            Calendar today = Calendar.getInstance();
            int todayYear = today.get(Calendar.YEAR);
            int todayDayOfYear = today.get(Calendar.DAY_OF_YEAR);
            int daysInYear = today.getActualMaximum(Calendar.DAY_OF_YEAR);

            Calendar fileDate = Calendar.getInstance();
            fileDate.clear();
            fileDate.setLenient(false);
            fileDate.set(todayYear, month - 1, day);
            int fileDayOfYear = fileDate.get(Calendar.DAY_OF_YEAR);

            // MMDD has no year. Use the nearest occurrence to handle a December-to-January wrap.
            int delta = fileDayOfYear - todayDayOfYear;
            int halfYear = daysInYear / 2;
            if (delta > halfYear) {
                delta -= daysInYear;
            } else if (delta < -halfYear) {
                delta += daysInYear;
            }
            return delta < 0;
        } catch (Exception ignored) {
            // Invalid dates are left to normal JSON validation.
            return false;
        }
    }

    private void showScanResult(int imported, int skippedOld, int skipped, int failed,
                                String newestDate) {
        StringBuilder message = new StringBuilder();
        message.append("新增导入：").append(imported).append(" 个日期");
        if (skippedOld > 0) {
            message.append("\n早于今天并跳过：").append(skippedOld).append(" 个日期");
        }
        if (skipped > 0) {
            message.append("\n已存在并跳过：").append(skipped).append(" 个日期");
        }
        if (failed > 0) {
            message.append("\n无法识别：").append(failed).append(" 个文件");
        }
        if (imported == 0 && skippedOld == 0 && skipped == 0 && failed == 0) {
            message.append("\n文件夹中没有找到 JSON 文件");
        }

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle("扫描完成")
                .setMessage(message.toString())
                .setNegativeButton("关闭", null);
        if (newestDate != null) {
            builder.setPositiveButton("查看 " + newestDate, (d, w) -> {
                Intent intent = new Intent(this, ScriptListActivity.class);
                intent.putExtra("date", newestDate);
                startActivity(intent);
            });
        } else {
            builder.setPositiveButton("知道了", null);
        }
        builder.show();
    }

    private static class JsonInfo {
        final String date;
        final int scriptCount;

        JsonInfo(String date, int scriptCount) {
            this.date = date;
            this.scriptCount = scriptCount;
        }
    }

    // ===== 日期列表适配器 =====
    private class DateAdapter extends RecyclerView.Adapter<DateAdapter.DateVH> {
        private List<TeleprompterDatabase.DateInfo> dates = new java.util.ArrayList<>();

        void setDates(List<TeleprompterDatabase.DateInfo> list) {
            dates = list;
            notifyDataSetChanged();
        }

        @Override
        public DateVH onCreateViewHolder(ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_date, parent, false);
            return new DateVH(view);
        }

        @Override
        public void onBindViewHolder(DateVH holder, int position) {
            TeleprompterDatabase.DateInfo info = dates.get(position);
            holder.tvDate.setText(info.date);
            holder.tvSummary.setText(info.scriptCount + " 个脚本 · " + info.totalLines + " 行台词");

            boolean allShot = info.scriptCount > 0 && info.shotCount >= info.scriptCount;
            holder.tvShotProgress.setText(allShot
                    ? "全部拍完"
                    : "已拍 " + info.shotCount + "/" + info.scriptCount);
            holder.tvShotProgress.setTextColor(allShot ? 0xFF2E7D32 : 0xFF2563EB);
            holder.tvShotProgress.setBackgroundResource(
                    allShot ? R.drawable.badge_success_bg : R.drawable.badge_primary_bg);
            if (holder.pbShotProgress != null) {
                int max = Math.max(info.scriptCount, 1);
                int prog = Math.min(info.shotCount, max);
                holder.pbShotProgress.setMax(max);
                holder.pbShotProgress.setProgress(prog);
                holder.pbShotProgress.setProgressTintList(
                        android.content.res.ColorStateList.valueOf(allShot ? 0xFF2E7D32 : 0xFF2563EB));
            }
            if (info.actors != null && !info.actors.isEmpty()) {
                holder.tvActors.setText("演员：" + info.actors);
                holder.tvActors.setVisibility(View.VISIBLE);
            } else {
                holder.tvActors.setVisibility(View.GONE);
            }

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, ScriptListActivity.class);
                intent.putExtra("date", info.date);
                startActivity(intent);
            });

            holder.btnDelete.setOnClickListener(v -> {
                new MaterialAlertDialogBuilder(MainActivity.this)
                        .setTitle("删除确认")
                        .setMessage("确定删除 " + info.date + " 的所有提词吗？")
                        .setPositiveButton("删除", (d, w) -> {
                            db.deleteByDate(info.date);
                            loadData();
                            Toast.makeText(MainActivity.this, "已删除 " + info.date + " 的提词", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("取消", null)
                        .show();
            });
        }

        @Override
        public int getItemCount() {
            return dates.size();
        }

        class DateVH extends RecyclerView.ViewHolder {
            TextView tvDate, tvSummary, tvActors, tvShotProgress;
            LinearLayout btnDelete;
            android.widget.ProgressBar pbShotProgress;

            DateVH(View itemView) {
                super(itemView);
                tvDate = itemView.findViewById(R.id.tv_date);
                tvSummary = itemView.findViewById(R.id.tv_summary);
                tvActors = itemView.findViewById(R.id.tv_actors);
                btnDelete = itemView.findViewById(R.id.btn_delete);
                tvShotProgress = itemView.findViewById(R.id.tv_shot_progress);
                pbShotProgress = itemView.findViewById(R.id.pb_shot_progress);
            }
        }
    }
}
