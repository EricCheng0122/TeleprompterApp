package com.personal.teleprompter;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.personal.teleprompter.data.TeleprompterDatabase;

import java.util.ArrayList;
import java.util.List;

public class SearchActivity extends AppCompatActivity {

    private TeleprompterDatabase db;
    private SearchAdapter adapter;
    private EditText etSearch;
    private TextView tvResultCount;
    private TextView tvEmpty;
    private String keyword = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        db = new TeleprompterDatabase(this);
        etSearch = findViewById(R.id.et_search);
        tvResultCount = findViewById(R.id.tv_result_count);
        tvEmpty = findViewById(R.id.tv_search_empty);

        RecyclerView recyclerView = findViewById(R.id.recycler_search);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SearchAdapter();
        recyclerView.setAdapter(adapter);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_search).setOnClickListener(v -> doSearch());

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch();
                return true;
            }
            return false;
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                keyword = s.toString().trim();
                if (keyword.isEmpty()) {
                    adapter.setResults(new ArrayList<>());
                    tvResultCount.setVisibility(View.GONE);
                    tvEmpty.setVisibility(View.VISIBLE);
                    tvEmpty.setText("输入关键词搜索全部日期的提词");
                }
            }
        });
    }

    private void doSearch() {
        keyword = etSearch.getText().toString().trim();
        if (keyword.isEmpty()) {
            Toast.makeText(this, "请输入搜索关键词", Toast.LENGTH_SHORT).show();
            return;
        }
        List<TeleprompterDatabase.SearchResult> results = db.searchAllScripts(keyword);
        adapter.setResults(results);

        if (results.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            tvEmpty.setText("未找到包含\"" + keyword + "\"的提词");
            tvResultCount.setVisibility(View.GONE);
        } else {
            tvEmpty.setVisibility(View.GONE);
            tvResultCount.setVisibility(View.VISIBLE);
            tvResultCount.setText("找到 " + results.size() + " 条结果（按日期排序）");
        }
    }

    // ===== 搜索结果适配器 =====
    private class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.SearchVH> {
        private List<TeleprompterDatabase.SearchResult> results = new ArrayList<>();

        void setResults(List<TeleprompterDatabase.SearchResult> list) {
            results = list;
            notifyDataSetChanged();
        }

        @Override
        public SearchVH onCreateViewHolder(ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_search, parent, false);
            return new SearchVH(view);
        }

        @Override
        public void onBindViewHolder(SearchVH holder, int position) {
            TeleprompterDatabase.SearchResult r = results.get(position);
            holder.tvName.setText(r.name);
            holder.tvDate.setText(r.date != null ? r.date : "");
            if (r.product != null && !r.product.isEmpty()) {
                holder.tvProduct.setText("产品 · " + r.product);
                holder.tvProduct.setVisibility(View.VISIBLE);
            } else {
                holder.tvProduct.setVisibility(View.GONE);
            }

            // 预览：截取前几行
            String preview = r.lines;
            if (preview != null) {
                String[] arr = preview.split("\n");
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < arr.length && i < 3; i++) {
                    if (i > 0) sb.append("\n");
                    sb.append(arr[i]);
                }
                holder.tvPreview.setText(sb.toString());
            } else {
                holder.tvPreview.setText("");
            }

            holder.itemView.setOnClickListener(v -> {
                Intent intent = new Intent(SearchActivity.this, TeleprompterActivity.class);
                intent.putExtra("id", r.id);
                intent.putExtra("name", r.name);
                intent.putExtra("lines", r.lines);
                startActivity(intent);
            });

            holder.itemView.setOnLongClickListener(v -> {
                Intent intent = new Intent(SearchActivity.this, ScriptListActivity.class);
                intent.putExtra("date", r.date);
                startActivity(intent);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return results.size();
        }

        class SearchVH extends RecyclerView.ViewHolder {
            TextView tvName, tvDate, tvProduct, tvPreview;

            SearchVH(View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tv_search_name);
                tvDate = itemView.findViewById(R.id.tv_search_date);
                tvProduct = itemView.findViewById(R.id.tv_search_product);
                tvPreview = itemView.findViewById(R.id.tv_search_preview);
            }
        }
    }
}
