#!/usr/bin/env node
/**
 * 刷题助手 · AI 代理服务（零依赖，Node 18+）
 *
 * 作用：把 App 发来的对话请求转发给火山方舟（豆包）的 OpenAI 兼容接口，
 * 并以 SSE 流式返回。API Key 只保存在服务端环境变量里，不进 APK。
 *
 * 接口：
 *   GET  /health    健康检查（App 的「测试连接」会调用）
 *   POST /api/chat  请求体 { messages: [{role, content}], model? }，响应 text/event-stream
 *
 * 环境变量：
 *   PORT            监听端口，默认 8787
 *   HOST            监听地址，默认 0.0.0.0（真机同局域网访问需要）
 *   ARK_API_KEY     火山方舟 API Key（不配置时自动进入模拟模式）
 *   ARK_MODEL       模型名或推理接入点 ID，默认 doubao-seed-1-6-250615
 *   ARK_BASE_URL    方舟 API 地址，默认 https://ark.cn-beijing.volces.com/api/v3
 *   ACCESS_TOKEN    可选；设置后 App 必须带 X-Access-Token 请求头才能调用 /api/chat
 *   MOCK            1 = 强制模拟回复（不调上游，用来联调链路）；0 = 强制真实调用
 *   MOCK_DELAY_MS   模拟模式每小段之间的间隔毫秒数，默认 22（调大可以观察流式 / 测试「停止」）
 */
import http from 'node:http';

const PORT = Number(process.env.PORT || 8787);
const HOST = process.env.HOST || '0.0.0.0';
const ARK_BASE_URL = (process.env.ARK_BASE_URL || 'https://ark.cn-beijing.volces.com/api/v3').replace(/\/+$/, '');
const ARK_API_KEY = process.env.ARK_API_KEY || '';
const ARK_MODEL = process.env.ARK_MODEL || 'doubao-seed-1-6-250615';
const ACCESS_TOKEN = process.env.ACCESS_TOKEN || '';
// 没有配 Key 时默认走模拟模式；显式 MOCK=0 则强制真实调用（缺 Key 时报错，方便排查配置）
const MOCK = process.env.MOCK === '1' || (process.env.MOCK !== '0' && !ARK_API_KEY);
const MOCK_DELAY_MS = Math.max(0, Number(process.env.MOCK_DELAY_MS || 22));

const MAX_BODY_BYTES = 256 * 1024;
const MAX_MESSAGES = 60;
const MAX_CONTENT_CHARS = 24_000;

const CORS_HEADERS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type, X-Access-Token',
};

function httpError(status, message) {
  return Object.assign(new Error(message), { status });
}

function sendJson(res, status, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(status, {
    ...CORS_HEADERS,
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body),
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

function sseHeaders(res) {
  res.writeHead(200, {
    ...CORS_HEADERS,
    'Content-Type': 'text/event-stream; charset=utf-8',
    'Cache-Control': 'no-cache, no-transform',
    Connection: 'keep-alive',
    // 放在 Nginx 后面时禁用缓冲，否则流式会被攒成一次性返回
    'X-Accel-Buffering': 'no',
  });
  res.flushHeaders?.();
}

/** 原样转发一条 SSE data 负载（字符串或可 JSON 序列化的对象） */
function sseData(res, payload) {
  if (res.writableEnded || res.destroyed) return;
  res.write(`data: ${typeof payload === 'string' ? payload : JSON.stringify(payload)}\n\n`);
}

/** 以 OpenAI 兼容格式输出一段增量文本，App 端只认 choices[0].delta.content */
function sseDelta(res, content) {
  sseData(res, { choices: [{ delta: { content } }] });
}

function sseError(res, message) {
  sseData(res, { error: { message } });
}

function readBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        reject(httpError(413, '请求体过大'));
        req.removeAllListeners('data');
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
    req.on('error', reject);
  });
}

function normalizeMessages(raw) {
  if (!Array.isArray(raw) || raw.length === 0) throw httpError(400, 'messages 不能为空');
  if (raw.length > MAX_MESSAGES) throw httpError(400, `messages 最多 ${MAX_MESSAGES} 条`);
  const out = [];
  for (const item of raw) {
    if (!item || typeof item !== 'object') throw httpError(400, 'messages 格式不正确');
    const role = item.role === 'system' || item.role === 'assistant' ? item.role : 'user';
    const content = typeof item.content === 'string' ? item.content : '';
    if (!content.trim()) continue;
    if (content.length > MAX_CONTENT_CHARS) throw httpError(400, '单条消息过长');
    out.push({ role, content });
  }
  if (!out.some((m) => m.role === 'user')) throw httpError(400, '至少需要一条用户消息');
  return out;
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/** 模拟模式回复：不调上游，用来验证 App → 代理 → SSE 整条链路 */
function mockReply(messages) {
  const lastUser = [...messages].reverse().find((m) => m.role === 'user')?.content ?? '';
  const quoted = lastUser.length > 80 ? `${lastUser.slice(0, 80)}…` : lastUser;
  return [
    '【模拟模式】服务端还没有配置 ARK_API_KEY，下面这段是本地演示文本，用来验证「App → 后端代理 → SSE 流式输出 → 界面」整条链路。',
    '',
    `**你刚才问的是**：${quoted}`,
    '',
    '配置真实模型只要两步：',
    '1. 在火山方舟控制台开通模型并创建 API Key；',
    '2. 设置环境变量后重启本服务：',
    '',
    '```',
    'MOCK=0 ARK_API_KEY=你的Key ARK_MODEL=doubao-seed-1-6-250615 node server.mjs',
    '```',
    '',
    '之后 App 端不用改任何代码，就能收到豆包模型的真实讲解。',
  ].join('\n');
}

async function streamMock(res, messages, signal) {
  const reply = mockReply(messages);
  sseHeaders(res);
  sseData(res, { choices: [{ delta: { role: 'assistant' } }] });
  for (let i = 0; i < reply.length; i += 6) {
    if (signal.aborted) return;
    sseDelta(res, reply.slice(i, i + 6));
    if (MOCK_DELAY_MS > 0) await sleep(MOCK_DELAY_MS);
  }
  if (signal.aborted) return;
  sseData(res, '[DONE]');
  res.end();
}

async function streamArk(res, messages, model, signal) {
  if (!ARK_API_KEY) {
    throw httpError(500, '服务端未配置 ARK_API_KEY（想先联调可设置 MOCK=1 或去掉 MOCK=0）');
  }

  let upstream;
  try {
    upstream = await fetch(`${ARK_BASE_URL}/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${ARK_API_KEY}`,
      },
      body: JSON.stringify({ model, messages, stream: true }),
      signal,
    });
  } catch (err) {
    if (signal.aborted) return;
    throw httpError(502, `连接火山方舟失败：${err?.message || err}`);
  }

  if (!upstream.ok) {
    const text = await upstream.text().catch(() => '');
    let detail = text.slice(0, 300);
    try {
      detail = JSON.parse(text)?.error?.message || detail;
    } catch {
      /* 上游返回的不是 JSON，保留原始片段 */
    }
    throw httpError(502, `火山方舟返回 ${upstream.status}：${detail || '未知错误'}`);
  }
  if (!upstream.body) throw httpError(502, '火山方舟没有返回内容');

  sseHeaders(res);
  const decoder = new TextDecoder();
  let buffer = '';
  let sawDone = false;

  try {
    for await (const chunk of upstream.body) {
      if (signal.aborted) break;
      buffer += decoder.decode(chunk, { stream: true });
      let idx;
      while ((idx = buffer.indexOf('\n')) >= 0) {
        const line = buffer.slice(0, idx).trim();
        buffer = buffer.slice(idx + 1);
        if (!line.startsWith('data:')) continue;
        const payload = line.slice(5).trim();
        if (!payload) continue;
        if (payload === '[DONE]') sawDone = true;
        sseData(res, payload);
      }
    }
    if (signal.aborted) return;
    if (!sawDone) sseData(res, '[DONE]');
    res.end();
  } catch (err) {
    if (signal.aborted) return;
    sseError(res, `上游流式中断：${err?.message || err}`);
    res.end();
  }
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);

  if (req.method === 'OPTIONS') {
    res.writeHead(204, CORS_HEADERS);
    res.end();
    return;
  }

  try {
    if (req.method === 'GET' && url.pathname === '/health') {
      sendJson(res, 200, { ok: true, mock: MOCK, model: ARK_MODEL, authRequired: Boolean(ACCESS_TOKEN) });
      return;
    }

    if (req.method === 'POST' && url.pathname === '/api/chat') {
      if (ACCESS_TOKEN && req.headers['x-access-token'] !== ACCESS_TOKEN) {
        throw httpError(401, '访问口令不正确');
      }

      const raw = await readBody(req);
      let body;
      try {
        body = JSON.parse(raw || '{}');
      } catch {
        throw httpError(400, '请求体不是合法的 JSON');
      }

      const messages = normalizeMessages(body.messages);
      const model =
        typeof body.model === 'string' && body.model.trim()
          ? body.model.trim().slice(0, 120)
          : ARK_MODEL;

      // App 断开（停止生成 / 关掉面板）时，同步通知上游停止
      const controller = new AbortController();
      res.on('close', () => {
        if (!res.writableEnded) controller.abort();
      });

      if (MOCK) {
        await streamMock(res, messages, controller.signal);
      } else {
        await streamArk(res, messages, model, controller.signal);
      }
      return;
    }

    sendJson(res, 404, { error: { message: '接口不存在' } });
  } catch (err) {
    const status = err?.status || 500;
    const message = err?.message || '服务器内部错误';
    if (!res.headersSent) {
      sendJson(res, status, { error: { message } });
    } else if (!res.writableEnded) {
      sseError(res, message);
      res.end();
    }
  }
});

// 流式回复可能持续几十秒，不限制单次请求总时长
server.requestTimeout = 0;
server.headersTimeout = 30_000;
server.keepAliveTimeout = 65_000;

server.listen(PORT, HOST, () => {
  console.log('刷题助手 AI 代理已启动');
  console.log(`  监听地址: http://${HOST}:${PORT}`);
  console.log(`  运行模式: ${MOCK ? '模拟模式（MOCK）' : `火山方舟（模型 ${ARK_MODEL}）`}`);
  console.log(`  访问口令: ${ACCESS_TOKEN ? '已启用（X-Access-Token）' : '未启用（任何人可调用，公网部署建议设置 ACCESS_TOKEN）'}`);
  console.log('  模拟器访问: http://10.0.2.2:' + PORT + '（Android 模拟器访问本机）');
});

for (const sig of ['SIGINT', 'SIGTERM']) {
  process.on(sig, () => {
    console.log(`\n收到 ${sig}，正在关闭…`);
    server.close(() => process.exit(0));
    setTimeout(() => process.exit(0), 1500).unref();
  });
}
