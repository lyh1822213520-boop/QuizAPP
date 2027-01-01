# AI 代理服务（server/）

刷题助手的「问 AI」功能不直接连模型，而是经过这个**零依赖的 Node.js 小服务**转发：

```
Android App  ──POST /api/chat──▶  server.mjs  ──HTTPS──▶  火山方舟 Ark（豆包）
             ◀──SSE 流式文本───              ◀──SSE────
```

- **API Key 只放在服务端环境变量里**，不会被打包进 APK，也不会出现在手机上
- 零依赖（只用 Node 18+ 内置的 `http` / `fetch`），不需要 `npm install`
- 没配 `ARK_API_KEY` 时自动进入**模拟模式**，返回一段固定演示文本，方便先联调整条链路

## 本地启动

```bash
# 1. 模拟模式（不调模型，验证链路）
node server.mjs

# 2. 接入真实豆包模型
MOCK=0 ARK_API_KEY=你的方舟Key ARK_MODEL=doubao-seed-1-6-250615 node server.mjs
```

PowerShell：

```powershell
$env:MOCK = "0"
$env:ARK_API_KEY = "你的方舟Key"
$env:ARK_MODEL = "doubao-seed-1-6-250615"
node server.mjs
```

启动后：

- 浏览器 / curl 访问 `http://127.0.0.1:8787/health` 应返回 `{"ok":true,...}`
- Android **模拟器**里「AI 设置」的后端地址填 `http://10.0.2.2:8787`（模拟器访问宿主机的固定地址）
- 真机与电脑在同一 Wi-Fi 时填 `http://电脑局域网IP:8787`（Windows 防火墙需要放行 8787 端口）

## 环境变量

| 变量 | 默认值 | 说明 |
|---|---|---|
| `PORT` | `8787` | 监听端口 |
| `HOST` | `0.0.0.0` | 监听地址；只给模拟器用可设 `127.0.0.1` |
| `ARK_API_KEY` | 空 | 火山方舟 API Key；为空时自动进入模拟模式 |
| `ARK_MODEL` | `doubao-seed-1-6-250615` | 模型名，或方舟控制台里推理接入点的 ID（`ep-xxxxxxxx`） |
| `ARK_BASE_URL` | `https://ark.cn-beijing.volces.com/api/v3` | 方舟 OpenAI 兼容接口地址 |
| `ACCESS_TOKEN` | 空 | 可选访问口令。设置后 App 必须在「AI 设置」里填同样的口令（请求头 `X-Access-Token`） |
| `MOCK` | 自动 | `1` 强制模拟回复；`0` 强制真实调用（缺 Key 时返回明确报错） |
| `MOCK_DELAY_MS` | `22` | 模拟模式每小段回复的间隔毫秒数；调大（如 `150`）便于观察流式输出或测试「停止」 |

## 接口

### `GET /health`

```json
{ "ok": true, "mock": false, "model": "doubao-seed-1-6-250615", "authRequired": false }
```

App 的「AI 设置 → 测试连接」会调用它。

### `POST /api/chat`

请求（`Content-Type: application/json`）：

```json
{
  "model": "可选，覆盖服务端默认模型",
  "messages": [
    { "role": "system", "content": "你是 408 辅导老师…" },
    { "role": "user", "content": "给我一点提示" }
  ]
}
```

响应 `Content-Type: text/event-stream`，每个事件是 OpenAI 兼容的增量块，最后以 `data: [DONE]` 结束：

```
data: {"choices":[{"delta":{"content":"先看"}}]}

data: {"choices":[{"delta":{"content":"循环次数…"}}]}

data: [DONE]
```

出错时：HTTP 层错误返回 `{"error":{"message":"…"}}`；流已开始后出错则发一条 `data: {"error":{"message":"…"}}` 并结束。

限制：请求体最大 256 KB、最多 60 条消息、单条消息最多 24000 字符（App 只发当前这道题 + 本轮对话，正常远小于上限）。

## 部署到公网（建议）

公网部署时**务必设置 `ACCESS_TOKEN`**，否则任何人都能消耗你的方舟额度。

- **Nginx 反代**：SSE 必须关闭缓冲，否则流式会变成一次性返回：

  ```nginx
  location / {
      proxy_pass http://127.0.0.1:8787;
      proxy_http_version 1.1;
      proxy_set_header Host $host;
      proxy_buffering off;
      proxy_cache off;
      proxy_read_timeout 300s;
  }
  ```

- **进程守护（systemd 示例）**：

  ```ini
  [Service]
  ExecStart=/usr/bin/node /opt/quizapp-ai/server.mjs
  Environment=ARK_API_KEY=你的Key
  Environment=ARK_MODEL=doubao-seed-1-6-250615
  Environment=ACCESS_TOKEN=换成足够长的随机串
  Restart=always
  ```

- 需要 HTTPS 时（推荐：App 端正式发布应走 `https://`），在 Nginx / 云负载均衡上配好证书，App「AI 设置」里填 `https://你的域名`。
- 也可以部署到任意支持 Node 18+ 的容器 / Serverless 平台（命令 `node server.mjs`，端口读 `PORT`），但要注意平台是否支持流式响应。

## 用 curl 快速验证

```bash
curl http://127.0.0.1:8787/health

curl -N -X POST http://127.0.0.1:8787/api/chat \
  -H "Content-Type: application/json" \
  -H "X-Access-Token: 你的口令" \
  -d '{"messages":[{"role":"user","content":"你好"}]}'
```
