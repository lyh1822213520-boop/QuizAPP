# 刷题助手 QuizApp

> **最新版本：[v1.0.0](https://github.com/lyh1822213520-boop/QuizAPP/releases/tag/v1.0.0)** · 安装包下载：[Releases](https://github.com/lyh1822213520-boop/QuizAPP/releases/latest)（`QuizApp-v1.0.0.apk`，Android 8.0 及以上，允许安装未知来源应用即可安装）· 变更记录：[CHANGELOG.md](CHANGELOG.md)

一个用 **Kotlin + Jetpack Compose + Material 3 + Room** 写的 Android 刷题应用。题库来自 **2009–2025 年全国硕士研究生招生考试 408（计算机学科专业基础综合）真题** 的单选部分，共 677 道单选题。**v1.0.0** 汇总了里程碑 1–4 的全部功能：在按科目刷题、错题本、收藏、续做位置、重置进度、题干与图形排版（里程碑 2）和「问 AI」流式讲解（里程碑 3）的基础上，为全部 677 道题补齐了**参考解析**（按年份维护在 `tools/explanations/`，合并进题库 version 3），解析卡直接显示解析并标注「由 AI 生成，仅供学习参考」；同时产出了「自行导入题目与解析」入口的[设计方案](docs/import-design.md)（尚未实现）。此外，**W1 新增了 Spring Boot 后端 `backend/`**（注册 / 登录 / JWT 鉴权，MySQL 8），主页已接入后端登录，后续 W2 计划接入进度与收藏同步。

## 已完成的功能（里程碑 4）

- **408 真题题库**：`assets/questions.json` 首次启动自动导入 Room（677 题：数据结构 184、计算机组成原理 187、操作系统 170、计算机网络 136）；题库 `version` 变化时自动重新导入，不动答题记录
- **参考解析（677 题全覆盖）**：每道题都有一份按题号维护的参考解析（`tools/explanations/YYYY.json`，平均约 100 字，见「题库是怎么来的」）；解析卡在判定后直接显示，支持 `行内代码` 轻量渲染，底部注明「参考解析 · 由 AI 生成，仅供学习参考」；没有解析的题（如以后新增的年份）仍回退为「题库暂未收录本题的文字解析，正确答案是 X」
- **刷题页（408 统考真题主页面，Dock「刷题」，App 启动默认页）**：总进度（已练 x/677、正确率）、4 个科目卡片（已练/正确率/进度条，点进去开始 / 续做）、错题本与收藏入口、右上角「重置」
- **底部悬浮 Dock**：居中胶囊（圆角 + 阴影，悬浮在底部导航栏上方约 12dp，左右留白不贴边），两项「刷题」「主页」带图标与选中高亮（`FloatingDock` 放在各页面 Scaffold 的 bottomBar 槽，内容与 Snackbar 自动避让）。「刷题」= 回到 408 统考真题主页面（错题本 / 收藏列表也属于刷题这一侧，Dock 选中刷题；点它时先记录续做位置并关闭 AI 面板）；「主页」= 打开主页，目前主页只放后端账号登录入口，以后有需求再补充。**做题页不显示 Dock**：点开某一科 / 错题重做 / 收藏练习进入刷题会话后，底部只留「确定 / 下一题」操作区，避免做题时误触；点「退出」回到刷题主页面后 Dock 恢复
- **按科目练习**：从数据库按科目取题，题干上方带「科目 / 年份·题号 / 含图表」标签
- **题干结构化排版**：程序代码保留换行与 4 空格缩进（按花括号 / 循环自动缩进，等宽字体独立代码块、超长横向滚动）；`I/II/III`、`①②`、`（1）` 等列表每项独占一行；`prev | data | next` 结点结构用行内等宽代码；填空横线统一为 `______`；原卷两栏并排的代码（如 P0/P1 伪代码）拆成先后两个代码块；2013#7 的邻接矩阵排成等宽矩阵块
- **题目图形**：77 道含图 / 表的题已从原卷裁图（WebP，共约 1.2 MB）随 App 离线打包；图形按原卷位置插在题干段落之间（原表格里的单元格文字已从题干移除，不再重复），白底卡片显示示意图、表格、波形等，点击进入全屏预览（双指缩放 1x–4x + 拖动）
- **先选后确定**：点选项只是选中（可改选，高亮 + 「已选」标记），点底部「确定」才判正误；未选时「确定」不可点，判定后选项锁定、显示「下一题 / 查看结果」
- **左右滑动切题**：刷题页用 `HorizontalPager`，左右滑动切换上 / 下一题；每道题的选中与判定状态按题保存在本轮会话里，回看已判过的题保持原结果、不重复计分
- **题目抽屉**：右上角「题目」打开 `ModalBottomSheet` 题号网格（6 列），当前题蓝色、本轮答对绿色、答错红色、未判灰色；点任意题号直接跳题（远距离直接定位，相邻题翻页动画）
- **续做上次进度**：每个练习入口（每个科目、错题重做、收藏练习）各自记住上次停在哪道题（滑动 / 跳题也会更新），退出后再点开直接从那道题继续；整套练完一轮或点「再刷一遍」后下次从第一题开始
- **已答答案保存与红绿标记**：只要没点首页「重置」，重新进入任意练习（科目 / 错题重做 / 收藏练习）时，做过的题会直接把上次保存的作答恢复成已判状态——选错的选项标红「你的选择」、正确答案标绿、其余淡化，解析卡和「下一题」直接可用，题目抽屉也按绿 / 红显示；顶部「已答对 x 题」与结算页「答对 / 已答」包含恢复出来的作答。已判的题不能直接改选，解析卡底部「重做本题」可解锁当前题重新作答（重新「确定」后覆盖保存，错题重做答对会自动移出错题本）；「再刷一遍」清空本轮全部标记，重置则清空所有保存的记录（收藏保留）
- **判定与解析**：确定后正确选项标绿、错选标红、其余淡化；解析卡展示「回答正确/错误 + 正确答案 + 参考解析」，底部带「重做本题」「问 AI 讲解」入口
- **问 AI（流式讲解）**：刷题页顶栏「问 AI」随时可点，解析卡底部也有「问 AI 讲解」；点击弹出 `ModalBottomSheet` 对话面板。system prompt 自动带上当前题的题干、选项、正确答案、你的作答情况和参考解析（并说明参考解析由 AI 预生成、可能有误，以模型自己的推导为准）；**还没作答时先给提示、不直接报答案**，答错时先分析你选的选项错在哪
- **流式输出与对话控制**：回复由后端 SSE 逐段返回、实时追加显示（流式光标「▍」）；生成中可「停止」（保留已收到的内容）、出错显示原因并可「重试」、「新对话」清空当前题对话；每道题各自保留一段对话（仅内存，最多 30 题）；既可直接输入，也有随「未答 / 答错 / 答对」变化的 3 个快捷提问 chips；AI 回复支持粗体、行内代码、代码块、标题、列表的轻量 Markdown 渲染，气泡内文字可长按复制
- **AI 设置与连接测试**：面板右上角「设置」可修改后端地址 / 模型（可选）/ 访问口令（可选），保存前可「测试连接」（`GET /health`，显示「模拟模式 / 真实模型 · 模型名」）；设置存 SharedPreferences（`quiz_ai`）
- **后端代理（`server/`）**：零依赖 Node.js 服务（Node 18+），把 App 的请求转发到火山方舟（OpenAI 兼容 `chat/completions`，`stream: true`）并把 SSE 原样回传；**API Key 只存在服务端环境变量，不进 APK**；没配 Key 时自动进入模拟模式（返回一段固定演示文本）方便先联调整条链路；可选 `ACCESS_TOKEN` 访问口令校验
- **错题本**：答错自动收录；在「错题重做」里答对后自动移出；可一键开始重做
- **收藏**：刷题页右上角「☆ 收藏 / ★ 已收藏」随时切换，收藏页可开始练习
- **重置学习进度**：刷题页右上角「重置」→ 二次确认 → 清空全部答题记录、正确率、错题本和各入口续做位置（收藏保留），底部提示「学习进度已清空」
- **主页 · 后端账号（调试登录）**：主页目前只放登录：未登录显示「登录」按钮，点开调试登录弹窗（后端地址 / 用户名 / 密码，默认 `10.0.2.2:8080`，可改成 `127.0.0.1:8080` 配合 `adb reverse`），调用 Spring Boot 后端 `POST /api/user/login`（`remote/HttpQuizBackendClient`，`HttpURLConnection` + `org.json`，零新依赖）；成功后 JWT 存进 `SharedPreferences(quiz_backend)` 的 `backend_jwt`（与 AI 的 `quiz_ai` 访问口令完全分开）、主页显示「已登录：昵称」、Logcat 打出 `BackendClient: 登录成功 jwt=...`；失败（401 用户名或密码错误 / 40001 参数错误 / 服务未启动等）在弹窗内显示中文原因；已登录后可「退出登录」（只清 token 与昵称，保留后端地址）
- **后端（`backend/`，W1）**：Spring Boot 3.5.16 + MyBatis-Plus 3.5.19 + MySQL 8 + jjwt 0.12.7（JDK 17）；实现 `GET /api/ping`、`POST /api/user/register`（BCrypt + 唯一索引兜底 409）、`POST /api/user/login`（JWT，7 天）、`GET /api/user/me`（拦截器鉴权 401/200）；**17 个后端单元测试**全部通过；见 [`backend/README.md`](backend/README.md) 与 [`backend/docs/接口文档.md`](backend/docs/接口文档.md)
- **数据持久化**：作答记录、错题本、收藏、分类进度、续做位置全部存 Room，杀进程不丢；AI 设置存 SharedPreferences(`quiz_ai`)，后端登录会话存 SharedPreferences(`quiz_backend`)，AI 对话只在内存（退出 App 即清空）
- 深色 / 浅色主题自适应；**113 个 JVM 单元测试全部通过**（后端 `backend/` 另有 17 个 JUnit 测试）：34 个原有 ViewModel 测试 + 14 个「问 AI」ViewModel 测试 + **9 个后端登录 / 底部导航 ViewModel 测试** + 8 个题干解析 + 8 个 SSE 解析 + 5 个提示词构造 + 14 个 AI HTTP 客户端（用本机临时 HTTP 服务跑真实请求）+ **12 个后端登录 HTTP 客户端测试**（真实请求、401/40001/500 文案映射、连接失败、地址规整）+ 6 个 Markdown 渲染 + **3 个题库资产质量测试**（677 题全部带参考解析且长度合理、题号唯一 / 答案与选项合法、解析无未渲染标记）

## 截图（Android 17 / API 37 模拟器实测，真实题库数据）

| 首页 | 已选待确定 | 确定后判定 | 续做上次位置 | 题目抽屉 | 抽屉跳题 |
|---|---|---|---|---|---|
| ![首页](docs/screenshots/01_home.png) | ![已选待确定](docs/screenshots/02_quiz_selected.png) | ![确定后判定](docs/screenshots/03_wrong_feedback.png) | ![续做](docs/screenshots/04_resumed.png) | ![题目抽屉](docs/screenshots/08_question_drawer.png) | ![抽屉跳题](docs/screenshots/09_jump_by_number.png) |

| 错题本 | 重置确认 | 重置后 |
|---|---|---|
| ![错题本](docs/screenshots/05_wrongbook.png) | ![重置确认](docs/screenshots/06_reset_dialog.png) | ![重置后](docs/screenshots/07_home_after_reset.png) |

| 题目图形（二叉树） | 全屏预览 | 表格图形（插在段落之间） |
|---|---|---|
| ![题目图形](docs/screenshots/10_figure_tree.png) | ![全屏预览](docs/screenshots/11_figure_zoom.png) | ![表格图形](docs/screenshots/12_figure_table.png) |

| 代码块（时间复杂度） | 行内结点结构 | 矩阵题 | 列表题 |
|---|---|---|---|
| ![代码块](docs/screenshots/13_code_time_complexity.png) | ![行内结点结构](docs/screenshots/14_inline_node.png) | ![矩阵题](docs/screenshots/15_matrix.png) | ![列表题](docs/screenshots/16_list_items.png) |

| 解析卡「问 AI 讲解」 | 问 AI 面板（空会话 + 快捷提问） | 流式输出中（停止 / 光标） |
|---|---|---|
| ![解析卡入口](docs/screenshots/17_ai_explain_entry.png) | ![空会话](docs/screenshots/18_ai_empty.png) | ![流式输出](docs/screenshots/19_ai_streaming.png) |

| 完整回复（Markdown / 代码块） | 中途「停止」保留已收到内容 | AI 设置 + 测试连接 |
|---|---|---|
| ![完整回复](docs/screenshots/20_ai_reply.png) | ![停止生成](docs/screenshots/21_ai_stopped.png) | ![AI 设置](docs/screenshots/22_ai_settings.png) |

| 重新进入后恢复已答答案（红 / 绿 + 重做本题） | 题目抽屉同步显示已答 / 答错 |
|---|---|
| ![恢复已答答案](docs/screenshots/23_restored_answers.png) | ![抽屉恢复](docs/screenshots/24_drawer_restored.png) |

| 答对后的参考解析卡（含来源标注） | 答错后的参考解析（红 / 绿 + 参考解析） |
|---|---|
| ![参考解析](docs/screenshots/25_reference_explanation.png) | ![答错解析](docs/screenshots/26_explanation_wrong.png) |

| 刷题页（Dock「刷题」选中） | 主页 · 后端登录弹窗 |
|---|---|
| ![刷题页 Dock](docs/screenshots/27_practice_dock.png) | ![后端登录弹窗](docs/screenshots/28_backend_login_dialog.png) |

| 主页：已登录（昵称 + 后端地址） | 做题页（不显示底部 Dock，只留操作按钮） |
|---|---|
| ![已登录](docs/screenshots/29_home_logged_in.png) | ![做题页](docs/screenshots/30_quiz_session.png) |

> 以上 AI 截图是用**模拟模式**的后端代理实测的（本机没有火山方舟 Key），链路是 App → 后端代理 → SSE 流式 → 界面；配置 `ARK_API_KEY` 后无需改 App 即可切到真实豆包模型。

## 问 AI 是怎么工作的（里程碑 3）

```
┌──────────────┐  POST /api/chat  {model?, messages}   ┌──────────────┐  HTTPS stream=true  ┌────────────────┐
│  Android App │ ────────────────────────────────────▶ │  server.mjs  │ ──────────────────▶ │ 火山方舟 Ark    │
│  问 AI 面板   │ ◀────────── SSE  data: {...} ───────── │  代理 + 口令  │ ◀──── SSE 逐段 ──── │ 豆包大模型      │
└──────────────┘                                        └──────────────┘                     └────────────────┘
```

1. **为什么要后端代理**：模型 API Key 不能放进 APK，否则反编译就能拿走；代理还能加上访问口令、限制请求大小、屏蔽上游原始细节。App 里只有一个「后端地址 + 可选模型 + 可选口令」，**不保存任何模型 Key**
2. **请求消息怎么拼**：`AiPromptBuilder.systemPrompt()` 把题目信息拼成一条 `system` 消息——年份题号与科目、题干（去掉 `{{figure}}` 占位符和代码围栏、多余空行压成一个空行，保留缩进）、四个选项、正确答案、学生作答（未作答 / 已选未判 / 选了什么、对错）、参考解析（没有就写「暂无」）、含图题附一句「无法附图，请对照原图」——再加上 6 条回答要求（先结论后步骤；未作答先提示不公布答案；答错先指出错在哪；不重复抄题干；不要 LaTeX，公式用普通文本或行内代码，代码放 ` ``` ` 块；参考解析由 AI 预生成、可能有误，以模型自己的推导为准并可指出错误）。对话时发送 `system + 可见消息历史`
3. **流式协议**：`server.mjs` 响应 `text/event-stream`，每段是 OpenAI 兼容的 `data: {"choices":[{"delta":{"content":"..."}}]}`，最后 `data: [DONE]`；出错时发 `data: {"error":{"message":"..."}}`。App 的 `SseParser` 逐行解析：只取 `choices[0].delta.content`（忽略只有 `role` 的首块、`reasoning_content`、用量统计块），`[DONE]` 结束，错误事件交给界面
4. **Android 网络层**：没有引入 OkHttp / Retrofit，`HttpQuizAiClient` 直接用 `HttpURLConnection`（零依赖、包体不膨胀）：`POST {baseUrl}/api/chat`，`channelFlow` 里按行读 SSE、`send(Delta)` 给 ViewModel；一个 `launch(start = UNDISPATCHED) { awaitCancellation() }` 监听器在协程被取消（点「停止」/ 关面板）时立刻 `disconnect()`，打断阻塞中的 `readLine` 并通知服务端停止生成。地址容错：没写协议自动补 `http://`、去掉末尾 `/`、空地址回退默认值
5. **状态机（`AppViewModel`）**：`aiChat / aiSettings / aiConnection` 三个 `StateFlow`。`openAiChat()` 按当前题的作答状态生成 system prompt 与快捷提问（同一题再打开恢复上次对话）；`askAi()` 追加用户消息和空助手占位、置 `streaming=true` 后收集流：`Delta` 追加到占位消息、`Done` 结束、`Error` 去掉空占位并记录错误；`stopAi()` 取消任务但保留已收到的文字；`retryAi()` 丢掉失败的助手回复（含半截内容）用最后一条用户消息重发；`clearAiChat()` 只清空当前题；`closeAiChat()` 取消生成并把可见对话存进内存（`LinkedHashMap`，按题目 id 最多保留 30 题）
6. **界面（`AiChatSheet`）**：`ModalBottomSheet` 内「头部（标题 / 新对话 / 设置）+ 消息列表 + 输入栏」。空会话显示引导与 `SuggestionChip` 快捷提问；用户消息靠右（主色气泡）、AI 消息靠左（描边气泡 + 可复制 `SelectionContainer`）；流式时 AI 气泡末尾带「▍」光标、空内容时显示「正在思考…」、输入栏「发送」变「停止」；新内容到达用 `snapshotFlow` 自动滚到底部；出错卡片显示原因 + 「重试」。`AiMarkdown` 把回复拆成文字块与 ` ``` ` 代码块（等宽、横向滚动、未闭合围栏在流式时照常显示），文字块渲染 `**粗体**`、`` `行内代码` ``、`#` 标题、`- / *` 列表
7. **设置与测试连接**：`AiSettingsDialog` 里地址 / 模型 / 口令 三个输入框 + 「测试连接」按钮（`GET {baseUrl}/health` → 显示「连接成功（模拟模式 · 模型名）」或具体失败原因），弹窗带 `imePadding()` 避免键盘挡住按钮；保存时 trim、空地址回退默认地址，并重置连接测试结果
8. **后端 `server.mjs`**：`GET /health` 返回 `{ok, mock, model, authRequired}`；`POST /api/chat` 校验 JSON / 消息数量与长度（最多 60 条、单条 24000 字符、请求体 256 KB），可选校验 `X-Access-Token`，然后转发到 `{ARK_BASE_URL}/chat/completions`（`stream: true`），把上游 `data:` 行原样回传；客户端断开时 `AbortController` 同步中止上游；上游非 2xx 时提取 `error.message` 返回 `502`；没有 `ARK_API_KEY` 且未强制 `MOCK=0` 时用模拟回复（每 6 个字一段、间隔 `MOCK_DELAY_MS` 毫秒，默认 22）流式输出

### 启动 AI 后端

```bash
cd server
node server.mjs                 # 模拟模式：没配 ARK_API_KEY 时自动启用，直接可联调
# 接入真实豆包模型：
MOCK=0 ARK_API_KEY=你的方舟Key ARK_MODEL=doubao-seed-1-6-250615 node server.mjs
```

- 环境变量（`PORT` / `HOST` / `ARK_API_KEY` / `ARK_MODEL` / `ARK_BASE_URL` / `ACCESS_TOKEN` / `MOCK` / `MOCK_DELAY_MS`）、公网部署（Nginx 需 `proxy_buffering off` 才能流式、建议配 `ACCESS_TOKEN`）和 curl 验证示例见 [`server/README.md`](server/README.md)
- App 端「问 AI → 设置」：**模拟器**默认地址 `http://10.0.2.2:8787`（模拟器访问宿主机 localhost 的固定地址）；**真机**填 `http://电脑局域网IP:8787`（Windows 防火墙放行 8787）；公网填 `https://你的域名`
- 如果模拟器访问 `10.0.2.2:8787` 连不上（常见于防火墙 / 虚拟网络限制），可以改用 `adb reverse`：
  `adb reverse tcp:8787 tcp:8787`，然后在 App 的 AI 设置里把后端地址改成 `http://127.0.0.1:8787`（本次截图实测就是用这种方式连上本机模拟后端的）
- 真实模型的选择：`ARK_MODEL` 填方舟控制台里的模型名（如 `doubao-seed-1-6-250615`）或推理接入点 ID（`ep-xxxxxxxx`）；App 设置里的「模型」留空即用服务端默认，填了就覆盖服务端默认（`Mock` 模式忽略模型）
- 已知限制：AI 看不到题目配图（无法把裁图发给纯文本模型，含图题已在 prompt 里提醒模型）；对话不落库（退出 App 即清空）；暂不支持联网搜索、流式 Markdown 表格渲染

## 后端（`backend/`，W1）

> W1（2027-01-04 ~ 01-10）在分支 `feat/spring-backend` 上完成账号模块，已 `--no-ff` 合并回 `main`。详细启动 / 配置 / 排错见 [`backend/README.md`](backend/README.md)，接口字段与错误码见 [`backend/docs/接口文档.md`](backend/docs/接口文档.md)。

```
Android App ──(登录 / 后续同步)──▶ backend/  Spring Boot 3.5.16 :8080 ──JDBC──▶ MySQL 8（quizapp）
Android App ──(问 AI 流式对话)────▶ server/   Node 18+ 零依赖 :8787 ───────▶ 火山方舟（豆包）
```

- **与 `server/` 的分工**：`server/` 只做 AI 代理（不存用户数据）；`backend/` 做账号与业务数据。两者端口不同、存储不同，互不影响
- **接口（W1 已实现）**：
  | 方法 | 路径 | 鉴权 | 说明 |
  |---|---|---|---|
  | GET | `/api/ping` | 否 | 健康检查，返回 `"pong"` |
  | POST | `/api/user/register` | 否 | 注册，返回 `{id}`；重名 409 |
  | POST | `/api/user/login` | 否 | 登录，返回 `{token, nickname}` |
  | GET | `/api/user/me` | 是 | 当前用户 `{id, username, nickname}` |
- **统一返回**：`{code, msg, data}`，HTTP 状态码与业务码一致（`0` / `40001` 参数错误 / `401` 未登录或认证失败 / `409` 冲突 / `500` 服务异常）；鉴权头 `Authorization: Bearer <token>`（HS256，`sub` 为用户 id，7 天有效）
- **数据库**：`backend/sql/init.sql` 建库 `quizapp` 与 `t_user`（含唯一索引 `uk_username`）、`t_progress`、`t_favorite`（同步用表已建好，W2 接入）。App 的 677 题题库仍随 APK 打包，不上后端
- **密码与安全**：BCrypt 哈希存储（只引入 `spring-security-crypto`，未引 Spring Security 全家桶）；数据库密码 `DB_PASSWORD`、JWT 密钥 `JWT_SECRET`（≥32 字节）都只从环境变量读，仓库里没有真实密钥
- **启动**：

```bash
# 1) 启动 MySQL（本机便携版；重启电脑后需手动运行一次）
D://MySQL//start-mysql.bat

# 2) 首次建库建表（可重复执行）
mysql -h127.0.0.1 -P3306 -uroot -p --default-character-set=utf8mb4 < backend/sql/init.sql

# 3) 启动后端（JAVA_HOME 指向 JDK 17；DB_PASSWORD / JWT_SECRET 为环境变量）
cd backend
./mvnw -B test                 # 17 个后端单测
./mvnw -B spring-boot:run      # 8080 端口
```

- **App 联调**：主页登录弹窗默认地址 `http://10.0.2.2:8080`；若模拟器访问不通，执行 `adb reverse tcp:8080 tcp:8080` 并把地址改成 `http://127.0.0.1:8080`
- **后端测试**：`RTest` 3 + `JwtServiceTest` 6 + `UserServiceTest` 8 = **17 个全部通过**；接口实测见 `docs/demo/w1-api-flow.txt`，演示视频见 `docs/demo/w1-backend-demo.mp4`

## 题库是怎么来的

题库的题目与选项不是手写的，而是用 `tools/extract_bank.py` 从 `D:\xiaomi` 下的 17 套试卷 PDF（`2009.pdf`–`2025.pdf`）与答案 PDF 抽取生成；参考解析则是为每道题单独编写的（见第 7 步）：

1. **选项**：PyMuPDF 按行抽取文字 → 用「行首 A.」定位选项区（兼容两个选项排在同一行的情况）→ 清理页眉页脚、着重号乱码、上标换行（`O(n²)` → `O(n^2)`）。选项文本与原版保持一致
2. **题干（`version 2` 起改为版式重建）**：用坐标把页面重建成「行 → 片段」，再按题号切分，输出带轻量标记的 `stem`：
   - **上下标**：小字号片段按纵向位置还原为 `2^10`、`O(n^2)`；下标直接连写（`P0`、`P1`）
   - **代码块**：等宽字体（按字符步进宽度 ≈ 0.6em 自动识别，名字是子集化的 `CIDFont+Fn`）+ 内容特征识别代码行；同行 `//` 注释并入代码行；按 `{ }` 深度和 `for/while/if` 头部自动缩进（每级 4 空格），`{ 语句; }` 展开为多行；x 坐标间隔 > 70pt 视为两栏，拆成先后两个代码块
   - **列表**：行首 `I.` / `①` / `（1）` 的并列项（原卷常两栏排版）拆成每项一行，罗马数字标记统一为 `I. `
   - **特殊版式**：`prev data next` 结点结构 → 行内代码 `` `prev | data | next` ``；指令序列 `I1：…` 排成代码块；`P1：… P2：…` 并列段落分成两行；2013#7 的 4×4 邻接矩阵排成等宽矩阵块
   - **图形题**：用与裁图脚本相同的图形框判定，落在图框内的表格单元格文字从题干移除，在原位置留下 `{{figure}}` 占位符；题干段落因此在图形处自然分成「如图前 / 如图后」
   - **填空横线**：连续空格（`      。`）与原下划线统一为 `______`；着重号（含跨行）统一清除
3. **答案表**：17 年的 1–40 题答案逐页核对后保存在 `tools/answer_keys.json`
4. **科目**：按 408 试卷结构（1–11 数据结构、12–22 计组、23–32 操作系统、33–40 计网）由题号映射
5. **质量筛选**：`2009#4`、`2010#3`、`2017#8` 三道选项为纯图片的题剔除，其余 677 题保留
6. **参考解析（`version 3` 起）**：为全部 677 道题编写了参考解析，按年份存放在 `tools/explanations/2009.json` … `2025.json`（键为题号、值为解析文本，平均约 100 字，共约 7 万字），由 `tools/apply_explanations.py` 合并进 `questions.json` 的 `explanation` 字段并把 `version` 提升为 3：
   - 解析按「关键依据 + 推导 / 计算步骤 + 结论」组织，计算题给出代入过程与结果，概念题点明依据；含图题对照裁图给出结论
   - 解析是 **AI 生成的参考解析，不是官方解析**：以题库给定答案为锚逐题核对推导，但仍可能有不够严谨之处；发现后直接改对应的 `tools/explanations/YYYY.json` 再跑一次合并即可
   - `apply_explanations.py` 会校验「题库中每道题都有解析、没有多余题号、没有空解析、没有把 `{{figure}}` / 围栏误写进解析」，不一致时拒绝写入
7. **重新生成**（需要 `pip install pymupdf` 且本机有原卷 PDF 目录）：

```bash
python tools/extract_bank.py     # 输出 app/src/main/assets/questions.json（约 400 KB），末尾自动合并参考解析并提升 version
python tools/apply_explanations.py --check   # 只检查解析是否覆盖全部题目；去掉 --check 则只重新合并解析
```

题干在 JSON 里的轻量排版约定（App 端由 `StemText.kt` 解析）：

| 标记 | 含义 |
|---|---|
| 空行 | 分段（段落 / 列表块 / 代码块 / 图形块之间） |
| ```` ``` ```` 围栏 | 代码块开始 / 结束，内部保留换行与 4 空格缩进 |
| `{{figure}}` | 单独一行，表示题目图形应插在这里 |
| `` `...` `` | 行内代码（如结点结构字段 prev、data、next，用 ` / ` 分隔） |
| `______` | 填空横线（统一 6 个下划线） |

### 题目图形是怎么来的

`tools/extract_figures.py` 从同一批 PDF 里把图形裁出来，最终得到 **77 张 WebP（约 1.2 MB）**，索引写在 `assets/figures/index.json`（题目 id → 资源路径）：

1. **划题区**：用题号文本行的坐标把每页纵向切成 40 个题目区域（跨页题按页拆成多段）
2. **找对象**：每页收集嵌入位图（`get_image_info`）与矢量绘图（`get_drawings`，过滤代码块的浅灰底纹）
3. **聚类 + 过滤**：相邻对象聚成簇；丢弃细横线（填空横线，618 处）、代码块（含 `; { } for( …`，30 处）、行内小图标（如 `prev|data|next`，4 处）、纯文字框（如 HTTP 报文示例，1 处）
4. **擦边文字清理**：图形框只压到边线 4pt 以内的正文行（多为上一行或下一行的字头）会被裁掉，避免图里带半行字
5. **裁图**：`get_pixmap(clip=bbox, dpi=200)`（矢量图放大不糊，位图一并带上）→ WebP 质量 85
6. **例外处理**：`tools/figure_overrides.json` 手工修了 10 处版式特例——如 2010#8 / 2022#7 的图贴近相邻题、2016#1 等 5 张表格第一列/表头没有边框、2024#7 的图注在图下方

每张裁图都用拼图（`--sheet`）人工核对过。重新生成（需要 `pip install pymupdf pillow` 且本机有 `D:/xiaomi`）：

```bash
python tools/extract_figures.py --sheet ../figure_review   # 输出 77 张 webp + index.json + 核对拼图
```

> 已知局限：参考解析由 AI 生成、仅供学习参考（不是官方解析），个别题可能不够严谨；含图题的文字解析对照裁图给出，但「问 AI」仍无法附带图片；个别原卷印刷错误（如 2012#1 的 `fact(n-10)`）按原文保留。

## 技术栈（已在本机实际编译验证）

| 组件 | 版本 | 说明 |
|---|---|---|
| Gradle | 9.9.4 | 由 Wrapper 自动下载（`gradle-wrapper.properties` 指向腾讯云镜像） |
| Android Gradle Plugin | 9.5.3 | AGP 9 自带 Kotlin 编译（built-in Kotlin），不再应用 `kotlin-android` 插件 |
| Kotlin / Compose 编译器插件 | 2.5.0 | 只需 `org.jetbrains.kotlin.plugin.compose` |
| KSP | 2.3.16 | 处理 Room 注解 |
| Room | 2.8.5 | `room-runtime` / `room-ktx` / `room-compiler` |
| Compose BOM | 2026.09.00 | Compose UI 1.12.1 + Material3 1.4.0（对应 compileSdk 37.0） |
| compileSdk / targetSdk / minSdk | 37 / 37 / 26 | 本机 SDK 已装 `android-37.0`、`build-tools 36.0.0` |
| JDK | Android Studio 自带 JBR 25 | `D:\Android\Android studio\jbr` |
| 网络层 | `HttpURLConnection` + `org.json` | 不引入 OkHttp / Retrofit / 序列化库；`org.json` 仅用于 JVM 单测补真实实现（`testImplementation`） |
| 后端代理（AI） | Node.js 18+（本机 22） | `server/server.mjs` 零依赖，只用内置 `http` 与 `fetch` |
| 后端（账号 / 同步） | Spring Boot 3.5.16 + JDK 17 | `backend/`；MyBatis-Plus 3.5.19、MySQL 8.0.43、jjwt 0.12.7、BCrypt（`spring-security-crypto`）、Maven Wrapper 3.10.2 |

> 注：Compose BOM 2026.12.00（UI 1.13.x）要求 compileSdk 37.1+，本机只有 37.0，故暂用 2026.09.00。

## 如何运行

1. 用 **Android Studio** 打开本目录 `QuizApp/`，等待 Gradle Sync 完成。
2. 选模拟器或真机，点击 Run。首次启动会把 677 道题（含参考解析）导入 Room（约 1 秒，仅第一次）；之后题库 `version` 变了会自动重导题目表，不丢进度。
   - 不想自己编译：直接到 [Releases](https://github.com/lyh1822213520-boop/QuizAPP/releases/latest) 下载 `QuizApp-v1.0.0.apk` 安装（release 构建，目前使用 debug 签名，仅供个人学习安装体验）
3. 要用「问 AI」：先在本机启动后端代理（见上文「启动 AI 后端」，没 Key 也能用模拟模式），再在 App 的「问 AI → 设置」里确认后端地址并「测试连接」→ 保存。
4. 要用「主页 → 后端登录」：先启动 MySQL 与 `backend/`（见上文「后端（backend/，W1）」），再在主页登录弹窗填账号密码（模拟器若 `10.0.2.2:8080` 不通，改用 `adb reverse tcp:8080 tcp:8080` + `http://127.0.0.1:8080`）。
5. 命令行验证（本机已验证通过：**113 个单测全过，生成 debug 与 release APK**）：

```bash
export JAVA_HOME="D:/Android/Android studio/jbr"
export ANDROID_HOME="D:/Android/Sdk"
./gradlew testDebugUnitTest assembleDebug
```

APK 产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 目录结构

```
QuizApp/
├── tools/
│   ├── extract_bank.py              # PDF → questions.json（选项 + 版式重建的题干，末尾自动合并参考解析）
│   ├── extract_figures.py           # PDF → 题目图形裁图脚本（WebP + index.json）
│   ├── explanations/                # 参考解析源文件：2009.json … 2025.json（题号 → 解析文本，共 677 条）
│   ├── apply_explanations.py        # 把参考解析合并进 questions.json（校验全覆盖，version → 3）
│   ├── figure_overrides.json        # 10 处特殊版式的手动裁图框
│   └── answer_keys.json             # 2009–2025 单选答案表（已核对）
├── server/
│   ├── server.mjs                   # 零依赖 AI 代理：/api/chat SSE 转发火山方舟、/health、模拟模式、访问口令
│   └── README.md                    # 环境变量、接口、公网部署（Nginx 关缓冲 / systemd）、curl 验证
├── backend/                         # Spring Boot 后端（W1：账号 + JWT；W2/W3 同步与统计）
│   ├── README.md                    # 架构分工、技术栈、目录、快速开始、配置、测试、排错、W1 交付对照
│   ├── pom.xml / mvnw / .mvn/       # Maven 工程与 Wrapper（Maven 3.10.2）
│   ├── docs/01-现状盘点.md           # App 现状、Room 字段对照、与手册差异
│   ├── docs/接口文档.md              # 统一返回体、错误码、4 个已实现接口、W2/W3 契约草案
│   ├── sql/init.sql                 # 建库 quizapp + t_user / t_progress / t_favorite
│   └── src/main/java/com/quizapp/backend/
│       ├── common/                  # R、ErrorCode、BizException、GlobalExceptionHandler、JwtService
│       ├── config/                  # PasswordConfig、JwtAuthInterceptor、WebMvcConfig
│       ├── controller/              # PingController、UserController
│       ├── dto/ entity/ mapper/     # 请求 / 响应 DTO、User 实体、UserMapper
│       └── service/UserService.java # 注册、登录、当前用户
├── app/src/main/assets/
│   ├── questions.json               # 677 道题（version 3，题干为轻量排版文本，含参考解析）
│   └── figures/                     # 77 张图形 WebP + index.json
├── CHANGELOG.md                     # 版本变更记录（v1.0.0）
├── docs/
│   ├── screenshots/                 # 01–30 实测截图
│   ├── demo/                        # W1 演示：接口实测记录 w1-api-flow.txt、演示录屏 w1-backend-demo.mp4
│   └── import-design.md             # 「自行导入题目与解析」入口设计方案（落地前评审稿）
├── app/src/main/java/com/example/quizapp/
│   ├── QuizApplication.kt           # Application：手动依赖容器（DB + Repository + AI 设置存储 / 客户端 + 后端会话存储 / 客户端）
│   ├── MainActivity.kt              # 入口：edge-to-edge + 主题 + QuizAppRoot
│   ├── model/                       # Question / SubjectProgress / Subjects
│   ├── ai/
│   │   ├── AiModels.kt              # ChatMessage / AiSettings / AiStreamEvent / QuizAiClient 接口
│   │   ├── AiSettingsStore.kt       # 设置读写接口 + SharedPreferences 实现（quiz_ai）
│   │   ├── AiPromptBuilder.kt       # system prompt、作答情况描述、快捷提问、题干纯文本化
│   │   ├── SseParser.kt             # SSE 行 / data 负载解析（delta、[DONE]、error）
│   │   └── HttpQuizAiClient.kt      # HttpURLConnection 流式实现：POST /api/chat、GET /health、取消即断开
│   ├── remote/
│   │   ├── BackendModels.kt         # DEFAULT_BACKEND_BASE_URL / 地址规整 / BackendLoginResult / BackendSession / BackendException / QuizBackendClient 接口
│   │   ├── BackendSessionStore.kt   # 会话读写接口 + SharedPreferences 实现（quiz_backend，token key = backend_jwt）
│   │   └── HttpQuizBackendClient.kt # HttpURLConnection 登录实现：POST /api/user/login、错误文案映射
│   ├── data/
│   │   ├── BankParser.kt            # org.json 解析题库文件
│   │   ├── QuizRepository.kt        # 仓库接口 + DefaultQuizRepository（Room 实现 + 图形索引 + 版本重导）
│   │   └── db/                      # 4 张表 + DAO + QuizDatabase（含 1→2 迁移）+ 统计 / 恢复用投影（SubjectStatRow、LastChoiceRow）
│   └── ui/
│       ├── AppViewModel.kt          # 导入题库、页面导航（刷题页 / 主页 / 刷题会话 / 列表）、刷题会话、续做位置、重置、问 AI、后端调试登录状态、Dock 切换（goPractice / goHome）
│       ├── BackendUiState.kt        # 后端账号（调试）状态：会话 / 上次地址 / 登录中 / 错误 / 成功提示
│       ├── QuizAppRoot.kt           # 根组件：按 Screen 切换页面（默认刷题页），返回键 / 退出 / 返回回刷题页，接好 AI 回调、后端登录回调与 Dock 切换
│       ├── components/FloatingDock.kt # 底部悬浮 Dock（DockTab.Quiz / DockTab.Home，胶囊 + 图标 + 选中动画；做题页不显示）
│       ├── practice/PracticeScreen.kt # 刷题页（408 统考真题主页面）：总进度 + 科目进度 + 专项入口 + 重置 + Dock（选中刷题）
│       ├── home/HomeScreen.kt       # 主页：目前只放后端账号登录（账号卡片 + 登录弹窗 + Dock 选中主页）
│       ├── list/QuestionListScreen.kt  # 错题本 / 收藏列表（stemPreview 一行摘要 + Dock）
│       ├── quiz/                    # QuizUiState + QuizScreen（Pager 做题页 + 题目抽屉 + 图形显示/缩放 + 问 AI 入口；无底部 Dock）
│       │   └── StemText.kt          # 题干轻量排版解析：段落 / 代码块 / 图形占位 / 行内代码 / 列表摘要
│       ├── ai/                      # AiUiState + AiChatSheet（对话面板、设置弹窗、错误卡片）+ AiMarkdown（轻量 Markdown）
│       └── theme/                   # 色板、答对/答错语义色、字体
└── app/src/test/java/com/example/quizapp/
    ├── FakeQuizRepository.kt        # 内存版仓库
    ├── FakeQuizAiClient.kt          # 可编排的假 AI 客户端 + 内存设置存储
    ├── FakeQuizBackendClient.kt     # 假后端客户端 + 内存会话存储
    ├── AppViewModelTest.kt          # 34 个单元测试（导入、先选后确定、滑动跳题 / 回看、续做、恢复已答答案 / 重做本题、错题、收藏、重置、导航）
    ├── AppViewModelAiTest.kt        # 14 个「问 AI」ViewModel 测试（提示词、流式、停止、重试、每题历史、设置与连接测试）
    ├── AppViewModelBackendTest.kt   # 9 个后端登录 / 底部导航测试（成功保存会话、失败报错、本地校验、退出登录、初始刷题页与 Dock 切换）
    ├── StemTextTest.kt              # 8 个题干解析单元测试
    ├── AiPromptBuilderTest.kt       # 5 个提示词构造单元测试
    ├── SseParserTest.kt             # 8 个 SSE 解析单元测试
    ├── HttpQuizAiClientTest.kt      # 14 个 HTTP 客户端测试（本机 HttpServer 实测请求 / SSE / 错误映射 / health）
    ├── HttpQuizBackendClientTest.kt # 12 个后端登录客户端测试（真实请求、401/40001/500 映射、空响应、格式错误、连接失败、地址规整）
    ├── AiMarkdownTest.kt            # 6 个 AI 回复 Markdown 解析与渲染测试
    └── BankAssetTest.kt             # 3 个题库资产质量测试（677 题参考解析全覆盖 / 题号与答案合法 / 解析无未渲染标记）
```

## 数据库设计（Room，version 2）

| 表 | 主键 | 作用 |
|---|---|---|
| `questions` | `id`（year×100+number） | 题库：年份、题号、科目、题干（轻量排版文本）、四个选项、答案、是否含图、参考解析 |
| `question_progress` | `questionId` | 每题作答记录：作答次数、答错次数、上次所选、上次是否正确、更新时间 |
| `favorites` | `questionId` | 收藏表，`createdAt` 用于排序 |
| `session_positions` | `sessionKey` | 续做位置：`subject:科目名` / `wrong` / `favorite` → 上次所在题目 id |

- **错题本** = `question_progress.lastCorrect = 0` 的题（答错进入，重做答对自动移出）
- **分类进度** = 按 `subject` 聚合 `questions LEFT JOIN question_progress`
- **恢复红绿标记** = 进入练习时读取 `question_progress` 的 `lastChosen`（`lastCorrect` 由所选与答案比对得出），把对应题目标成已判状态；不改表结构
- **续做**：进入练习时按题目 id 在题单中定位上次位置；结算或「再刷一遍」会清掉该入口的记录，重置会清空整张表
- 版本迁移：`version 1 → 2` 用 `MIGRATION_1_2` 新建 `session_positions`，保留已有答题记录与收藏（已在装有 v1 数据的模拟器上实测升级成功）
- 作答时用 `@Upsert` 先读后写累加，读取、写入都在 `Dispatchers.IO`
- 图形索引不进数据库：`DefaultQuizRepository` 启动时把 `assets/figures/index.json` 读进内存，组装 `Question` 时挂上 `figure` 字段，并把 `hasFigure` 统一按「是否真的有裁图」计算（修正了以前按关键词猜出的 11 个误报 / 漏报）
- **题库版本重导入**：`questions.json` 的 `version` 字段与 `SharedPreferences(quiz_bank)` 里记录的版本不一致时，启动会重新导入 `questions` 表；答题记录 / 错题本 / 收藏 / 续做位置按题目 id 关联，不受影响（本次 version 2 → 3 升级实测：4 题进度、1 条收藏、续做位置全部保留，677 题解析全部入库）
- **AI 相关存储不在数据库里**：AI 设置（后端地址 / 模型 / 口令）在 `SharedPreferences(quiz_ai)`；对话只在 `AppViewModel` 内存中按题目保留（最多 30 题）
- **参考解析不需要新的 Room 迁移**：解析随题库 `questions.explanation` 一起导入；升级题库 version 时整表重导即可，解析覆盖 / 自定义题库的导入方案见 `docs/import-design.md`

## 关键设计说明

- **状态与界面分离**：`AppViewModel` 持有 `screen / home / session / favoriteIds / wrongQuestions / favoriteQuestions` 六个 `StateFlow`，以及 AI 相关的 `aiChat / aiSettings / aiConnection`；界面只读状态、回调事件。`QuizScreen` 无状态，可直接 `@Preview`；AI 相关回调打包成 `AiCallbacks`（全部有默认空实现），不给旧 `@Preview` 增加负担
- **先选后确定的状态机**：每道题的作答状态是 `QuestionAnswer(selectedOption, judged, correct)`，按题下标存在 `QuizUiState.answers` 里；`selectOption()` 只改选择（不写库、可改选），`confirmAnswer()` 才判正误并写库，`nextQuestion()` 要求当前题已判。`judgedCount / correctCount` 由 `answers` 派生，回看已判过的题不会重复计分；结算页按「答对 / 已答」统计。
- **已答答案的保存与恢复**：数据库 `question_progress.lastChosen / lastCorrect` 本来就是每题最近一次作答；`startSession()` 加载题目后调用 `repository.lastChoices()`（`SELECT questionId, lastChosen FROM question_progress`），把有记录的题按「题目下标 → `QuestionAnswer(selected, judged = true, correct = chosen == answerIndex)`」塞进 `QuizUiState.answers`，所以选项配色、解析卡、顶部计数、题目抽屉、结算页全部自动生效，不需要改渲染逻辑。若题库答案键更新，正确性按当前 `answerIndex` 重算。`redoCurrentQuestion()` 只把当前题从本轮 `answers` 里移除（不删库），重新选、点「确定」后走原来的 `recordAnswer()` 覆盖保存；「再刷一遍」重建空 `answers` 的会话但不删库，重置才清空 `question_progress`。
- **滑动切题与抽屉跳题**：`QuestionPagerContent` 里 `HorizontalPager` 承载每一题（`key` 用题目 id），滑动停下后 `snapshotFlow { pagerState.settledPage }` 同步给 `goToQuestion()`；反向由 `LaunchedEffect(state.currentIndex)` 把 Pager 滚到目标页（相邻页 `animateScrollToPage`，抽屉远距离跳转 `scrollToPage` 直接定位）。`goToQuestion()` 同时把新位置写进续做位置。
- **续做位置与并发**：每次切题 / 退出时把当前题 id 写入 `session_positions`，结算 / 重新开始 / 重置时清除；`AppViewModel` 记录最近一次位置写入任务，开始新练习或重置前先 `join()`，避免读到旧位置。
- **重置范围**：清空 `question_progress` + `session_positions`（同一事务），**不清空 `favorites`**；首页弹窗里明确告知用户，确认后底部 Snackbar 反馈。
- **图形显示**：`QuestionFigure` 用 `produceState` 在 `Dispatchers.IO` 从 assets 解码（`BitmapFactory` → `ImageBitmap`），白底圆角 `Surface` 适配深色主题，按图片宽高比 `aspectRatio` 撑满宽度；点击弹 `Dialog` 全屏预览，`detectTransformGestures` + `graphicsLayer` 实现缩放/平移。图形索引缺失或图片解码失败时只显示一行提示，不影响答题。
- **参考解析的维护与渲染**：解析的「源文件」是 `tools/explanations/YYYY.json`（按题号一条，方便单独修改与评审），`apply_explanations.py` 负责合并与完整性校验（缺题、多余题号、空解析、误写占位符都会拒绝写入），`extract_bank.py` 重新抽取时也会自动调用合并，所以不会出现「重新生成题库把解析弄丢」。App 端不需要额外改动数据层：`explanation` 本来就在 `questions` 表与 `Question` 里，只是以前为空；解析卡用 `inlineCodeAnnotated()`（与题干共用的行内代码渲染）显示正文，并加「参考解析 · 由 AI 生成，仅供学习参考」标注，「问 AI」的提示词把参考解析作为参考材料并提醒模型不要盲从
- **题干渲染**：`StemText.parseStem()` 把 `stem` 解析成 `Paragraph / Code / Figure` 块列表；`StemContent` 按顺序渲染（段落 `Text` 支持行内反引号代码 → 等宽 + 浅底 `SpanStyle`；代码块 `StemCodeBlock` 用 `FontFamily.Monospace`、`softWrap = false` + `horizontalScroll`；`{{figure}}` 处调用 `QuestionFigure`）。列表页用 `stemPreview()` 把排版文本压成一行摘要，不显示围栏 / 占位符 / 反引号。
- **问 AI 的状态机**：`AiChatUiState` 包含题目 id、标题、system prompt、快捷提问、可见消息、`streaming`、`error`。流式期间最后一条永远是 `assistant` 占位消息，`Delta` 直接拼到它后面（不可变列表复制，StateFlow 驱动重组）；`Error` 只移除「内容为空」的占位消息，已收到的半截内容保留供阅读、重试时丢弃；`stopAi()` 与关面板 / 切题 / 回首页 / 重置都会取消 `aiJob` 并清理进行中的状态。同一题重开面板会恢复对话；不同题的对话互相独立，`goHome` / 重置只清面板不丢历史（内存里保留到退出 App）
- **问 AI 的网络与取消**：`HttpQuizAiClient.stream()` 是冷流（`channelFlow` + `flowOn(ioDispatcher)`），每次收集才发请求；协程取消时监听子任务立刻 `disconnect()`，既让 App 侧 `readLine` 返回，也让服务端 `res.on('close')` 触发 `AbortController` 停止上游。HTTP 状态码映射成中文提示（401/403 口令、404 地址错、429 频繁、5xx 服务不可用 + 服务端 `error.message`）；连接失败也会给出「请确认服务已启动且地址正确」的提示
- **AI 回复渲染**：`AiMarkdown` 独立于题干的 `StemText`（题干有 `{{figure}}` 语义，AI 回复需要处理 `**粗体**`、标题、列表），同样是纯函数解析（`parseMarkdown` / `markdownAnnotated`），都有 JVM 单测；`SelectionContainer` 包住 AI 气泡方便长按复制
- **可测试性**：`QuizRepository`、`QuizAiClient`、`AiSettingsStore` 都是接口，`AppViewModel` 构造注入；单元测试用 `FakeQuizRepository`、`FakeQuizAiClient`（可编排流式脚本：分段回复 / 中途报错 / 挂起后取消）、`InMemoryAiSettingsStore` + `kotlinx-coroutines-test`，不依赖 Android / Room / 网络（另有 `FakeQuizBackendClient` / `InMemoryBackendSessionStore` 覆盖后端登录与 Dock 入口）；HTTP 客户端另有 14 + 12 个测试用 JDK 自带 `HttpServer` 起临时服务实测
- **手动依赖注入**：`QuizApplication` 里懒加载 `QuizDatabase`、`QuizRepository`、`AiSettingsStore`、`QuizAiClient`，根组件通过 `viewModelFactory` 注入。依赖仍少，暂不引入 Hilt
- **圆角/间距/配色**：卡片 `RoundedCornerShape(14~16.dp)`、页面左右 `20.dp`、主色 `#2563EB`，答对/答错语义色统一由 `MaterialTheme.quizColors` 提供；AI 气泡沿用同一套配色（用户气泡 `primaryContainer`、AI 气泡带描边、错误卡片 `errorContainer`）

## 下一步（按路线图）

- **W1 已完成**：Spring Boot 后端（`backend/`）账号模块 + App 主页后端登录 + 底部 Dock（刷题 / 主页）+ 做题页隐藏 Dock
- **W2 建议（按 W1 手册）**：进度与收藏同步（`POST /api/sync/upload`、`GET /api/sync/download`，表已建好；需在 App 端补 `updatedAt` 与取消收藏 / 重置的删除墓碑语义）+ 完整注册 / 登录界面；W3：服务端统计汇总与缓存
- **自行导入题目与解析（方案见 [docs/import-design.md](docs/import-design.md)）**：首页「导入题目与解析」入口 → 选文件 / 粘贴文本 → 校验预览 → 导入 → 立即生效；建议分三步：**M4.1 解析覆盖**（一张 `explanation_overrides` 表 + 解析器 + 导入页，把内置题的参考解析替换成自己的版本、可逐条恢复默认）→ **M4.2 自定义题库**（独立表 + 首页「我的题库」入口，沿用错题本 / 收藏 / 续做）→ **M4.3 表格与图片**（粘贴 / CSV 格式、zip 带图）
- **其他功能**：按年份 / 随机组卷练习；模拟考试计时与交卷；间隔重复复习（按遗忘曲线安排错题）；AI 对话持久化（Room 新表 + 迁移）、多轮总结 / 追问书签
- **AI 方向增强**：把「问 AI」扩展到错题本 / 收藏列表整页；支持联网搜索或知识库；多模型切换（不同后端 / 模型配置）；把题目配图上传给支持视觉的模型；BYOK 模式（用户自己的 Key 经代理转发、不落盘）
- **其他**：选项里若有代码 / 分条内容套用同样的轻量排版解析；深色主题下截一张 AI 面板的图补充文档；用 GitHub Actions 跑单测并发布 APK
