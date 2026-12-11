# CityPick 城觅

面向本地探店与城市好去处的图文分享社区，采用 **Java + Spring Boot 3.5 + MyBatis-Plus + MySQL 8.4 + Redis + Vue 3** 构建。

项目采用高定编辑感 · 印刷杂志风（Archival Print Magazine）双界面设计：社区前台以冷调宣纸白（`#F2F3F0`）为底，搭配深松林墨绿（`#143D30`）、暗朱砂（`#8C3128`）、衬线主标题、封面特辑跨栏排版与通栏细墨线画报网格；运营后台（`.admin-shell`）采用极深松墨目录栏（`#0E1714`）与同源冷调宣纸画布、四列印刷 KPI 数据带及同色系 ECharts 图表。两端共享同一套 REST API 与基于 JWT + Redis 黑名单的权限体系。

[![后端集成测试](https://img.shields.io/badge/backend_tests-13_passed-2ea44f)](#验收与测试)
[![接口冒烟](https://img.shields.io/badge/smoke_checks-67_passed-2ea44f)](#验收与测试)
[![前端构建](https://img.shields.io/badge/frontend_build-passed-2ea44f)](#验收与测试)
[![缓存压测](https://img.shields.io/badge/redis_cache-1.88x_QPS-176c6b)](#笔记详情缓存对比压测)

> 当前定位是可运行、可压测、可讲解的单体全栈项目；仓库内的演示账号、探店笔记与互动记录均为本地种子数据。

## 界面预览

### 社区前台

| 发现流瀑布流（1440px） | 响应式发现流（390px） |
| --- | --- |
| ![社区发现流桌面端](docs/images/discover-desktop.png) | ![社区发现流移动端](docs/images/discover-mobile.png) |

| 近 7 天实时热榜 | 笔记详情与两级评论 |
| --- | --- |
| ![实时热榜](docs/images/hot-ranking.png) | ![笔记详情](docs/images/note-detail.png) |

| 创作者主页与共同关注 |
| --- |
| ![创作者主页](docs/images/user-profile.png) |

### 运营管理后台

| 运营概览与 ECharts 可视化 |
| --- |
| ![管理端运营概览](docs/images/admin-overview.png) |

## 核心能力

### 社区前台

- **匿名探索与多维检索**：未登录即可浏览发现流（游标分页无重无漏）、近 7 天实时热榜、笔记详情、创作者公开主页与粉丝/关注列表；支持频道、热门标签与关键词组合筛选。
- **创作与草稿箱**：支持上传 1~6 张配图（文件扩展名与真实文件头魔数双重校验），保存草稿、从草稿箱发布、编辑与软删除笔记；被管理员下架的笔记禁止作者自行重新发布。
- **轻社交与两级评论**：支持点赞、收藏幂等切换与实时计数；支持一级评论与二级回复，删除一级评论同事务连带软删全部直属二级回复并重算 `comment_count`。
- **关注流与共同关注**：支持关注/取消关注（禁止自关注），查看按发布时间排序的关注流与两人共同关注成员。

### 运营管理后台

- **运营概览**：汇总总成员数、已发布笔记、已下架笔记、总互动量 KPI，以及近 7 日发布与互动趋势、各频道占比、热榜 Top 5 三组 ECharts 可视化图表。
- **内容与频道治理**：按状态/频道/关键词检索全站笔记；填写原因下架违规笔记后即时移出公开流、热榜与关注流（仅作者本人及管理员可见下架原因），支持恢复上架与重新算榜；支持频道新增与启停。
- **成员管控与审计追踪**：支持启用/禁用成员账号（写入 Redis 禁用态实时拦截已签发 JWT），关键治理动作通过 `@AuditLog` 持久化到 `audit_logs`。

## 关键设计与 MySQL / Redis 协作

| 场景 | 实现方案 | 对应 ADR |
| --- | --- | --- |
| 点赞 / 收藏一致性 | 以 MySQL 为唯一真相源，先锁笔记行再用 `(note_id, user_id)` 唯一索引防重并在同事务维护计数，提交后删详情缓存并刷热榜 | [ADR-0001](docs/adr/0001-mysql-source-of-truth-for-interactions.md) |
| 笔记详情缓存三防 | `cp:note:detail:{id}` 采用 Cache-Aside：60s 空值哨兵防穿透、`SET NX EX` 互斥锁防击穿、30min + 0~5min 随机 TTL 防雪崩；支持 `X-Benchmark-Bypass-Cache: true` 旁路直查 MySQL | [ADR-0002](docs/adr/0002-cache-aside-with-null-cache-and-mutex.md) |
| 关注流 Feed | 发布公开笔记时同步写扩散 `noteId` 至粉丝收件箱 `cp:feed:inbox:{userId}`（ZSet 保留最近 200 条）；缓存缺失时回源 MySQL 重建，读取时自动过滤取关与非 `PUBLISHED` 笔记 | [ADR-0003](docs/adr/0003-fan-out-on-write-following-feed.md) |
| 近 7 天实时热榜 | Redis ZSet `cp:hot:notes:7d` 按 `(like*3 + bookmark*4 + comment*5 + view*0.2 + 1) / (ageHours + 2)^1.2` 计算分值，互动与 5 分钟去重浏览实时刷新，定时任务每 10 分钟重算衰减并剔除超期/下架笔记 | [ADR-0004](docs/adr/0004-time-decayed-hot-ranking-in-redis.md) |
| 共同关注与会话安全 | Redis Set `SINTER` 计算共同关注（缺失回源重建）；登出将 JWT `jti` 写入黑名单、禁用态实时拦截；`@RateLimit` 与 `@PreventResubmit` 基于 Redis 实现限流与防重提交 | [database.md](docs/design/database.md) |
| 关键词检索边界 | 发现流关键词直接由 MySQL 承担，不引入 Elasticsearch，保持轻量基础栈定位 | [ADR-0005](docs/adr/0005-mysql-search-without-elasticsearch.md) |

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 后端 | Java 21（兼容 JDK 25 运行）、Spring Boot 3.5.16、Spring Security 6、Spring Validation、Spring AOP |
| 数据与缓存 | MyBatis-Plus 3.5.18、Flyway、MySQL 8.4（端口 `3308`）、Redis 8.10（端口 `6380`） |
| 认证与文档 | JJWT 0.12.6（HMAC-SHA512 + Redis 黑名单）、BCrypt、springdoc-openapi / Swagger UI |
| 前端 | Vue 3.5、Vite 8、Vue Router 4.5、Pinia 3.0、Element Plus 2.9、ECharts 5.6、Axios 1.7 |
| 验证 | JUnit 5 真实库集成测试、Shell + `jq` 端到端冒烟脚本、Python 并发压测脚本 |

## 系统结构

```text
Browser (127.0.0.1:5174)
  ├─ 社区前台 (Archival Print Magazine): /discover · /hot · /following · /notes/:id · /publish · /users/:id
  └─ 管理后台 (.admin-shell): /admin/overview · /admin/notes · /admin/channels · /admin/users · /admin/audit-logs
        │
        └─ Vite dev proxy (/api, /uploads) ──▶ Spring Boot REST API (127.0.0.1:8081)
                                                  ├─ JwtAuthenticationFilter (Redis 黑名单 & 禁用态实时校验)
                                                  ├─ AOP (@RateLimit / @PreventResubmit / @AuditLog)
                                                  ├─ Service & MyBatis-Plus Mapper
                                                  ├─ MySQL 8.4 (:3308, 11 张表 + Flyway)
                                                  └─ Redis 8.10 (:6380, 缓存 / 收件箱 / 热榜 / 共同关注 / 限流)
```

## 验收与测试

### 1. 后端真实集成测试（13 / 13）

测试连接本机真实 MySQL `3308`（`citypick_test` 库）与 Redis `6380`（DB `1`）：

```bash
cd backend
./mvnw test
```

| 测试类 | 用例数 | 覆盖内容 |
| --- | --- | --- |
| `AuthAndSecurityIntegrationTest` | 2 | 注册/登录/登出 JWT 黑名单、账号禁用实时失效、非管理员访问 `/api/admin/**` 返回 403 |
| `NoteCacheAndFeedIntegrationTest` | 2 | 详情 Cache-Aside 命中、空值缓存防穿透、并发互斥防击穿、编辑删缓存、发现流游标分页无重无漏 |
| `InteractionAndCommentIntegrationTest` | 2 | 点赞/收藏幂等与并发防重（无死锁）、禁止三级评论嵌套、删一级评论连带软删二级回复并重算 `comment_count` |
| `FollowAndFeedIntegrationTest` | 2 | 关注流写扩散、收件箱缺失回源 MySQL 重建、取关隔离、自关注返回 400、共同关注 `SINTER` |
| `HotRankingAndAdminIntegrationTest` | 1 | 近 7 天时间衰减热榜排序、管理员下架即时移出热榜/发现/关注、作者可见下架原因且不可自行恢复、恢复上架 |
| `RateLimitAuditUploadIntegrationTest` | 3 | `@RateLimit` 触发 429 限流、`@AuditLog` 持久化与运营概览聚合、图片魔数校验 |
| `DemoDataInitializerIntegrationTest` | 1 | 演示数据幂等初始化、16 张实景配图拷贝与热榜预热 |

### 2. 端到端接口冒烟（67 / 67）

确保中间件与后端已启动后执行：

```bash
./scripts/smoke-test.sh
```

脚本完成 **67 项校验**并自动清理临时测试笔记，覆盖：健康检查、匿名发现流/热榜/详情/主页、未登录关注流 401、`linxi` 登录与身份校验、草稿创建与草稿箱查询、发布公开、点赞/收藏幂等计数、一级评论 + 二级回复 + 级联删除、关注/取关/自关注 400/共同关注、`admin` 下架/权限隔离/恢复/审计日志，以及登出后 JWT 立即 401 失效。

### 3. 前端构建与浏览器走查

```bash
cd frontend && npm run build
```

已验证生产构建通过（包含按印刷杂志风全量重构并经 `npm run build` 278ms 构建通过），且在真实浏览器中完成发现流（1440px 封面特辑 + 3 列画报网格，及 390px 移动端零溢出）、编年体实时热榜（`/hot`）、笔记详情（`/notes/1`）、创作者主页（`/users/3`）与管理端总编室运营概览（`/admin/overview` 3 组 ECharts 图表）全流程走查。

### 4. 笔记详情缓存对比压测

通过 `scripts/cache-benchmark.sh`（Python `ThreadPoolExecutor` + HTTP Keep-Alive，**20 并发共 1000 次请求**，每路预热 100 次）在本地真实环境实测 `GET /api/notes/1`（后端默认关闭缓存旁路 `ALLOW_CACHE_BYPASS=false`，压测前需先以 `ALLOW_CACHE_BYPASS=true` 启动后端）：

```bash
cd backend && ALLOW_CACHE_BYPASS=true ./mvnw spring-boot:run
```

```bash
./scripts/cache-benchmark.sh
```

| 压测场景 | 成功 / 失败 | 总耗时 | 吞吐 QPS | 平均耗时 | P50 | P95 | P99 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| **场景 A：命中 Redis 详情缓存** | `1000 / 0` | `0.122 s` | **8200.97 req/s** | **2.34 ms** | `2.01 ms` | **4.95 ms** | `6.42 ms` |
| **场景 B：绕过缓存直查 MySQL**（`X-Benchmark-Bypass-Cache: true`） | `1000 / 0` | `0.230 s` | **4357.15 req/s** | **4.46 ms** | `2.55 ms` | **7.75 ms** | `53.97 ms` |

- 命中 Redis 缓存后，吞吐 **QPS 提升 1.88x**，平均耗时下降 **47.6%**，P95 耗时下降 **36.1%**，P99 尾延迟由 `53.97 ms` 降至 `6.42 ms`。

## 本地免 Docker 一键启动

### 环境要求

- JDK 21+（本地验证使用 Temurin 25）
- Node.js 20+ 与 npm
- 本地 MySQL 8.4（端口 `3308`）与 Redis（端口 `6380`），可通过系统 `PATH` 或环境变量 `MYSQL_HOME` / `REDIS_HOME` 指定，`scripts/services.sh` 会将数据、PID 与日志隔离在 `.runtime/`
- 运行冒烟与压测脚本另需 `curl`、`jq`、`python3`

### 1. 启动本地 MySQL（3308）与 Redis（6380）

```bash
chmod +x scripts/*.sh
./scripts/services.sh start
./scripts/services.sh status
```

### 2. 启动后端（8081）

```bash
cd backend
./mvnw spring-boot:run
```

首次空库启动会自动执行 Flyway 建表并写入演示数据（16 篇已发布笔记 + 2 篇草稿 + 1 篇已下架笔记、16 张实景探店配图、6 个频道、评论、赞藏与关注关系）。

### 3. 启动前端（5174）

```bash
cd frontend
npm install
npm run dev
```

- 社区前台：`http://127.0.0.1:5174`
- 后端健康检查：`http://127.0.0.1:8081/actuator/health`
- Swagger API 文档：`http://127.0.0.1:8081/swagger-ui.html`

### 4. 演示账号

| 角色 | 用户名 | 密码 | 备注 |
| --- | --- | --- | --- |
| 管理员 | `admin` | `admin123` | 登录可进入 `/admin` 管理后台 |
| 创作者 | `linxi` | `city1234` | 拥有草稿、公开笔记、赞藏与关注关系 |
| 创作者 | `chengmo` | `city1234` | 城市沿江骑行与摄影笔记创作者 |
| 创作者 | `susu` | `city1234` | 复古黑胶与展陈创作者（含 1 篇已下架示例） |
| 创作者 | `azhe` | `city1234` | 深夜拉面与街角食味创作者 |
| 创作者 | `yoyo` | `city1234` | 城市公园与烘焙探店创作者 |

## 项目结构

```text
backend/                 Spring Boot API、Flyway 迁移、MyBatis-Plus Mapper、DemoDataInitializer 与集成测试
frontend/                Vue 3 双界面 SPA（社区前台 + .admin-shell 管理后台）
scripts/                 免 Docker 中间件启停（services.sh）、冒烟验证（smoke-test.sh）与缓存压测（cache-benchmark.sh）
docs/adr/                架构决策记录（0001 ~ 0005）
docs/design/             数据库设计与 REST API 契约
docs/images/             浏览器走查截图
GLOSSARY.md              领域术语表
```

## 设计文档与 ADR

- [领域术语表](GLOSSARY.md)
- [数据库设计](docs/design/database.md)
- [REST API 契约](docs/design/api.md)
- [ADR-0001：点赞与收藏以 MySQL 唯一索引为真相源](docs/adr/0001-mysql-source-of-truth-for-interactions.md)
- [ADR-0002：笔记详情采用 Cache-Aside 与空值缓存/互斥锁三防](docs/adr/0002-cache-aside-with-null-cache-and-mutex.md)
- [ADR-0003：关注流采用 Redis ZSet 写扩散收件箱并由 MySQL 回源兜底](docs/adr/0003-fan-out-on-write-following-feed.md)
- [ADR-0004：近 7 天实时热榜采用互动加权时间衰减与定时重算](docs/adr/0004-time-decayed-hot-ranking-in-redis.md)
- [ADR-0005：关键词搜索仅使用 MySQL 而不引入 Elasticsearch](docs/adr/0005-mysql-search-without-elasticsearch.md)

## 已知边界

- 关注流写扩散与点赞事务均针对中小规模社区设计；若单创作者达到十万级以上粉丝或单帖出现万级并发写赞，需要演进为异步推拉结合与 Redis 写缓冲聚合落库。
- 关键词搜索基于 MySQL 条件过滤实现，暂未引入全文分词引擎（如 Elasticsearch），复杂同义词召回与海量文本相关性排序有限。
- 图片上传落盘在本地 `.runtime/uploads/` 目录并通过静态资源映射提供访问，未接入对象存储（OSS/S3）与 CDN。
- 本地演示密钥与默认账号密码仅用于开发与本地演示，部署至公网环境前须通过环境变量替换 `JWT_SECRET`、`DB_PASSWORD`，并保持 `ALLOW_CACHE_BYPASS=false`（默认已关闭）。
