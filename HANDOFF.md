# HANDOFF — 安卓提词器 App

> 交接对象：任意 AI 编程助手（Antigravity / Codex / Claude 等）
> 更新时间：2026-12-14
> 当前版本：**v2.2.2（versionCode 28，90Hz 丝滑滚动与 UI 优化版）**
> 项目路径：`C:\Users\ERIC\Documents\题词软件制作\TeleprompterApp`
> 状态：核心功能稳定；v2.2.2 已完成 90Hz VSync 滚动升级、2 个隐藏 Bug 修复、提词底栏「标记已拍」返回列表、首页进度条与 UI 精修，并已真机无损覆盖验证

---

## 0. 先读这一段（30 秒速览）

- **这是什么**：视频拍摄前期负责人自用的安卓提词器。从 JSON/TXT 导入台词，全屏滚动给演员看，按"日期 + 产品线"组织脚本。
- **技术栈**：原生 Android + Java + Gradle。无 Kotlin、无 Compose、无 Room、无网络请求、无第三方 SDK。
- **代码规模**：5 个 Activity + 1 个数据库类，传统 View/XML 布局。
- **版本管理**：项目已初始化 Git，v2.0.0 基线为 `c3fe7d3`；后续功能均单独提交。
- **构建环境特殊**：本机没有 Android Studio，也没有全局 JDK。构建链全部复用 Trae 遗留目录，具体路径见 §6。照抄命令即可，不要试图"装一个标准环境"。

---

## 1. 产品目标、使用场景与用户流程

### 1.1 使用者

程老板，互联网广告行业（信息流广告方向），负责视频创意、前期制作与拍摄执行。历史工作量参考：2023 年全年约 1716 条素材、101 个拍摄日。他本人是技术爱好者但非专业开发者，会看代码逻辑、能装 APK、但不写 Android 代码。

### 1.2 要解决的问题

1. 纸质提词单改稿麻烦、打印浪费。
2. 通用提词器 App 无法按"拍摄日期 + 产品线"组织几十条脚本。
3. 现场需要快速在多个产品、多条脚本间切换，并知道哪条已经拍过。
4. 拍摄现场光线条件差异大（室内/户外/逆光），需要多套配色。

### 1.3 典型使用流程（真实工作流）

```
助理按拍摄脚本生成 JSON（每天一个文件）
        |
        v
微信传输助手文件 → 直接用其他应用/分享打开「拍摄提词器」
        |
        v
App 解析 JSON → 新日期直接入库；已有日期先确认是否覆盖
        |
        v
首页日期列表 → 点某天 → 按产品分组的脚本列表
        |
        v
点某条脚本 → 全屏提词界面 → 调字号/速度 → 播放
        |
        v
演员念完 → 返回列表 → 勾选「已拍摄」→ 下一条
        |
        v
首页显示「全部拍完」
```

### 1.4 关键约束

- 提词手机固定为 **OPPO Reno ACE**（详见 §7），屏幕 1080×2400，90Hz。
- 提词界面字号需要能开到很大（默认 76sp，最大 100sp），因为演员距离手机 1–3 米。
- 拍摄现场要求操作极简：单击播放/暂停、按住暂停、5 分钟无操作自动息屏。
- 全部离线，不依赖网络。

---

## 2. 已确认的需求、交互细节与验收标准

### 2.1 功能需求清单（已确认并实现）

| 模块 | 需求 | 状态 |
|---|---|---|
| 脚本导入 | 支持 JSON 批量导入（按日期） | 已实现 |
| 脚本导入 | 支持单个 TXT 导入 | 已实现 |
| 脚本导入 | 微信等应用直接分享 JSON 到 App | 已实现（v2.2.0） |
| 脚本导入 | 授权文件夹后扫描新日期 JSON | 已实现（v2.2.0） |
| 脚本导入 | 扫描时自动跳过已有日期 | 已实现（v2.2.0） |
| 脚本导入 | 扫描时自动跳过早于今天的拍摄日期 | 已实现（v2.2.1） |
| 脚本导入 | 手动/分享导入已有日期前确认覆盖 | 已实现（v2.2.0） |
| 脚本管理 | 按日期分组展示 | 已实现 |
| 脚本管理 | 日期内按产品线分组 | 已实现 |
| 脚本管理 | 编辑脚本名称和台词 | 已实现 |
| 脚本管理 | 删除单条脚本 / 删除整天脚本 | 已实现 |
| 脚本管理 | 全局搜索（按名称和台词内容） | 已实现 |
| 拍摄进度 | 每条脚本可勾选「已拍摄」 | 已实现（v2.0.0） |
| 拍摄进度 | 首页显示每日「已拍 N/M」 | 已实现（v2.0.0） |
| 拍摄进度 | 列表支持「全部 / 只看没拍的」筛选 | 已实现（v2.0.0） |
| 提词 | 字号 12–100sp，含 60/76/88/100 快捷预设 | 已实现（v2.2.2 更新预设） |
| 提词 | 90Hz VSync 亚像素丝滑滚动（Choreographer） | 已实现（v2.2.2） |
| 提词 | 底栏「标记已拍」直接标已拍并返回列表 | 已实现（v2.2.2） |
| 提词 | 行间距 0.5–3.0 | 已实现 |
| 提词 | 左右边距 0–80dp | 已实现 |
| 提词 | 加粗开关 | 已实现 |
| 提词 | 6 套配色（白/黑、白/深蓝、黑/白、黄/黑、绿/黑、蓝/白） | 已实现 |
| 提词 | 镜像模式（用于提词器反射玻璃） | 已实现 |
| 提词 | 行高亮（隔行变暗） | 已实现 |
| 提词 | 滚动速度 1–10 档 | 已实现 |
| 提词 | 启动延迟 0–15 秒 | 已实现 |
| 提词 | 横屏锁定 | 已实现 |
| 提词 | 阅读位置记忆（按脚本 ID） | 已实现 |
| 提词 | 进度条 + 当前行号显示 | 已实现 |
| 提词 | 计时器（本次播放时长） | 已实现 |
| 提词 | 5 分钟无操作 → 5 秒倒计时 → 自动息屏 | 已实现 |

### 2.2 交互细节（必须遵守，改动前请先确认）

**提词界面手势**
- **单击屏幕任意位置** = 播放 / 暂停
- **按住屏幕**（超过 200ms 或发生滑动）= 暂停滚动；**松手** = 恢复滚动
  - 注意：这种暂停不改变 `isPlaying` 状态，也不弹出底栏，属于"临时按住"
- **返回键**：播放中 → 先暂停；底栏隐藏 → 先显示底栏；再按 → 退出
- **音量键：已不再绑定任何功能**（v1.9.0 起移除，恢复系统默认调音量）

**按钮位置**
- 底栏从左到右：返回 / 编辑 / 横屏锁图标 /（居中：计时器 + 播放暂停）/ 标记已拍 / 设置
- **播放时**：顶部脚本名栏和底部控制栏都隐藏，`ScrollView` 使用完整屏幕视口；**暂停时**：两栏恢复显示，覆盖在字幕上方，不占用滚动区域

**自动息屏**
- 5 分钟无任何交互 → 弹出"即将息屏"对话框 → 5 秒倒计时（可点"取消"打断）→ 调用 `moveTaskToBack(true)` 退到桌面，由系统接管息屏
- 任何用户交互都会重置 5 分钟计时

**脚本列表**
- 点击卡片 = 进入提词
- 长按卡片 = 弹出「编辑 / 删除」菜单
- 卡片右侧绿色勾选框 = 已拍摄开关
- 顶部筛选条：`全部 N` / `只看没拍的 M`，选中项蓝底白字
- 在「只看没拍的」模式下勾选某条，该条会在 450ms 后从列表消失（给视觉反馈）

### 2.3 验收标准

改动后请至少验证以下场景：

1. 导入一份 JSON → 首页出现对应日期，脚本数与 JSON 中一致
2. 进入日期 → 脚本按 `product` 分组，组内按 `sort_order` 升序
3. 进入提词 → 台词完整显示，无截断
4. 播放 → 画面匀速向上滚动，到底自动暂停
5. 调整字号/行距/边距/速度 → 即时生效，退出重进仍保留
6. 播放到中间 → 返回 → 再次进入 → 自动回到上次位置
7. 勾选某条 → 该条变灰 + 标题加删除线；返回首页 → 「已拍」数字 +1
8. 切到「只看没拍的」→ 列表中只剩未勾选项；全部勾完后显示「全部拍完了，没有未拍的脚本」
9. 音量键不再触发播放/暂停
10. 5 分钟不操作 → 正常弹出息屏提示

---

## 3. 技术栈、项目架构、目录结构、关键文件

### 3.1 技术栈

| 项 | 值 |
|---|---|
| 语言 | Java 17（无 Kotlin） |
| 构建 | Gradle 8.2 + Android Gradle Plugin 8.1.4 |
| compileSdk / targetSdk | 34 |
| minSdk | 24（Android 7.0） |
| UI | 传统 View 体系（XML 布局），未使用 Compose、未使用 ViewBinding |
| 数据 | 原生 SQLite（`SQLiteOpenHelper`），未使用 Room |
| 依赖 | appcompat 1.6.1、material 1.11.0、constraintlayout 2.1.4、recyclerview 1.3.2、lifecycle-runtime 2.7.0 |
| 打包 | release 用 `teleprompter.jks` 签名，未开启混淆（`minifyEnabled false`） |

### 3.2 目录结构

```
C:\Users\ERIC\Documents\题词软件制作\
├── TeleprompterApp\                     <-- 项目根目录（本文件所在位置）
│   ├── HANDOFF.md                       <-- 本文件
│   ├── build.gradle                     <-- 根构建脚本，AGP 8.1.4
│   ├── settings.gradle
│   ├── gradle.properties
│   ├── local.properties                 <-- sdk.dir 指向 Trae 的 SDK，不要改
│   ├── teleprompter.jks                 <-- 签名证书（密码见 §5.6）
│   └── app\
│       ├── build.gradle                 <-- 应用配置：包名、版本、依赖、签名
│       └── src\main\
│           ├── AndroidManifest.xml
│           ├── java\com\personal\teleprompter\
│           │   ├── MainActivity.java            (172 行) 首页-日期列表
│           │   ├── ScriptListActivity.java      (342 行) 某天的脚本列表
│           │   ├── SearchActivity.java          (170 行) 全局搜索
│           │   ├── EditActivity.java            ( 84 行) 新建/编辑脚本
│           │   ├── TeleprompterActivity.java    (814 行) 提词界面【核心】
│           │   └── data\
│           │       └── TeleprompterDatabase.java (302 行) SQLite 封装
│           └── res\
│               ├── layout\   (11 个布局)
│               ├── drawable\ (18 个矢量图标与背景)
│               └── values\   (colors / strings / themes)
├── Teleprompter_2.2.1_过期扫描保护.apk  <-- 当前最新测试包
├── Teleprompter_1.6.3.apk               <-- 上一稳定版（用户长期使用的版本）
├── Teleprompter_1.8.2_语音版.apk         <-- 已废弃的语音跟随实验版（66 MB，见 §9.3）
├── Teleprompter_1.5.x ~ 1.6.2.apk        <-- 历史版本
├── _backup_20261123\                    <-- 语音模块剥离前的源码备份
├── 0XXX题词导入.json                     <-- 每日提词单源文件（约 25 个）
├── 0XXX题词.txt                          <-- 对应的校对稿
└── extract_0902.py 等                    <-- 生成 JSON 的辅助脚本（非 Android 代码）
```

### 3.3 关键文件职责

| 文件 | 职责 | 改动频率 |
|---|---|---|
| `TeleprompterActivity.java` | 提词界面全部逻辑：滚动、配色、手势、设置、息屏、行号计算 | 高 |
| `TeleprompterDatabase.java` | 建表、升级、JSON 导入、CRUD、统计查询 | 中（**升级需格外谨慎**） |
| `ScriptListActivity.java` | 分组列表、勾选、筛选、TXT 导入 | 中 |
| `MainActivity.java` | 日期列表、JSON 导入入口、每日进度展示 | 低 |
| `dialog_setting.xml` | 提词界面的设置弹窗（字号/速度/颜色/效果） | 中 |
| `item_script.xml` | 脚本卡片（含已拍摄勾选框） | 中 |
| `item_date.xml` | 日期卡片（含拍摄进度标签） | 低 |

---

## 4. 已完成功能、未完成功能与当前进度

### 4.1 已完成（截至 v2.1.0）

全部核心功能已实现并在真机使用中，详见 §2.1 表格。本轮（2026-11-23）新增：

- **v1.9.0**：删除音量键绑定；脚本列表加「已拍摄」勾选；整个语音跟随模块剥离；包名/应用名回归正式版
- **v2.0.0**：首页每日拍摄进度；列表「全部 / 只看没拍的」筛选
- **v2.1.0**：统一蓝灰视觉体系；首页、列表、搜索和编辑页改用自定义标题栏；日期/脚本/搜索结果卡片重新排版；筛选改为圆角胶囊；已拍摄选项扩展为带文字的大触控区域；新建与 TXT 导入改为带文字的扩展按钮；设置弹窗按文字、滚动、配色、效果分组，并把配色改为两行三列；删除确认和设置弹窗改用 Material 风格
- **v2.1.1**：修复 v2.1.0 首屏闪退。`ExtendedFloatingActionButton` 继承自 `MaterialButton`，不是 `FloatingActionButton`，原代码按错误类型读取导致启动时 `ClassCastException`；现已在首页和脚本列表改用正确类型
- **v2.1.2**：真机验证首页、脚本列表和提词页无闪退；设置弹窗改用受屏幕高度约束的滚动区域，并新增横屏三列紧凑布局，解决横屏下大量选项被窗口裁切的问题
- **v2.1.3**：提词页顶部固定显示脚本名称和当前行号；设置页增加“恢复默认”，把字号、行间距、速度恢复为 76 / 1.0 / 6；修复顶部进度条会随滚动不断缩短的问题
- **v2.2.0**：提词播放时顶部信息栏和底部控制栏改为覆盖式自动隐藏，字幕视口恢复整屏；支持从微信等应用直接分享 JSON 到提词器；首页增加文件夹扫描，首次授权后只导入新日期并跳过已存在日期；手动/分享导入遇到已有日期时先确认再覆盖
- **v2.2.1**：扫描时按手机当天日期判断，拍摄日期早于今天的 JSON 自动跳过；`MMDD` 采用最近日期判断以兼容跨年。2026-12-07 已按用户要求删除手机上所有早于 `1204` 的日期，保留 `1204`

### 4.2 未完成

| 项 | 说明 | 优先级 |
|---|---|---|
| **数据备份 / 导出** | 目前所有脚本与勾选状态只存在于手机本地 SQLite。换机、卸载、数据库损坏即全部丢失。已向用户建议，用户回复"暂时不用，需要了再找你加" | 高（建议主动提醒） |
| Git 版本管理 | 项目无 `.git` | 高（技术债） |
| 单元测试 | 无任何测试 | 中 |
| 多语言 | 仅中文，硬编码在 XML/Java 中 | 低 |

### 4.3 当前进度

功能完备，处于**维护 + 按需迭代**状态。用户会不定期提出小需求（如本次的勾选、进度、筛选）。

---

## 5. 关键实现方案、重要参数与代码入口

### 5.1 数据库

**文件**：`data/TeleprompterDatabase.java`
**库名**：`teleprompter.db`，**当前 DB_VERSION = 2**

```sql
CREATE TABLE scripts (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    date        TEXT NOT NULL,          -- 形如 "0924"
    name        TEXT NOT NULL,          -- 脚本名
    product     TEXT,                   -- 产品线，列表按此分组
    lines       TEXT NOT NULL,          -- 台词，\n 分隔
    actors      TEXT,                   -- 演员名单（同一天的脚本共享）
    sort_order  INTEGER DEFAULT 0,      -- 组内排序
    shot        INTEGER DEFAULT 0       -- v2 新增：0=未拍，1=已拍
);
CREATE INDEX idx_date ON scripts(date);
```

**升级规则（强制）**：

```java
@Override
public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    // 只做增量升级，绝对不要 DROP TABLE —— 那会把已导入的全部剧本清空
    if (oldVersion < 2) {
        db.execSQL("ALTER TABLE scripts ADD COLUMN shot INTEGER DEFAULT 0");
    }
}
```

> **警告**：v1.9.0 之前的 `onUpgrade` 实现是 `DROP TABLE IF EXISTS + onCreate()`。这意味着只要提升 `DB_VERSION`，用户导入过的全部剧本会被瞬间清空。已于 2026-11-23 改为增量升级。**以后新增字段一律追加 `if (oldVersion < N)` 分支，永远不要写 DROP TABLE。**

**JSON 导入行为（容易踩坑）**：
`importFromJson()` 会**先删除同 `date` 的所有旧记录，再插入新记录**。因此：
- 重新导入同一天的 JSON 会覆盖当天脚本
- **已拍摄标记会随之丢失**（因为是新插入的行）
- 如果只是"补充一条脚本"，不要用 JSON 全量导入，应走「手动新建」

### 5.2 提词界面（TeleprompterActivity）

**重要参数（字段默认值）**：

| 参数 | 默认值 | 范围 | 存储 key |
|---|---|---|---|
| `fontSize` | 76f | 12–100 | `font_size` |
| `lineSpacing` | 1.0f | 0.5–3.0 | `line_spacing` |
| `margin` | 32 | 0–80 | `margin` |
| `scrollSpeed` | 6 | 1–10 | `speed` |
| `delaySeconds` | 0 | 0–15 | `delay` |
| `textColor` | Color.WHITE | 6 套预设 | `text_color` |
| `bgColorVal` | BLACK | BLACK/DARK/WHITE | `bg_color_val` |
| `isMirror` / `isHighlight` / `isBold` / `isLandscapeLocked` | false | — | 同名 boolean |
| 阅读位置 | — | — | `read_pos_<scriptId>` |

**滚动速度曲线**（`scrollRunnable`，约第 530 行）：

```java
if (scrollSpeed <= 5) {
    step = 2;                                        // 每帧固定 2px
    delay = max((int) round(2000.0 / (scrollSpeed * 33.0)), 10);  // 间隔递减
} else {
    step = 2 + (scrollSpeed - 5);                    // speed6→3, speed7→4 ... speed10→7
    delay = 13;                                      // 间隔固定 13ms
}
scrollView.scrollBy(0, step);
```

即：1–5 档靠缩短间隔加速，6–10 档靠增大步长加速。

**行号换算（重要，曾经在这里出过 bug）**：

```java
// 正确做法：走 Layout，能正确处理自动折行
private int currentLineIndexForScroll() {
    int centerY = scrollView.getScrollY() + scrollView.getHeight() / 2 - tvContent.getPaddingTop();
    int visualLine = tvContent.getLayout().getLineForVertical(centerY);
    int offset = tvContent.getLayout().getLineStart(visualLine);
    return lineIndexForOffset(offset);
}
```

> **不要用「滚动量 ÷ 行高」来估算行号**。字号 76sp 时一行只放得下 3–4 个字，一句 30 字的台词会被自动折成 6–8 个视觉行，用除法算出来的是**视觉行号**，会远大于逻辑行号，导致进度显示错乱（2026-09 曾因此导致语音跟随定位完全失效）。

**其他关键方法入口**：

| 方法 | 行号（约） | 作用 |
|---|---|---|
| `updateProgress()` | 294 | 更新进度条与「第 N/M 行」 |
| `currentLineIndexForScroll()` | 413 | 滚动位置 → 逻辑行号 |
| `scrollRunnable.run()` | 530 | 滚动主循环 |
| `togglePlay()` | 568 | 播放/暂停（到底自动回顶） |
| `showSettingsDialog()` | 609 | 设置弹窗与所有参数联动 |

**底部额外空白**：`applyBottomPaddingExtra()` 会给 TextView 底部加"半屏高度"的 padding，目的是让**最后一行也能滚到屏幕中央**（引导线位置）。改动行距/字体相关逻辑时注意不要破坏这一点。

### 5.3 已拍摄标记与筛选

- 数据层：`setShot(long id, boolean shot)` → `UPDATE scripts SET shot=? WHERE id=?`
- 统计：`getAllDates()` 里用 `SUM(CASE WHEN shot = 1 THEN 1 ELSE 0 END)` 得出每日已拍数
- 列表筛选：`ScriptListActivity.applyFilter()`，由 `allScripts`（全量）+ `onlyUnshot` 过滤后交给 adapter
- RecyclerView 复用安全：`cbShot.setOnCheckedChangeListener(null)` → `setChecked()` → 再绑定监听
- 视觉：已拍摄条目整体变灰 + 标题加 `Paint.STRIKE_THRU_TEXT_FLAG` 删除线

### 5.4 提词单 JSON 格式（导入契约）

```json
{
  "date": "0924",
  "actors": "慧贤、程政",
  "scripts": [
    {
      "name": "朴雪生物素-1",
      "product": "朴雪生物素",
      "lines": [
        "第一句台词",
        "第二句台词"
      ]
    }
  ]
}
```

- `date`：字符串，建议 `MMDD`，同时作为去重键
- `actors`：整天共享，冗余存在每条记录里
- `product`：决定列表分组标题，缺省显示为「其他」
- `lines`：字符串数组，导入时用 `\n` 拼接存库

**v2.2.0 快捷导入**

- **微信直接导入**：在微信文件页选择“用其他应用打开”或“分享”，选择「拍摄提词器」。App 通过 `ACTION_VIEW` / `ACTION_SEND` 接收 `content://` 文件并直接解析。
- **文件夹扫描**：首页点击“扫描文件夹中的新 JSON”，首次通过系统文件选择器授权一个文件夹；之后点击会直接扫描该文件夹。扫描只导入今天及以后、且数据库中不存在的新日期；早于今天和已有日期均自动跳过。
- **更换扫描目录**：长按首页的扫描入口重新选择文件夹。
- **Android 限制**：微信私有缓存目录不能未经授权被其他 App 后台遍历，因此必须通过系统分享/打开 Intent，或由用户用系统文件选择器授权一个具体文件夹。App 不申请整机存储权限。

### 5.5 构建配置要点

`app/build.gradle`：

```gradle
android {
    namespace 'com.personal.teleprompter'
    compileSdk 34
    defaultConfig {
        applicationId "com.personal.teleprompter"
        minSdk 24
        targetSdk 34
        versionCode 27
        versionName "2.2.1"
    }
    signingConfigs {
        release {
            storeFile file('../teleprompter.jks')
            storePassword '123456'
            keyAlias 'teleprompter'
            keyPassword '123456'
        }
    }
    buildTypes {
        release {
            minifyEnabled false
            signingConfig signingConfigs.release
        }
    }
}
```

### 5.6 签名信息

- 证书：`C:\Users\ERIC\Documents\题词软件制作\TeleprompterApp\teleprompter.jks`
- storePassword / keyPassword：`123456`
- alias：`teleprompter`
- 证书 DN：`CN=Personal, OU=Personal, O=Personal, L=Changsha, ST=Hunan, C=CN`

**必须使用同一套签名**，否则无法覆盖安装（用户会丢掉全部脚本）。

---

## 6. 安装、运行、构建与调试

### 6.1 构建环境（本机特殊，务必照抄）

本机**没有安装 Android Studio，没有全局 JDK，没有全局 Gradle**。全部依赖 Trae 编辑器遗留的一套工具链：

| 组件 | 路径 |
|---|---|
| JDK 17 | `C:\Users\ERIC\.trae-cn\work\6a7d225d61a622bfa3afff3d\jdk\jdk-17.0.20+8` |
| Android SDK | `C:\Users\ERIC\.trae-cn\work\6a7d225d61a622bfa3afff3d\android-sdk`（含 platforms/android-34、build-tools/34.0.0） |
| Gradle 8.2 | `C:\Users\ERIC\.trae-cn\work\6a7d225d61a622bfa3afff3d\gradle\gradle-8.2\bin\gradle` |

`local.properties` 里的 `sdk.dir` 已经指向上述 SDK，**不要修改**：

```
sdk.dir=c\:\\Users\\ERIC\\.trae-cn\\work\\6a7d225d61a622bfa3afff3d\\android-sdk
```

> 如果上述 Trae 目录被清理，构建链会整体失效。届时需要重新准备 JDK 17 + Android SDK 34 + Gradle 8.x，或安装 Android Studio。

### 6.2 构建命令（Git Bash，已验证可用）

```bash
export JAVA_HOME="/c/Users/ERIC/.trae-cn/work/6a7d225d61a622bfa3afff3d/jdk/jdk-17.0.20+8"
cd "/c/Users/ERIC/Documents/题词软件制作/TeleprompterApp"
"/c/Users/ERIC/.trae-cn/work/6a7d225d61a622bfa3afff3d/gradle/gradle-8.2/bin/gradle" assembleRelease --offline --console=plain
```

- `--offline` 可用，依赖已缓存在 `C:\Users\ERIC\.gradle\caches`
- 增量构建约 20–40 秒；改动资源或首次构建约 1–2 分钟
- 产物：`app/build/outputs/apk/release/app-release.apk`

**出包后必须做的一步**：复制并重命名到上层目录

```bash
cp app/build/outputs/apk/release/app-release.apk \
   "/c/Users/ERIC/Documents/题词软件制作/Teleprompter_<versionName>.apk"
```

### 6.3 验证 APK

```bash
BT="/c/Users/ERIC/.trae-cn/work/6a7d225d61a622bfa3afff3d/android-sdk/build-tools/34.0.0"

# 查看包名、版本、权限、应用名
"$BT/aapt2.exe" dump badging <apk路径> | grep -E "^package:|^application-label:|uses-permission"

# 校验签名（需先 export JAVA_HOME）
"$BT/apksigner.bat" verify --print-certs <apk路径>
```

### 6.4 安装到手机

- 用数据线拷贝或用微信传 APK 到手机
- 手机上允许「未知来源安装」
- 直接覆盖安装（同包名 + 同签名 + versionCode 递增即可）
- **不要卸载重装**，否则本地数据库会被清除

### 6.5 调试

- 本机未配置 ADB 环境变量，但 `platform-tools/adb.exe` 存在于 SDK 目录，可直接调用
- 无日志框架，排查靠 `Logcat`（默认 tag 未统一，筛选类名 `TeleprompterActivity` 即可）
- 应用内没有埋点、没有崩溃上报

---

## 7. 测试过的安卓设备、系统版本与已知兼容性问题

### 7.1 唯一实测设备

| 项 | 值 |
|---|---|
| 机型 | **OPPO Reno ACE**（型号 PCLM10） |
| SoC | 骁龙 855+ |
| 内存 | 8/12 GB |
| 屏幕 | 6.5" AMOLED，1080×2400，90Hz |
| 出厂系统 | Android 9 + ColorOS 6.1 |
| 当前系统 | 可升级至 Android 10 + ColorOS 7 |
| 特殊硬件 | 保留 3.5mm 耳机孔、3Mic 降噪 |

**只在这台设备上验证过。** 其他机型理论上兼容（minSdk 24），但未测试。

### 7.2 已知兼容性问题

1. **ColorOS 会拦截第三方应用调用系统语音识别服务**
   - 现象：权限已授予、麦克风自检通过，但 `SpeechRecognizer` 仍返回 `ERROR_INSUFFICIENT_PERMISSIONS(9)`
   - 影响范围：仅影响已废弃的语音跟随实验版（v1.8.x），**当前 v2.0.0 不含语音功能，不受影响**
   - 记录此条是为避免后人再走一遍弯路（详见 §9.3）

2. **中文路径导致 javac 输出乱码**
   - Gradle 编译时错误信息里的中文路径显示为乱码（`C:\Users\ERIC\Documents\�����������\...`）
   - 不影响构建结果，只影响错误信息可读性
   - 已在 `app/build.gradle` 设置 `options.encoding = 'UTF-8'`，属于 JDK 输出流编码问题，暂未处理

3. **Android 10+ 的 `FLAG_KEEP_SCREEN_ON` 行为正常**，未发现异常。

---

## 8. 已知 Bug、技术债、踩坑记录

### 8.1 已知 Bug

目前**没有已知的功能性 Bug**。v2.0.0 的十项业务验收标准均通过；v2.1.1 已修复 v2.1.0 的扩展按钮类型转换闪退；v2.1.2 已在 OPPO PCLM10 真机验证首页、脚本列表和提词页，并针对横屏设置弹窗增加专用布局。

### 8.2 技术债（按严重程度排序）

| # | 问题 | 影响 | 建议 |
|---|---|---|---|
| 1 | **项目无 Git** | 改坏了无法回滚；当前唯一的"版本管理"是手工复制 `_backup_20261123` | 建议立即 `git init`，把 `.gitignore` 排除 `build/`、`.gradle/`、`local.properties`（含机器路径） |
| 2 | **无任何自动化测试** | 每次改动只能靠人工回归 | 至少给 `TeleprompterDatabase` 加单元测试（导入、升级、统计） |
| 3 | 颜色值大量硬编码在 XML/Java 中 | 改主题需全局搜索替换 | 后续可抽取到 `colors.xml` |
| 4 | `TeleprompterDatabase.java` 第 12–16 行有重复 import | 不影响编译，只是冗余 | 随手清理 |
| 5 | 应用内无版本号展示 | 用户无法确认装的是哪版 | 可在设置页底部加一行版本信息 |
| 6 | 无崩溃收集 | 出问题只能靠用户口述 | 可加本地崩溃日志写文件 |

### 8.3 踩坑记录（重要，避免重复踩）

**A. XML 布局用 Edit 工具可能匹配失败**
`dialog_setting.xml` 曾在内容完全一致的情况下 Edit 报「字符串未找到」。解决办法：改用 Python 脚本做「锚点唯一性校验 + 精确插入」，读写时用 `io.open(path, 'r'/'w', encoding='utf-8', newline='')` 保持 LF 不被转成 CRLF。

**B. 行号换算不能用「高度 ÷ 行高」**
见 §5.2。字号大时会折行，必须走 `Layout.getLineForVertical()`。

**C. 内部类里写 `this::方法名` 会解析错对象**
在 `ScriptAdapter`（`RecyclerView.Adapter` 的内部类）里写 `svh.itemView.postDelayed(this::applyFilter, 450)`，`this` 指向适配器本身，编译报「找不到符号」。
正确写法：`() -> applyFilter()`（编译器自动指向外部类实例）或 `ScriptListActivity.this::applyFilter`。

**D. 数据库升级绝对不能 DROP TABLE**
见 §5.1。这是本项目最危险的改动点。

**E. 包名一旦改变，两个 App 就互相独立**
2026-09 做语音实验版时把 `applicationId` 改成 `com.personal.teleprompter.voice`，导致新旧两版数据完全隔离，用户需要重新导入脚本。v1.9.0 已改回 `com.personal.teleprompter`。
**结论：正式迭代不要动 applicationId 和 app_name，否则老用户升级会变成"装了个新 App"。**

**F. 加入 Vosk 依赖后构建不能再用 `--offline`**
（历史记录）语音版曾引入 `com.alphacephei:vosk-android` + JNA，需要联网解析依赖，且必须配 `ndk { abiFilters }` 否则会把 x86/mips 库都打进去（APK 从 66MB 涨到 86MB）。当前版本已移除该依赖，`--offline` 可正常使用。

---

## 9. 代码里看不出来的产品决策，以及尚未决定的事项

> 这一节是本文件最重要的部分。以下内容来自与用户的对话，代码里没有注释体现。

### 9.1 已定决策

**D1. 这是一个"个人工具"，不是产品**
不做多用户、不做云同步、不做账号体系。所有设计以"一个人、一部手机、每天几十条脚本"为前提。任何增加复杂度的通用化设计都应拒绝。

**D2. 操作必须极简**
拍摄现场戴着手套、光线复杂、注意力在演员身上。所以：单击=播放暂停、按住=暂停、5 分钟自动息屏。不要增加"需要看屏幕才能操作"的交互。

**D3. 字号必须能开到很大**
演员离手机 1–3 米，字号默认 76sp、上限 100sp。这是刻意为之，不是没调好。任何"优化排版"的改动都必须先确认大字号下不破。

**D4. 音量键不再绑定功能（v1.9.0 决策）**
用户原话："实际使用时用不到"。之前绑定的是播放/暂停，现已移除，恢复系统默认调音量。**不要重新加回来。**

**D5. 已拍摄标记的视觉必须"重"**
用户要求"方便确认哪些脚本已经拍过了"。所以采用**整体变灰 + 标题删除线**这种强对比，而不是一个小圆点。改动时保持这个强度。

**D6. 筛选状态的默认值是"全部"**
每次进入列表默认显示全部，不记忆上次的筛选状态。理由是"进来先看全貌"。

**D7. 语音跟随功能已整体废弃（v1.9.0 决策）**
详见 §9.3。当前代码中**不存在**任何语音相关代码、权限、依赖。不要"顺手恢复"。

### 9.2 尚未决定 / 待用户确认

| 项 | 现状 | 用户态度 |
|---|---|---|
| **数据备份 / 导出** | 未实现。所有数据只在本机 SQLite | 2026-11-23 明确回复："暂时不用，需要了我再找你加"。**属于"随时可能被要求"的待办** |
| 脚本排序方式 | 固定按 `sort_order`（导入顺序） | 未讨论过"手动拖拽排序" |
| 已拍摄条目是否沉底 | 当前只是变灰，位置不变 | 未讨论 |
| 多选批量操作 | 无 | 未讨论 |

### 9.3 语音跟随功能的完整历史（重要背景）

2026-09-28 曾尝试给提词器加"语音跟随自动滚动"功能，前后迭代了 7 个版本（v1.7.0 → v1.8.2），最终**用户放弃**，v1.9.0 时整体剥离。

**失败原因链（供参考，不要重蹈覆辙）**：

1. **系统识别被 ROM 拦截**：OPPO ColorOS 拒绝第三方应用调用系统 `SpeechRecognizer`，即使权限已授予、麦克风自检通过，仍返回 error 9。
2. **改用 Vosk 本地离线识别**：绕开系统服务后识别确实通了，但引入了 66MB 模型，APK 从 4.7MB 膨胀到 66MB。
3. **对齐算法踩了行号换算的坑**：用「滚动量 ÷ 行高」估算行号，在大字号折行场景下完全失效，导致画面不跟随。修复后仍未达到"稳定可用"的体验。
4. **用户结论**：「算了，感觉还是不可以，不好弄」。

**当前状态**：

- 源码中**已无** `voice` 包、无 Vosk 依赖、无录音/联网权限
- 剥离前的源码备份在 `C:\Users\ERIC\Documents\题词软件制作\_backup_20261123\`
- 可安装的语音版 APK：`Teleprompter_1.8.2_语音版.apk`（66MB，包名 `com.personal.teleprompter.voice`，与正式版可共存）

**如果用户未来重新提出这个需求**，建议从"手动校准起点 + 关键词跳段"入手，而不是全自动逐字跟随（技术判断见当时的分析：逐字跟随在现场的稳定性天然不足）。

### 9.4 文档与代码的已知冲突（明确标注）

| 位置 | 说法 | 实际情况 |
|---|---|---|
| 用户画像 `USER.md` | "拍摄提词器 APP — 自研，迭代到 v1.6.1" | **已过时**。代码实际为 v2.2.1（versionCode 27） |
| 目录中的 `Teleprompter_1.8.2_语音版.apk` | 看起来像"另一个版本" | 它是**已废弃的分支**，包名不同（`.voice`），不属于正式版迭代线 |
| `_backup_20261123\` | 看起来像完整项目备份 | 只备份了 `java/`、`res/`、`app/build.gradle`、`AndroidManifest.xml`，**不含** `build.gradle`（根）、`settings.gradle`、`local.properties`、`teleprompter.jks` |

---

## 10. 建议的下一步工作计划

### 10.1 版本管理（已完成）

2026-12-02 已在项目根目录初始化 Git，并以 v2.0.0 建立初始提交 `c3fe7d3`；v2.1.0 的 UI 优化单独提交，便于对比和回滚。

```bash
cd "/c/Users/ERIC/Documents/题词软件制作/TeleprompterApp"
git init
# 创建 .gitignore，至少包含：
#   build/
#   app/build/
#   .gradle/
#   .idea/
#   local.properties
git add .
git commit -m "chore: 初始化仓库，当前版本 v2.0.0"
```

理由：这是所有后续改动的前提。当前任何一次误改都不可逆。

### 10.2 优先级 2：数据备份 / 导出（用户随时可能要求）

建议实现方式：

- **导出**：把 `scripts` 表全量查出来，序列化成与导入格式兼容的 JSON（含 `shot` 状态），通过 `ACTION_CREATE_DOCUMENT` 让用户存到任意位置
- **导入/恢复**：复用现有 `importFromJson`，但需要支持 `shot` 字段
- 入口建议放在首页的溢出菜单，不占用主界面

注意：`importFromJson` 目前是"按日期覆盖"，恢复场景需要确认是否保留这个语义。

### 10.3 优先级 3：补充基础测试

优先给 `TeleprompterDatabase` 加测试，覆盖：

- 建表 / 增量升级（v1 → v2 后旧数据仍在）
- JSON 导入（正常、重复导入、缺字段）
- `setShot` 与 `getAllDates` 的统计是否正确

### 10.4 优先级 4：小改进（等用户提出再做）

- 设置页底部显示当前版本号
- 已拍摄条目可选"沉底排序"
- 清理 `TeleprompterDatabase` 的重复 import

### 10.5 改动时的红线

1. **不要改 `applicationId` 和 `app_name`** —— 会让用户升级变成"装了个新 App"，数据不通
2. **不要改签名证书** —— 会导致无法覆盖安装
3. **不要用 `DROP TABLE` 做数据库升级** —— 会清空用户全部剧本
4. **不要用「高度 ÷ 行高」算行号** —— 大字号折行时会失效
5. **不要重新加回音量键绑定** —— 用户明确说用不到
6. **不要动大字号下的排版** —— 先确认 100sp 下显示正常

---

## 附：快速自检清单（接手后建议执行）

- [ ] 确认 §6.1 的 JDK / SDK / Gradle 三个路径都存在
- [ ] 执行一次 `assembleRelease`，确认能出包（约 30 秒）
- [ ] 用 `aapt2 dump badging` 确认包名 `com.personal.teleprompter`、版本 2.2.1
- [ ] 检查 `TeleprompterDatabase.DB_VERSION` 是否为 2、`onUpgrade` 是否为增量
- [ ] 确认源码中不存在 `voice` 包和 Vosk 依赖
- [ ] 与用户确认本次改动的具体范围，再动手

---

*本文件由 2026-12-02 的实际代码检查生成，非凭记忆撰写。若与代码不一致，以代码为准，并请更新本文件。*
