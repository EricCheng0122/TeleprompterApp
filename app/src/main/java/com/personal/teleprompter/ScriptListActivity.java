package com.personal.teleprompter;

import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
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

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ScriptListActivity extends AppCompatActivity {

    private TeleprompterDatabase db;
    private ScriptAdapter adapter;
    private String date;

    /** 是否只显示未拍摄的脚本 */
    private boolean onlyUnshot = false;
    /** 当前日期的全部脚本（未过滤），用于统计和筛选切换 */
    private List<TeleprompterDatabase.ScriptInfo> allScripts = new ArrayList<>();
    private TextView tvFilterAll, tvFilterUnshot, tvListEmpty;

    private final ActivityResultLauncher<String[]> openTxtLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) importTxt(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_script_list);

        date = getIntent().getStringExtra("date");
        ((TextView) findViewById(R.id.tv_screen_title)).setText(date + " 提词");
        findViewById(R.id.btn_screen_back).setOnClickListener(v -> finish());

        db = new TeleprompterDatabase(this);

        RecyclerView recyclerView = findViewById(R.id.recycler_scripts);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ScriptAdapter();
        recyclerView.setAdapter(adapter);

        ExtendedFloatingActionButton fabImportTxt = findViewById(R.id.fab_import_txt);
        fabImportTxt.setOnClickListener(v -> {
            openTxtLauncher.launch(new String[]{"text/plain", "*/*"});
        });

        ExtendedFloatingActionButton fabNew = findViewById(R.id.fab_new);
        fabNew.setOnClickListener(v -> {
            Intent intent = new Intent(ScriptListActivity.this, EditActivity.class);
            intent.putExtra("id", -1L);
            intent.putExtra("date", date);
            startActivity(intent);
        });

        tvFilterAll = findViewById(R.id.tv_filter_all);
        tvFilterUnshot = findViewById(R.id.tv_filter_unshot);
        tvListEmpty = findViewById(R.id.tv_list_empty);

        tvFilterAll.setOnClickListener(v -> {
            if (onlyUnshot) {
                onlyUnshot = false;
                applyFilter();
            }
        });
        tvFilterUnshot.setOnClickListener(v -> {
            if (!onlyUnshot) {
                onlyUnshot = true;
                applyFilter();
            }
        });

        loadData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadData();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void loadData() {
        allScripts = db.getScriptsByDate(date);
        applyFilter();
    }

    /** 按当前筛选条件刷新列表，并更新筛选条与空状态 */
    private void applyFilter() {
        List<TeleprompterDatabase.ScriptInfo> shown = new ArrayList<>();
        int unshot = 0;
        for (TeleprompterDatabase.ScriptInfo s : allScripts) {
            if (!s.shot) unshot++;
            if (!onlyUnshot || !s.shot) shown.add(s);
        }
        adapter.setScripts(shown);

        boolean empty = shown.isEmpty();
        tvListEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            tvListEmpty.setText(allScripts.isEmpty()
                    ? "这个日期下还没有脚本"
                    : "全部拍完了，没有未拍的脚本");
        }

        styleFilterChip(tvFilterAll, !onlyUnshot, "全部 " + allScripts.size());
        styleFilterChip(tvFilterUnshot, onlyUnshot, "只看没拍的 " + unshot);
    }

    private void styleFilterChip(TextView tv, boolean selected, String text) {
        tv.setText(text);
        tv.setTextColor(selected ? 0xFFFFFFFF : 0xFF666666);
        tv.setBackgroundResource(selected
                ? R.drawable.filter_selected_bg
                : R.drawable.filter_unselected_bg);
    }

    private void importTxt(Uri uri) {
        try {
            StringBuilder sb = new StringBuilder();
            try (InputStream is = getContentResolver().openInputStream(uri);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (sb.length() > 0) sb.append("\n");
                    sb.append(line);
                }
            }
            // 获取文件名
            String filename = "TXT导入";
            try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex("_display_name");
                    if (idx >= 0) filename = cursor.getString(idx);
                }
            }

            db.importTxtScript(date, filename, sb.toString());
            Toast.makeText(this, "TXT导入成功", Toast.LENGTH_SHORT).show();
            loadData();
        } catch (Exception e) {
            Toast.makeText(this, "导入失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ===== 脚本列表适配器（按产品线分组） =====
    private class ScriptAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int TYPE_HEADER = 0;
        private static final int TYPE_ITEM = 1;

        private List<Object> items = new ArrayList<>();

        void setScripts(List<TeleprompterDatabase.ScriptInfo> scripts) {
            items.clear();
            Map<String, List<TeleprompterDatabase.ScriptInfo>> grouped = new LinkedHashMap<>();
            for (TeleprompterDatabase.ScriptInfo s : scripts) {
                String key = s.product != null && !s.product.isEmpty() ? s.product : "其他";
                grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(s);
            }
            for (Map.Entry<String, List<TeleprompterDatabase.ScriptInfo>> entry : grouped.entrySet()) {
                items.add(entry.getKey());
                items.addAll(entry.getValue());
            }
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position) instanceof String ? TYPE_HEADER : TYPE_ITEM;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            if (viewType == TYPE_HEADER) {
                View view = LayoutInflater.from(parent.getContext())
                        .inflate(R.layout.item_product_header, parent, false);
                return new HeaderVH(view);
            }
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_script, parent, false);
            return new ScriptVH(view);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            if (holder instanceof HeaderVH) {
                String product = (String) items.get(position);
                int count = 0;
                for (int i = position + 1; i < items.size() && items.get(i) instanceof TeleprompterDatabase.ScriptInfo; i++) {
                    count++;
                }
                ((HeaderVH) holder).tvProduct.setText(product + " · " + count + " 条");
            } else if (holder instanceof ScriptVH) {
                TeleprompterDatabase.ScriptInfo script = (TeleprompterDatabase.ScriptInfo) items.get(position);
                ScriptVH svh = (ScriptVH) holder;
                svh.tvName.setText(script.name);

                int lineCount = script.lines.split("\n").length;
                svh.tvLineCount.setText(lineCount + " 行");

                String[] lines = script.lines.split("\n");
                StringBuilder preview = new StringBuilder();
                for (int i = 0; i < Math.min(2, lines.length); i++) {
                    if (i > 0) preview.append("\n");
                    preview.append(lines[i]);
                }
                svh.tvPreview.setText(preview.toString());

                // 已拍摄勾选：先解绑监听再设值，避免 RecyclerView 复用串状态
                svh.cbShot.setOnCheckedChangeListener(null);
                svh.cbShot.setChecked(script.shot);
                applyShotStyle(svh, script.shot);
                svh.cbShot.setOnCheckedChangeListener((btn, checked) -> {
                    script.shot = checked;
                    db.setShot(script.id, checked);
                    applyShotStyle(svh, checked);
                    if (onlyUnshot) {
                        // 只看没拍的：勾上后稍等一下再让它消失，给个视觉反馈
                        svh.itemView.postDelayed(() -> applyFilter(), 450);
                    } else {
                        // 全部视图下只更新筛选条计数，不重建列表，避免闪烁
                        int unshot = 0;
                        for (TeleprompterDatabase.ScriptInfo s : allScripts) {
                            if (!s.shot) unshot++;
                        }
                        styleFilterChip(tvFilterUnshot, false, "只看没拍的 " + unshot);
                    }
                });

                // 点击进入提词
                svh.itemView.setOnClickListener(v -> {
                    Intent intent = new Intent(ScriptListActivity.this, TeleprompterActivity.class);
                    intent.putExtra("id", script.id);
                    intent.putExtra("date", date);
                    intent.putExtra("name", script.name);
                    intent.putExtra("lines", script.lines);
                    intent.putExtra("product", script.product);
                    startActivity(intent);
                });

                // 编辑按钮
                svh.btnEdit.setOnClickListener(v -> {
                    Intent intent = new Intent(ScriptListActivity.this, EditActivity.class);
                    intent.putExtra("id", script.id);
                    intent.putExtra("name", script.name);
                    intent.putExtra("lines", script.lines);
                    startActivity(intent);
                });

                // 长按弹出编辑/删除菜单
                svh.itemView.setOnLongClickListener(v -> {
                    new MaterialAlertDialogBuilder(ScriptListActivity.this)
                            .setTitle(script.name)
                            .setItems(new CharSequence[]{"编辑", "删除"}, (d, which) -> {
                                if (which == 0) {
                                    Intent intent = new Intent(ScriptListActivity.this, EditActivity.class);
                                    intent.putExtra("id", script.id);
                                    intent.putExtra("name", script.name);
                                    intent.putExtra("lines", script.lines);
                                    startActivity(intent);
                                } else {
                                    new MaterialAlertDialogBuilder(ScriptListActivity.this)
                                            .setTitle("删除确认")
                                            .setMessage("确定删除这个脚本吗？")
                                            .setPositiveButton("删除", (d2, w) -> {
                                                db.deleteScript(script.id);
                                                loadData();
                                                Toast.makeText(ScriptListActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                                            })
                                            .setNegativeButton("取消", null)
                                            .show();
                                }
                            })
                            .show();
                    return true;
                });
            }
        }

        /** 已拍摄的条目整体变灰 + 标题加删除线，扫一眼就能区分 */
        private void applyShotStyle(ScriptVH svh, boolean shot) {
            svh.itemView.setAlpha(shot ? 0.72f : 1f);
            svh.cbShot.setTextColor(shot ? 0xFF8C96A6 : 0xFF5F6B7A);
            if (shot) {
                svh.tvName.setTextColor(0xFF7C8797);
                svh.tvPreview.setTextColor(0xFF9BA5B3);
                svh.tvName.setPaintFlags(svh.tvName.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            } else {
                svh.tvName.setTextColor(0xFF172033);
                svh.tvPreview.setTextColor(0xFF5F6B7A);
                svh.tvName.setPaintFlags(svh.tvName.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class HeaderVH extends RecyclerView.ViewHolder {
            TextView tvProduct;
            HeaderVH(View itemView) {
                super(itemView);
                tvProduct = itemView.findViewById(R.id.tv_product);
            }
        }

        class ScriptVH extends RecyclerView.ViewHolder {
            TextView tvName, tvLineCount, tvPreview;
            ImageView btnEdit;
            androidx.appcompat.widget.AppCompatCheckBox cbShot;
            ScriptVH(View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tv_script_name);
                tvLineCount = itemView.findViewById(R.id.tv_line_count);
                tvPreview = itemView.findViewById(R.id.tv_preview);
                btnEdit = itemView.findViewById(R.id.btn_edit);
                cbShot = itemView.findViewById(R.id.cb_shot);
            }
        }
    }
}
