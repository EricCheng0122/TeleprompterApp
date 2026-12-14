package com.personal.teleprompter.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class TeleprompterDatabase extends SQLiteOpenHelper {

    private static final String DB_NAME = "teleprompter.db";
    /** v2：新增 shot 字段（是否已拍摄） */
    private static final int DB_VERSION = 2;

    private static final String TABLE_SCRIPTS = "scripts";
    private static final String COL_ID = "id";
    private static final String COL_DATE = "date";
    private static final String COL_NAME = "name";
    private static final String COL_PRODUCT = "product";
    private static final String COL_LINES = "lines";
    private static final String COL_ACTORS = "actors";
    private static final String COL_SORT_ORDER = "sort_order";
    private static final String COL_SHOT = "shot";

    public TeleprompterDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String sql = "CREATE TABLE " + TABLE_SCRIPTS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_DATE + " TEXT NOT NULL, "
                + COL_NAME + " TEXT NOT NULL, "
                + COL_PRODUCT + " TEXT, "
                + COL_LINES + " TEXT NOT NULL, "
                + COL_ACTORS + " TEXT, "
                + COL_SORT_ORDER + " INTEGER DEFAULT 0, "
                + COL_SHOT + " INTEGER DEFAULT 0)";
        db.execSQL(sql);
        db.execSQL("CREATE INDEX idx_date ON " + TABLE_SCRIPTS + "(" + COL_DATE + ")");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 只做增量升级，绝对不要 DROP TABLE —— 那会把已导入的全部剧本清空
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_SCRIPTS + " ADD COLUMN "
                    + COL_SHOT + " INTEGER DEFAULT 0");
        }
    }

    /**
     * 从 JSON 导入一个日期的所有剧本，会先删除该日期的旧数据
     */
    public int importFromJson(String jsonStr) throws Exception {
        JSONObject json = new JSONObject(jsonStr);
        String date = json.optString("date", "");
        String actors = json.optString("actors", "");
        JSONArray scripts = json.getJSONArray("scripts");

        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            // 先删除该日期的旧数据
            db.delete(TABLE_SCRIPTS, COL_DATE + " = ?", new String[]{date});

            for (int i = 0; i < scripts.length(); i++) {
                JSONObject script = scripts.getJSONObject(i);
                String name = script.getString("name");
                String product = script.optString("product", "");
                JSONArray linesArr = script.getJSONArray("lines");

                StringBuilder linesStr = new StringBuilder();
                for (int j = 0; j < linesArr.length(); j++) {
                    if (j > 0) linesStr.append("\n");
                    linesStr.append(linesArr.getString(j));
                }

                ContentValues cv = new ContentValues();
                cv.put(COL_DATE, date);
                cv.put(COL_NAME, name);
                cv.put(COL_PRODUCT, product);
                cv.put(COL_LINES, linesStr.toString());
                cv.put(COL_ACTORS, actors);
                cv.put(COL_SORT_ORDER, i);
                db.insert(TABLE_SCRIPTS, null, cv);
            }
            db.setTransactionSuccessful();
            return scripts.length();
        } finally {
            db.endTransaction();
        }
    }

    /**
     * 获取所有日期列表
     */
    public List<DateInfo> getAllDates() {
        List<DateInfo> dates = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT " + COL_DATE + ", COUNT(*) as cnt, SUM(LENGTH(" + COL_LINES + ") - LENGTH(REPLACE(" + COL_LINES + ", '\n', '')) + 1) as lines, "
                        + "MAX(" + COL_ACTORS + ") as actors, "
                        + "SUM(CASE WHEN " + COL_SHOT + " = 1 THEN 1 ELSE 0 END) as shot_cnt"
                        + " FROM " + TABLE_SCRIPTS
                        + " GROUP BY " + COL_DATE
                        + " ORDER BY " + COL_DATE + " DESC", null);
        while (cursor.moveToNext()) {
            DateInfo info = new DateInfo();
            info.date = cursor.getString(0);
            info.scriptCount = cursor.getInt(1);
            info.totalLines = cursor.getInt(2);
            info.actors = cursor.getString(3);
            info.shotCount = cursor.getInt(4);
            dates.add(info);
        }
        cursor.close();
        return dates;
    }

    /**
     * 获取某日期的所有剧本
     */
    public List<ScriptInfo> getScriptsByDate(String date) {
        List<ScriptInfo> scripts = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_SCRIPTS, null,
                COL_DATE + " = ?", new String[]{date},
                null, null, COL_SORT_ORDER + " ASC");
        while (cursor.moveToNext()) {
            ScriptInfo info = new ScriptInfo();
            info.id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID));
            info.date = date;
            info.name = cursor.getString(cursor.getColumnIndexOrThrow(COL_NAME));
            info.product = cursor.getString(cursor.getColumnIndexOrThrow(COL_PRODUCT));
            info.lines = cursor.getString(cursor.getColumnIndexOrThrow(COL_LINES));
            int shotIdx = cursor.getColumnIndex(COL_SHOT);
            info.shot = shotIdx >= 0 && cursor.getInt(shotIdx) == 1;
            scripts.add(info);
        }
        cursor.close();
        return scripts;
    }

    /**
     * 删除某日期的所有剧本
     */
    public int deleteByDate(String date) {
        SQLiteDatabase db = getWritableDatabase();
        return db.delete(TABLE_SCRIPTS, COL_DATE + " = ?", new String[]{date});
    }

    /**
     * 更新单个脚本内容
     */
    public void updateScript(long id, String name, String lines) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_NAME, name);
        cv.put(COL_LINES, lines);
        db.update(TABLE_SCRIPTS, cv, COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    /**
     * 标记某个脚本是否已经拍摄过
     */
    public void setShot(long id, boolean shot) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_SHOT, shot ? 1 : 0);
        db.update(TABLE_SCRIPTS, cv, COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    /**
     * 导入单个TXT文件作为脚本
     */
    public long importTxtScript(String date, String name, String content) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_DATE, date);
        cv.put(COL_NAME, name);
        cv.put(COL_PRODUCT, "TXT导入");
        cv.put(COL_LINES, content);
        cv.put(COL_ACTORS, "");
        cv.put(COL_SORT_ORDER, System.currentTimeMillis() / 1000);
        return db.insert(TABLE_SCRIPTS, null, cv);
    }

    /**
     * 手动新建脚本
     */
    public long insertScript(String date, String name, String content) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_DATE, date);
        cv.put(COL_NAME, name);
        cv.put(COL_PRODUCT, "手动新建");
        cv.put(COL_LINES, content);
        cv.put(COL_ACTORS, "");
        cv.put(COL_SORT_ORDER, System.currentTimeMillis() / 1000);
        return db.insert(TABLE_SCRIPTS, null, cv);
    }

    /**
     * 按ID获取单个脚本
     */
    public ScriptInfo getScriptById(long id) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.query(TABLE_SCRIPTS, null,
                COL_ID + " = ?", new String[]{String.valueOf(id)},
                null, null, null);
        ScriptInfo info = null;
        if (cursor.moveToFirst()) {
            info = new ScriptInfo();
            info.id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID));
            info.date = cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE));
            info.name = cursor.getString(cursor.getColumnIndexOrThrow(COL_NAME));
            info.product = cursor.getString(cursor.getColumnIndexOrThrow(COL_PRODUCT));
            info.lines = cursor.getString(cursor.getColumnIndexOrThrow(COL_LINES));
            int shotIdx = cursor.getColumnIndex(COL_SHOT);
            info.shot = shotIdx >= 0 && cursor.getInt(shotIdx) == 1;
        }
        cursor.close();
        return info;
    }

    /**
     * 删除单个脚本
     */
    public void deleteScript(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_SCRIPTS, COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    /**
     * 检查某日期是否已存在
     */
    public boolean dateExists(String date) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_SCRIPTS + " WHERE " + COL_DATE + " = ?",
                new String[]{date});
        boolean exists = false;
        if (cursor.moveToFirst()) {
            exists = cursor.getInt(0) > 0;
        }
        cursor.close();
        return exists;
    }

    public static class DateInfo {
        public String date;
        public int scriptCount;
        public int totalLines;
        public int shotCount; // 已拍摄的脚本数
        public String actors;
    }

    public static class ScriptInfo {
        public long id;
        public String date;
        public String name;
        public String product;
        public String lines; // 换行分隔的台词
        public boolean shot; // 是否已拍摄
    }

    public static class SearchResult {
        public long id;
        public String name;
        public String date;
        public String product;
        public String lines;
    }

    public List<SearchResult> searchAllScripts(String keyword) {
        List<SearchResult> results = new ArrayList<>();
        if (keyword == null || keyword.trim().isEmpty()) return results;
        SQLiteDatabase db = getReadableDatabase();
        String pattern = "%" + keyword.trim() + "%";
        Cursor cursor = db.query(TABLE_SCRIPTS, null,
                COL_NAME + " LIKE ? OR " + COL_LINES + " LIKE ?",
                new String[]{pattern, pattern},
                null, null, COL_DATE + " DESC");
        while (cursor.moveToNext()) {
            SearchResult r = new SearchResult();
            r.id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID));
            r.name = cursor.getString(cursor.getColumnIndexOrThrow(COL_NAME));
            r.date = cursor.getString(cursor.getColumnIndexOrThrow(COL_DATE));
            r.product = cursor.getString(cursor.getColumnIndexOrThrow(COL_PRODUCT));
            r.lines = cursor.getString(cursor.getColumnIndexOrThrow(COL_LINES));
            results.add(r);
        }
        cursor.close();
        return results;
    }
}
