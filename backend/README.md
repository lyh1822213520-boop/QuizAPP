# QuizApp 后端（backend/）

刷题助手 QuizApp 的 **Spring Boot 后端**：W1 完成「账号」模块（注册 / 登录 / JWT 鉴权），W2 将接入进度与收藏同步，W3 做统计汇总。

> 与仓库根目录的 `server/` 不是一回事：`server/` 是 **AI 代理**（Node.js，端口 8787，转发火山方舟 SSE）；这里是 **业务后端**（Java，端口 8080，连 MySQL）。

## 1. 架构与分工

```
┌────────────────────────────┐
│  Android App（Kotlin）      │
│  Compose + Room + 本地题库   │
└───────┬────────────┬───────┘
        │            │
        │ 问 AI       │ 账号 / 后续同步（W2）
        ▼            ▼
┌──────────────┐  ┌──────────────────────────┐
│ server/       │  │ backend/（本目录）         │
│ Node 18+ 零依赖│  │ Spring Boot 3.5.16 :8080 │
│ :8787 代理 SSE │  │ MyBatis-Plus + JWT       │
└──────┬───────┘  └────────────┬─────────────┘
       │                       │ JDBC
       ▼                       ▼
 火山方舟（豆包模型）      MySQL 8（库 quizapp）
```

- **题库（677 题 + 77 张图）仍随 App 打包**，不上后端；后端只管账号与（W2 起）用户数据
- **AI 代理与业务后端完全独立**：App 的 AI 设置存 `SharedPreferences(quiz_ai)`（后端地址 + 可选访问口令），账号 token 存 `SharedPreferences(quiz_backend)` 的 `backend_jwt`
- 两个服务端口不冲突，可以同时启动

## 2. 技术栈（版本锁定理由见 `docs/01-现状盘点.md`）

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 17（Temurin 17.0.21.1） | `JAVA_HOME` 指向 JDK 17；Android 构建用的 JBR 25 不影响后端 |
| Spring Boot | **3.5.16** | 3.x 最后一版；不跟 4.x，因为 MyBatis-Plus 只提供 boot3 starter |
| MyBatis-Plus | 3.5.19（`mybatis-plus-spring-boot3-starter`） | 单表 CRUD 直接用 `BaseMapper`，无 XML |
| MySQL | 8.0.43 + `mysql-connector-j` | 库 `quizapp`；连接串带 `serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true` |
| JWT | `jjwt` 0.12.7（api / impl / jackson） | HS256，`sub=userId`，默认有效期 168 小时（7 天） |
| 密码哈希 | `spring-security-crypto`（**只引这一个**，不引 Spring Security 全家桶） | BCrypt，库里以 `$2a$10$` 开头 |
| 校验 | `spring-boot-starter-validation` | `@Valid` + `@NotBlank` / `@Pattern` / `@Size` |
| 工具 | Lombok、Maven Wrapper（3.10.2） | 用 `mvnw` 不用本机装 Maven |

## 3. 目录结构

```
backend/
├── README.md                       # 本文件
├── pom.xml                         # 依赖与版本
├── mvnw / mvnw.cmd / .mvn/         # Maven Wrapper（Maven 3.10.2）
├── docs/
│   ├── 01-现状盘点.md               # 现有 App 的模块 / 数据库 / 与手册差异
│   └── 接口文档.md                  # 接口契约（统一返回体、错误码、接口详情、W2/W3 草案）
├── sql/
│   └── init.sql                    # 建库建表（可重复执行）：t_user / t_progress / t_favorite
└── src/
    ├── main/
    │   ├── java/com/quizapp/backend/
    │   │   ├── BackendApplication.java        # 启动类 + @MapperScan
    │   │   ├── common/
    │   │   │   ├── R.java                     # 统一返回体 {code,msg,data}
    │   │   │   ├── ErrorCode.java             # 0 / 40001 / 401 / 409 / 500
    │   │   │   ├── BizException.java          # 业务异常
    │   │   │   ├── GlobalExceptionHandler.java# 全局异常 → 统一返回体 + 对应 HTTP 状态码
    │   │   │   └── JwtService.java            # JWT 签发 / 解析
    │   │   ├── config/
    │   │   │   ├── PasswordConfig.java        # BCryptPasswordEncoder Bean
    │   │   │   ├── JwtAuthInterceptor.java    # /api/** 拦截器，校验 Bearer token
    │   │   │   └── WebMvcConfig.java          # 注册拦截器与放行路径
    │   │   ├── controller/
    │   │   │   ├── PingController.java        # GET /api/ping
    │   │   │   └── UserController.java        # register / login / me
    │   │   ├── dto/                           # RegisterRequest / LoginRequest / ...（含校验注解）
    │   │   ├── entity/User.java               # t_user 实体
    │   │   ├── mapper/UserMapper.java         # extends BaseMapper<User>
    │   │   └── service/UserService.java       # 注册、登录、查当前用户
    │   └── resources/application.yml          # 端口 / 数据源 / MyBatis-Plus / JWT 配置
    └── test/java/com/quizapp/backend/
        ├── common/RTest.java                  # 3 个
        ├── common/JwtServiceTest.java         # 6 个
        └── service/UserServiceTest.java       # 8 个（Mockito + 真 BCrypt）
```

## 4. 快速开始

### 4.1 前置条件

- JDK 17（`JAVA_HOME` 指向它，`mvnw` 优先用 `JAVA_HOME`）
- MySQL 8 已启动，`root` 密码已知（本机为便携版：`D:\MySQL\start-mysql.bat` 启动，`stop-mysql.bat` 停止）
- 两个**环境变量**（不要写进仓库，`application.yml` 里只写 `${...}` 占位）：

| 变量 | 必填 | 说明 |
|---|---|---|
| `DB_PASSWORD` | 是 | MySQL `root` 密码（本地开发用） |
| `JWT_SECRET` | 是 | HS256 签名密钥，**至少 32 字节**；没配或过短启动时直接报错。可用 `openssl rand -base64 48` 生成 |

设置方式（任选）：
- Windows 用户级环境变量（设置一次，之后 IDEA 直接 Run 即可）：`setx DB_PASSWORD "..."`、`setx JWT_SECRET "..."`，重开终端生效
- Git Bash 临时注入（下面示例用这种）：

```bash
export JAVA_HOME="/d/JDK17/jdk-17"
export PATH="/d/JDK17/jdk-17/bin:$PATH"
export DB_PASSWORD="你的 MySQL root 密码"
export JWT_SECRET="至少 32 字节的随机串"
```

### 4.2 建库建表（只需一次，可重复执行）

```bash
mysql -h127.0.0.1 -P3306 -uroot -p --default-character-set=utf8mb4 < backend/sql/init.sql
```

创建库 `quizapp`（`utf8mb4_0900_ai_ci`）与三张表：`t_user`、`t_progress`、`t_favorite`，索引见脚本注释。

### 4.3 启动

```bash
cd backend
./mvnw -B spring-boot:run          # 或在 IDEA 里运行 BackendApplication
```

看到 `Tomcat started on port 8080` 即成功。

### 4.4 验证（curl）

```bash
# 1) 健康检查
curl -s http://127.0.0.1:8080/api/ping
# {"code":0,"msg":"ok","data":"pong"}

# 2) 注册
curl -s -X POST http://127.0.0.1:8080/api/user/register \
  -H "Content-Type: application/json" \
  -d '{"username":"lyh_test","password":"secret123","nickname":"小明"}'
# {"code":0,"msg":"ok","data":{"id":1}}

# 3) 登录（拿 token）
curl -s -X POST http://127.0.0.1:8080/api/user/login \
  -H "Content-Type: application/json" \
  -d '{"username":"lyh_test","password":"secret123"}'
# {"code":0,"msg":"ok","data":{"token":"eyJ...","nickname":"小明"}}

# 4) 带 token 访问受保护接口
curl -s http://127.0.0.1:8080/api/user/me -H "Authorization: Bearer <上一步的 token>"
# {"code":0,"msg":"ok","data":{"id":1,"username":"lyh_test","nickname":"小明"}}

# 5) 错误场景
curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:8080/api/user/me   # 401 未登录
```

接口字段、校验规则、全部错误码见 [`docs/接口文档.md`](docs/接口文档.md)。

### 4.5 安卓模拟器联调

1. 启动后端（8080）和 MySQL
2. App 里打开 **主页 → 登录**，后端地址默认 `http://10.0.2.2:8080`
3. 如果模拟器访问 `10.0.2.2:8080` 超时（本机虚拟网络 / 防火墙原因），改用端口反向映射：

```bash
adb reverse tcp:8080 tcp:8080
# 然后把 App 登录弹窗里的后端地址改成 http://127.0.0.1:8080
```

登录成功后：主页显示「已登录：昵称」，token 存在 `SharedPreferences(quiz_backend)` 的 `backend_jwt`，Logcat 打出 `BackendClient: 登录成功 jwt=...`。

## 5. 配置说明（`src/main/resources/application.yml`）

| 配置项 | 值 / 来源 | 说明 |
|---|---|---|
| `server.port` | `8080` | 与 AI 代理 8787 错开 |
| `spring.datasource.url` | `jdbc:mysql://localhost:3306/quizapp?...` | 时区、编码、`allowPublicKeyRetrieval=true`（`caching_sha2_password` 需要） |
| `spring.datasource.username` | `root` | 本地开发 |
| `spring.datasource.password` | `${DB_PASSWORD:}` | 环境变量注入，仓库里没有密码 |
| `mybatis-plus.configuration.map-underscore-to-camel-case` | `true` | `created_at` → `createdAt` |
| `mybatis-plus.configuration.log-impl` | `StdOutImpl` | 开发期控制台打印 SQL；上线去掉 |
| `app.jwt.secret` | `${JWT_SECRET:}` | HS256 密钥，≥32 字节 |
| `app.jwt.expire-hours` | `168` | token 有效期 7 天（W1 不做 refresh token） |

本地私有覆盖（可选）：新建 `application-local.yml`（已在 `.gitignore`）并加 `--spring.profiles.active=local`。

## 6. 测试

```bash
cd backend
./mvnw -B test
```

当前 **17 个单元测试全部通过**（约 7 秒）：`RTest` 3 个（统一返回体）、`JwtServiceTest` 6 个（签发 / 解析 / 篡改 / 过期 / 错密钥）、`UserServiceTest` 8 个（注册校验、BCrypt 真校验、重名 409、登录成功 / 密码错 / 用户不存在、profile）。测试不依赖 MySQL（Mapper / JwtService 用 Mockito 模拟）。

## 7. W1 接口一览

| 方法 | 路径 | 鉴权 | 说明 |
|---|---|---|---|
| GET | `/api/ping` | 否 | 健康检查，返回 `"pong"` |
| POST | `/api/user/register` | 否 | 注册：`username` 4–20 位字母数字下划线，`password` 6–20 位无空格，`nickname` 可选 ≤20 字；重名 409 |
| POST | `/api/user/login` | 否 | 登录：返回 `{token, nickname}`；失败统一 401「用户名或密码错误」 |
| GET | `/api/user/me` | **是** | 当前登录用户 `{id, username, nickname}`（不含密码） |

- 统一返回 `{code, msg, data}`，HTTP 状态码与业务码一致（0/40001/401/409/500）
- 鉴权：`Authorization: Bearer <token>`；缺失返回 401「未登录」，无效 / 过期 / 篡改返回 401「登录已过期，请重新登录」
- 并发同名注册由 `t_user.uk_username` 唯一索引兜底：`DuplicateKeyException` → 409「用户名已存在」（实测 8 线程并发只成功 1 个）
- **W2 / W3 待做**：`POST /api/sync/upload`、`GET /api/sync/download`、`GET /api/stats/summary` 只在接口文档里有契约草案，代码未实现

## 8. 常见问题

| 现象 | 原因 / 解决 |
|---|---|
| 启动报 `app.jwt.secret 未配置或不足 32 字节` | 设置环境变量 `JWT_SECRET`（≥32 字节）；IDEA 里在 Run Configuration 的 Environment variables 里填 |
| 启动报 `Access denied for user 'root'@'localhost'` | `DB_PASSWORD` 没设或不对；确认 MySQL 在跑（`D:\MySQL\start-mysql.bat`） |
| 启动报 `Communications link failure` | MySQL 没启动，或端口不是 3306 |
| `Table 'quizapp.t_user' doesn't exist` | 还没执行 `sql/init.sql` |
| 8080 被占用 | 上次的 `spring-boot:run` 没停干净；`netstat -ano | grep :8080` 找 PID 结束，或停掉 IDEA 里的运行 |
| 模拟器登录提示「无法连接到后端」 | 后端没启动；或 `10.0.2.2:8080` 不通 → `adb reverse tcp:8080 tcp:8080` 并在弹窗里改地址为 `http://127.0.0.1:8080` |
| 模拟器提示「用户名或密码错误」 | 账号要先注册；库里已有测试账号 `lyh_test` / `secret123`（本地演示用，不存在于云端） |

## 9. W1 交付对照

| 手册要求（软件部分） | 状态 |
|---|---|
| D0 环境 / 分支 / 基线 | ✅ JDK 17、MySQL 8.0.43、`feat/spring-backend` 分支、App 单测 92 基线 |
| D1 现状盘点 + 接口文档 + init.sql | ✅ `docs/01-现状盘点.md`、`docs/接口文档.md`、`sql/init.sql` |
| D2 骨架 + 统一返回 + 全局异常 + `/api/ping` | ✅ 提交 `f8933d1`、`cc29e8f` |
| D3 `t_user` 实体 + Mapper | ✅ 提交 `feb0631` |
| D4 注册（校验 + BCrypt + 唯一索引 409） | ✅ 提交 `6b79ac8` |
| D5 登录 + JWT + 拦截器 + `/api/user/me` | ✅ 提交 `63b1816`、`de38272` |
| D6 安卓端登录接入 + 单测 + 模拟器联调 | ✅ `remote/HttpQuizBackendClient`、主页登录弹窗、模拟器实测通过 |
| D7 文档 + 演示 + `--no-ff` 合并回 main | ✅ 本文件、演示录屏、合并提交 |

## 10. 后续（W2 起，按需实现）

- 进度 / 收藏同步：`POST /api/sync/upload`、`GET /api/sync/download`（表已建好：`t_progress`、`t_favorite`；需要在 App 端补 `updatedAt` 与「取消收藏 / 重置」的删除墓碑语义）
- 统计汇总：`GET /api/stats/summary`（服务端聚合 + 缓存）
- 账号完善：完整注册 / 登录页面（W2）、刷新 token、改密码
- 部署：打包 jar、`application-prod.yml`、HTTPS 反向代理（如 Nginx）
