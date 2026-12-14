# 拍摄提词器（TeleprompterApp）

> 一款为信息流广告 / 短视频拍摄现场打造的**纯离线、极轻、零广告**原生 Android 提词器 App。  
> 当前版本：**v2.2.2（`versionCode 28`）**｜主力实测设备：**OPPO Reno Ace（1080×2400，90Hz）**

---

## 一、 项目前因后果（为什么要自己做？）

在高频视频拍摄现场（年均 100+ 拍摄日、1700+ 条素材），市面上的通用提词器存在几个明显痛点：

1. **纸质提词单痛点**：现场改稿频繁、打印浪费、翻页容易乱。
2. **通用提词器不贴合工作流**：大多按单篇文档管理，无法按 **「拍摄日期 → 产品线 → 多条脚本」** 的层级组织一天十几条甚至几十条台词，也无法直观标记“哪条已经拍过”。
3. **广告/联网/膨胀**：不需要账号、不需要云同步、不需要会员订阅，只需要一台装在三脚架/提词器上的备用机（OPPO Reno Ace），在室内外各种光线下稳定、丝滑、超大字号地给 1–3 米外的演员提词。

因此决定用 AI 辅助开发一套完全贴合自己拍摄工作流的个人工具，经历了完整的实战迭代：

| 阶段 / 版本 | 核心演进 |
|---|---|
| **v1.0 – v1.6** | 跑通 JSON / TXT 导入、全屏滚动、字号/行距/边距/配色/镜像/行高亮/防烧屏息屏等基础能力。 |
| **v1.7 – v1.8.2（已废弃分支）** | 曾尝试“语音跟随自动滚动”：ColorOS 拦截了系统 `SpeechRecognizer`，换用本地离线 Vosk 模型又导致 APK 从 4.7MB 膨胀到 66MB，且大字号折行对齐体验不稳，最终在实战中果断放弃。 |
| **v1.9.0** | 彻底剥离语音识别与录音权限，回归纯粹离线轻量；应实拍习惯取消音量键绑定。 |
| **v2.0.0** | 新增单条脚本「已拍摄」强对比标记（灰显 + 删除线）、首页「已拍 N/M」、列表「全部 / 只看没拍的」筛选。 |
| **v2.1.0 – v2.1.3** | 全面 UI 优化、横屏设置弹窗专用布局、真机适配、提词页顶部脚本信息栏与一键恢复默认参数。 |
| **v2.2.0 – v2.2.1** | 支持从微信/文件管理器直接分享 `.json` 导入；支持 SAF 记住文件夹一键增量扫描新日期，并自动跳过早于今天的过期文件。 |
| **v2.2.2（当前）** | 滚动引擎升级为 `Choreographer` 90Hz VSync 亚像素丝滑滚动；修复息屏切回不常亮 & 二次编辑旧标题 Bug；提词底栏新增「标记已拍」直接返回列表；字号预设改为 `60/76/88/100`；首页新增卡片进度条、FAB 滚动自动收缩、弱化删除键并统一「提词」文案。 |

---

## 二、 核心功能一览

* **真实拍摄工作流闭环**
  * 助理生成当天 JSON → 微信直接“用其他应用打开/分享”到「拍摄提词器」，或首页一键扫描已授权文件夹。
  * 首页按拍摄日期倒序展示，带脚本数、台词行数、演员信息和底部进度条。
  * 进入某天 → 按产品线分组展示脚本，支持「全部 / 只看没拍的」一键筛选。
  * 拍完一条 → 点提词底栏 **「标记已拍」** 自动灰显并退回列表，按导演现场调度自由挑下一条。
* **极简现场提词体验**
  * **90Hz VSync 丝滑滚动**：1–10 档匀速调节，支持 0–15 秒启动延迟。
  * **盲操手势**：单击任意位置 = 播放/暂停；按住屏幕（>200ms 或滑动）= 临时暂停，松手自动继续。
  * **大字号与多环境适配**：字号 `12–100sp`（默认 `76sp`，快捷预设 `60 / 76 / 88 / 100`）、行距 `0.5–3.0`、左右边距 `0–80dp`、加粗、6 套高对比度配色、反射玻璃镜像模式、隔行高亮、横屏锁定。
  * **防烧屏保护**：5 分钟无操作弹出 5 秒倒计时提示，确认/超时后自动退回桌面交由系统息屏。
* **极轻极安全**：纯原生 Android（Java + XML + SQLite），无第三方 SDK、无网络/录音/定位权限，Release 包体仅 ~4.5 MB，冷启动 ~225ms。

---

## 三、 JSON 导入格式规范

每个拍摄日一个 `.json` 文件，UTF-8 编码：

```json
{
  "date": "1214",
  "actors": "番茄",
  "scripts": [
    {
      "name": "开场痛点版-01",
      "product": "产品A",
      "lines": [
        "第一行台词内容",
        "第二行台词内容"
      ]
    }
  ]
}
```

---

## 四、 技术栈与项目结构

* **语言与框架**：Java 17、Android SDK 34（`minSdk 24`, `targetSdk 34`）、AndroidX + Material 1.11、原生 `SQLiteOpenHelper`
* **核心源码**：
  * `app/src/main/java/com/personal/teleprompter/MainActivity.java` — 首页日期列表、JSON 分享导入、SAF 文件夹增量扫描
  * `app/src/main/java/com/personal/teleprompter/ScriptListActivity.java` — 按产品线分组的脚本列表、已拍标记与筛选、TXT 导入
  * `app/src/main/java/com/personal/teleprompter/TeleprompterActivity.java` — 全屏提词播放、90Hz `Choreographer` 滚动、手势、设置弹窗、自动息屏
  * `app/src/main/java/com/personal/teleprompter/EditActivity.java` — 脚本新建与现场改稿
  * `app/src/main/java/com/personal/teleprompter/SearchActivity.java` — 跨日期全局搜索
  * `app/src/main/java/com/personal/teleprompter/data/TeleprompterDatabase.java` — SQLite 持久化（`DB_VERSION = 2`）
* **详细交接文档**：更多历史决策、踩坑记录与环境细节见 [HANDOFF.md](HANDOFF.md)。

---

## 五、 构建与无损升级指南

### 1. 签名文件说明（非常重要！）
* 为安全起见，签名证书 `teleprompter.jks` 和本机路径配置 `local.properties` **不会提交到 Git 仓库**（已在 `.gitignore` 中排除）。
* **换电脑继续开发时**：请务必将原电脑根目录下的 `teleprompter.jks` 手动拷贝到新电脑的项目根目录 `TeleprompterApp/teleprompter.jks`。只有使用同一套签名，才能通过 `adb install -r` **无损覆盖安装**，保留手机上已导入的所有剧本和已拍记录。

### 2. 编译命令
* **新电脑（标准环境）**：安装 JDK 17 + Android SDK（Platform 34 & Build-Tools 34.0.0），在项目根目录创建 `local.properties` 指定 `sdk.dir`，执行：
  ```bash
  gradle assembleRelease
  ```
* **原电脑（Trae 遗留离线环境）**：具体路径与离线命令见 [HANDOFF.md](HANDOFF.md) §6。
* **无损安装到手机**：
  ```bash
  adb install -r app/build/outputs/apk/release/app-release.apk
  ```

---

## 六、 换电脑 / 换 AI 接力开发提示词（直接复制使用）

以后如果你换了一台电脑，或者换了新的 AI 编程工具（如 Antigravity / Claude Code / Codex / Cursor 等），把仓库 `git clone` 下来后，直接把下面这段提示词发给它，它就能 100% 无缝接手：

```markdown
你现在接手我的个人 Android 项目「拍摄提词器（TeleprompterApp）」。请先完整阅读仓库根目录的 `README.md` 和 `HANDOFF.md`，再开始任何代码修改。

在开发和修改时，请严格遵守以下红线与规范：
1. **定位**：这是我（视频拍摄前期负责人）个人自用的纯离线提词器，主力设备为 OPPO Reno Ace（1080×2400，90Hz）。保持极轻、纯原生 Java + XML + SQLite，不要引入多余的第三方库、网络权限或复杂架构。
2. **禁止破坏升级兼容性**：
   - 绝对不要修改 `applicationId`（`com.personal.teleprompter`）和 `app_name`。
   - 必须使用项目根目录的 `teleprompter.jks` 签名，每次发版递增 `versionCode` 和 `versionName`。
   - `TeleprompterDatabase` 升级必须做增量 `ALTER TABLE`，严禁 `DROP TABLE`。
3. **已确认的交互约束（不要擅自改回去）**：
   - 提词页单击=播放/暂停，按住/滑动=临时暂停（松手恢复），5分钟无操作自动息屏且 `onResume` 恢复常亮。
   - 音量键不绑定任何功能，保留系统默认调音量。
   - 语音跟随功能已验证不适用并彻底剥离，不要重新加回。
   - 拍摄现场不按固定顺序连拍，提词页底栏的「标记已拍」按钮点击后应标记已拍并直接返回脚本列表，不要自动跳下一条。
   - 提词滚动必须保持 `Choreographer` VSync 亚像素滚动以适配 90Hz 屏幕；字号需支持到 100sp（默认 76sp）。
4. **交付要求**：
   - 修改完成后执行 `assembleRelease` 编译签名包，并校验包名、版本号与签名。
   - 如果手机通过数据线连着电脑，使用 `adb install -r` 无损覆盖安装（切勿先卸载）。
   - 同步更新 `README.md` / `HANDOFF.md` 中的版本记录，并做好清晰的 Git 提交。

我现在需要你帮我做的新需求/修改是：
【在这里写你的具体需求】
```
