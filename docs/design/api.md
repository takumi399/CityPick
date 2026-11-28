# CityPick 城觅 REST API 契约文档

> 本文档定义 CityPick-城觅 前后端分离接口契约，所有路径以 `/api` 为前缀，术语严格对齐 [GLOSSARY.md](../../GLOSSARY.md)。

## 1. 全局约定

### 1.1 统一响应包装

所有接口返回 JSON 均遵循以下包装结构：

```json
{
  "code": 0,
  "message": "ok",
  "data": {}
}
```

- 成功：`code = 0`，`message = "ok"`，`data` 为业务载荷（无返回值操作可为 `null` 或状态对象）。
- 失败：`code != 0`，`message` 为面向前端展示的清晰中文提示，`data` 为 `null` 或字段校验错误映射。

### 1.2 HTTP 状态码与业务异常映射

| HTTP 状态码 | 适用场景 |
| --- | --- |
| `200 OK` | 查询、创建/更新/交互等常规成功响应 |
| `400 Bad Request` | 参数校验失败（`@Valid`）、非法状态流转（如自关注、三级评论嵌套）、上传文件格式或大小不合法 |
| `401 Unauthorized` | 未携带 Token、Token 过期/签名无效、已登出黑名单（`jti`）或账号已被禁用 |
| `403 Forbidden` | 权限不足（非管理员访问 `/api/admin/**`、非作者查看草稿/他人私密收藏/修改或删除他人笔记与评论、作者尝试将 `HIDDEN` 笔记重新发布） |
| `404 Not Found` | 笔记、评论、频道或成员不存在；普通成员访问已删除或已下架笔记 |
| `409 Conflict` | 用户名或频道编码重复等唯一键冲突 |
| `429 Too Many Requests` | 触发 `@RateLimit` 限流或 `@PreventResubmit` 短时防重提交 |

### 1.3 认证与请求头

- **认证头**：`Authorization: Bearer <jwt>`
- **压测旁路头（仅测试/基准开关开启时生效）**：`X-Benchmark-Bypass-Cache: true`，当后端配置 `citypick.benchmark.allow-cache-bypass: true` 时，`GET /api/notes/{id}` 跳过 Redis 详情缓存直接查询 MySQL，用于缓存对比压测。

---

## 2. 公共数据模型

### 2.1 `UserSummary`

```json
{
  "id": 2,
  "username": "linxi",
  "nickname": "林溪",
  "avatarUrl": "/uploads/seed/avatar-linxi.png",
  "bio": "城市漫步者，偏爱老弄堂咖啡馆与独立书店",
  "role": "MEMBER",
  "status": "ACTIVE"
}
```

### 2.2 `NoteCard`（列表卡片）

```json
{
  "id": 101,
  "title": "永康路转角的阳光手冲，安静到能听见黑胶转动",
  "spot": "静安·永康路",
  "coverUrl": "/uploads/seed/note-01.jpg",
  "channel": { "id": 1, "name": "独立咖啡馆", "code": "cafe" },
  "tags": ["适合办公", "日光窗边"],
  "author": { "id": 2, "username": "linxi", "nickname": "林溪", "avatarUrl": null },
  "status": "PUBLISHED",
  "likeCount": 42,
  "bookmarkCount": 28,
  "commentCount": 9,
  "viewCount": 310,
  "liked": false,
  "bookmarked": false,
  "publishedAt": "2026-11-25T10:30:00"
}
```

---

## 3. 认证与成员会话（`/api/auth`）

### 3.1 `POST /api/auth/register` — 注册成员
- **权限**：公开
- **请求体**：`{ "username": "string(3..32)", "password": "string(6..64)", "nickname": "string(1..32)" }`
- **响应 `data`**：`{ "token": "<jwt>", "user": UserSummary }`
- **说明**：用户名重复返回 `409`；默认角色 `MEMBER`、状态 `ACTIVE`。

### 3.2 `POST /api/auth/login` — 登录
- **权限**：公开（受 `@RateLimit` 保护）
- **请求体**：`{ "username": "string", "password": "string" }`
- **响应 `data`**：`{ "token": "<jwt>", "user": UserSummary }`
- **说明**：已禁用（`DISABLED`）成员拒绝登录并返回 `401`/`403`。

### 3.3 `POST /api/auth/logout` — 登出
- **权限**：需登录
- **响应 `data`**：`null`
- **说明**：解析当前 JWT 的 `jti` 与剩余过期时间，写入 Redis 黑名单 `cp:auth:blacklist:{jti}`。

### 3.4 `GET /api/auth/me` — 当前登录成员信息
- **权限**：需登录
- **响应 `data`**：`UserSummary`

---

## 4. 频道与标签元信息

### 4.1 `GET /api/channels` — 获取启用频道列表
- **权限**：公开
- **响应 `data`**：`[{ "id": 1, "name": "独立咖啡馆", "code": "cafe", "description": "...", "sortOrder": 1, "enabled": true }]`

### 4.2 `GET /api/tags/hot` — 获取热门标签
- **权限**：公开
- **Query**：`limit`（默认 `15`，最大 `50`）
- **响应 `data`**：`[{ "id": 1, "name": "适合办公", "useCount": 12 }]`

---

## 5. 发现流、关注流与热榜

### 5.1 `GET /api/notes/discover` — 发现流
- **权限**：公开（若已登录则填充每张卡片的 `liked`、`bookmarked` 状态）
- **Query**：
  - `channelId`（可选 `Long`）
  - `tag`（可选 `String`，标签名精确匹配）
  - `keyword`（可选 `String`，匹配标题/正文/地点/标签）
  - `cursor`（可选 `String`，格式 `{publishedAtEpochMs}_{id}`）
  - `limit`（默认 `12`，范围 `1..30`）
- **响应 `data`**：
```json
{
  "items": [ NoteCard ],
  "nextCursor": "1764000000000_88",
  "hasMore": true
}
```

### 5.2 `GET /api/notes/following` — 关注流
- **权限**：需登录
- **Query**：`cursor`（可选）、`limit`（默认 `12`）
- **响应 `data`**：`{ "items": [ NoteCard ], "nextCursor": "...", "hasMore": false }`
- **说明**：优先读取 Redis ZSet `cp:feed:inbox:{userId}`，缺失时回源 MySQL 重建并写入收件箱；自动剔除已取关作者或非 `PUBLISHED` 笔记。

### 5.3 `GET /api/notes/hot` — 近 7 天实时热榜
- **权限**：公开
- **Query**：`limit`（默认 `20`，最大 `50`）
- **响应 `data`**：
```json
{
  "items": [
    {
      "...NoteCard字段...",
      "rank": 1,
      "hotScore": 64.52
    }
  ]
}
```
- **说明**：从 Redis ZSet `cp:hot:notes:7d` 按分值倒序读取，结合 ADR 0004 公式计算热度分。

---

## 6. 图片上传与笔记 CRUD

### 6.1 `POST /api/uploads/images` — 上传笔记配图
- **权限**：需登录
- **请求体**：`multipart/form-data`，字段 `file`
- **校验规则**：校验文件扩展名与真实文件头魔数（JPEG `FF D8 FF`、PNG `89 50 4E 47`、WEBP `RIFF....WEBP`），大小 `<= 5MB`。
- **响应 `data`**：`{ "url": "/uploads/202611/xxxx.jpg" }`

### 6.2 `POST /api/notes` — 创建笔记（草稿或立即发布）
- **权限**：需登录（受 `@PreventResubmit` 保护）
- **请求体**：
```json
{
  "title": "string(1..120)",
  "content": "string(1..10000)",
  "channelId": 1,
  "spot": "静安·永康路",
  "tags": ["适合办公", "日光窗边"],
  "imageUrls": ["/uploads/a.jpg", "/uploads/b.jpg"],
  "publish": true
}
```
- **约束**：`imageUrls` 须为 `1~6` 张，第一张自动设为 `coverUrl`；`publish=true` 时状态设为 `PUBLISHED`、记录 `publishedAt`、写扩散粉丝收件箱并加入热榜；`publish=false` 时状态为 `DRAFT`。
- **响应 `data`**：`NoteDetail`（同 `GET /api/notes/{id}`）。

### 6.3 `PUT /api/notes/{id}` — 编辑笔记
- **权限**：仅作者本人
- **请求体**：同 `POST /api/notes`
- **状态规则**：
  - `DRAFT` 可保存为 `DRAFT` 或转为 `PUBLISHED`（首次发布触发写扩散与热榜写入）；
  - `PUBLISHED` 可更新内容并保持 `PUBLISHED`；
  - `HIDDEN`（已下架）**不可**由作者通过 `publish=true` 自行恢复发布，若尝试重新发布返回 `403`；
  - 更新成功后删除 Redis 详情缓存 `cp:note:detail:{id}`。
- **响应 `data`**：`NoteDetail`。

### 6.4 `DELETE /api/notes/{id}` — 删除笔记
- **权限**：仅作者本人（或管理员，软删置为 `DELETED`）
- **响应 `data`**：`null`
- **副作用**：删除详情缓存、从 `cp:hot:notes:7d` 移除并清理相关缓存视图。

### 6.5 `GET /api/notes/{id}` — 笔记详情
- **权限**：
  - `PUBLISHED`：公开可读，走 Redis Cache-Aside + 60s 空值缓存防穿透 + 互斥锁防击穿 + 30min+0~5min 随机 TTL 防雪崩；
  - `DRAFT`：仅作者本人可读（其他人返回 `404` 或 `403`），绕过公开缓存；
  - `HIDDEN`：仅作者本人与 `ADMIN` 可读，绕过公开缓存并在 `takedownReason` 返回下架原因；普通访客/他人返回 `404` 并写短时负缓存；
  - `DELETED`：统一返回 `404`。
- **有效浏览**：公开访问 `PUBLISHED` 笔记时按 `cp:note:view:dedup:{noteId}:{viewerKey}` 进行 5 分钟去重，首次有效浏览异步/事务递增 `view_count` 并更新热榜分值。
- **响应 `data`**：
```json
{
  "id": 101,
  "title": "...",
  "content": "...",
  "spot": "静安·永康路",
  "coverUrl": "/uploads/seed/note-01.jpg",
  "images": ["/uploads/seed/note-01.jpg"],
  "channel": { "id": 1, "name": "独立咖啡馆", "code": "cafe" },
  "tags": ["适合办公"],
  "author": { "id": 2, "username": "linxi", "nickname": "林溪", "avatarUrl": null, "bio": "..." },
  "status": "PUBLISHED",
  "takedownReason": null,
  "likeCount": 42,
  "bookmarkCount": 28,
  "commentCount": 9,
  "viewCount": 310,
  "liked": true,
  "bookmarked": false,
  "authorFollowed": true,
  "hotScore": 64.52,
  "publishedAt": "2026-11-25T10:30:00",
  "createdAt": "2026-11-25T10:25:00",
  "updatedAt": "2026-11-25T10:30:00"
}
```

---

## 7. 互动与两级评论

### 7.1 `POST /api/notes/{id}/like` & `DELETE /api/notes/{id}/like`
- **权限**：需登录（受 `@RateLimit` 保护）
- **说明**：仅允许对 `PUBLISHED` 笔记操作；通过 MySQL 唯一索引防重并在同事务更新 `like_count`，删除详情缓存并刷新热榜（幂等返回最新状态）。
- **响应 `data`**：`{ "liked": true, "likeCount": 43, "hotScore": 65.81 }`

### 7.2 `POST /api/notes/{id}/bookmark` & `DELETE /api/notes/{id}/bookmark`
- **权限**：需登录（受 `@RateLimit` 保护）
- **响应 `data`**：`{ "bookmarked": true, "bookmarkCount": 29, "hotScore": 67.53 }`

### 7.3 `GET /api/notes/{id}/comments` — 分页获取评论（含二级回复）
- **权限**：`PUBLISHED` 笔记公开可读；`HIDDEN`/`DRAFT` 仅作者与管理员可读
- **Query**：`page`（默认 `1`）、`size`（默认 `20`）
- **响应 `data`**：
```json
{
  "total": 9,
  "items": [
    {
      "id": 501,
      "noteId": 101,
      "user": { "id": 3, "username": "chengmo", "nickname": "程默", "avatarUrl": null },
      "rootId": null,
      "replyToUser": null,
      "content": "窗边位置上午十点光线最好",
      "createdAt": "2026-11-25T11:00:00",
      "replies": [
        {
          "id": 502,
          "noteId": 101,
          "user": { "id": 2, "username": "linxi", "nickname": "林溪", "avatarUrl": null },
          "rootId": 501,
          "replyToUser": { "id": 3, "username": "chengmo", "nickname": "程默" },
          "content": "是的，我也是十点左右去的",
          "createdAt": "2026-11-25T11:05:00"
        }
      ]
    }
  ]
}
```

### 7.4 `POST /api/notes/{id}/comments` — 发表评论或回复
- **权限**：需登录（受 `@RateLimit` 与 `@PreventResubmit` 保护）
- **请求体**：`{ "content": "string(1..500)", "rootId": null, "replyToUserId": null }`
- **规则**：若传 `rootId`，校验其必须为同一 `noteId` 下有效（`ACTIVE`）且自身 `root_id IS NULL` 的一级评论，否则返回 `400`（禁止三级嵌套）。同事务递增 `notes.comment_count` 并更新热榜与删详情缓存。
- **响应 `data`**：新建评论/回复对象。

### 7.5 `DELETE /api/comments/{commentId}` — 删除评论/回复
- **权限**：评论本人、所属笔记作者或管理员（其他人 `403`）
- **说明**：若删除的是一级评论（`root_id IS NULL`），同事务将其及全部直属二级回复置为 `DELETED`，按实际有效删除条数重算或扣减 `notes.comment_count`，并删详情缓存与更新热榜。
- **响应 `data`**：`null`

---

## 8. 成员主页与关注（`/api/users`）

### 8.1 `GET /api/users/{id}` — 成员主页信息
- **权限**：公开（已登录时补充关注关系与共同关注）
- **响应 `data`**：
```json
{
  "user": UserSummary,
  "publishedNoteCount": 4,
  "followingCount": 3,
  "followerCount": 12,
  "receivedLikeCount": 156,
  "followedByMe": true,
  "mutualFollowingCount": 2,
  "mutualFollowingPreview": [ UserSummary ]
}
```
- **说明**：查看他人主页且已登录时，使用 Redis Set `SINTER cp:user:following:{me} cp:user:following:{target}` 计算共同关注数量与前若干名预览（Set 缺失时回源 `user_follows` 重建）。

### 8.2 `GET /api/users/{id}/notes` — 主页作品/草稿/收藏/点赞列表
- **Query**：`tab=published|drafts|bookmarks|likes`（默认 `published`），`page`（默认 `1`），`size`（默认 `12`）
- **权限**：
  - `published` / `likes`：公开可见（仅展示 `PUBLISHED` 状态笔记）；
  - `drafts` / `bookmarks`：仅本人 `200`，未登录返回 `401`，非本人返回 `403`。
- **响应 `data`**：`{ "items": [ NoteCard ], "total": 10, "page": 1, "size": 12 }`

### 8.3 `POST /api/users/{id}/follow` & `DELETE /api/users/{id}/follow` — 关注 / 取消关注
- **权限**：需登录
- **规则**：禁止关注自己（`id == currentUserId` 返回 `400`）；操作后同步更新 MySQL `user_follows` 与 Redis `cp:user:following:{currentUserId}`；取关时过滤关注流读结果或清理收件箱。
- **响应 `data`**：`{ "followed": true, "followerCount": 13 }`

### 8.4 `GET /api/users/{id}/following` / `followers` / `mutual-following`
- **Query**：`page`（默认 `1`）、`size`（默认 `20`）
- **权限**：`following` 与 `followers` 公开；`mutual-following` 需登录（返回当前登录成员与目标成员共同关注列表）。
- **响应 `data`**：`{ "items": [ { ...UserSummary, "followedByMe": true } ], "total": 5 }`

---

## 9. 管理端接口（`/api/admin/**`，统一要求 `ROLE_ADMIN`）

| 方法与路径 | 说明 | 关键参数 / 载荷 | 审计注解 |
| --- | --- | --- | --- |
| `GET /api/admin/overview` | 运营概览 | 返回 `{ kpis, dailyTrend, channelShare, hotTop5 }` | — |
| `GET /api/admin/notes` | 笔记治理列表 | `status`, `channelId`, `keyword`, `page`, `size` -> `{ items, total }` | — |
| `POST /api/admin/notes/{id}/takedown` | 下架笔记 | Body: `{ "reason": "必填下架原因" }`；清详情缓存/热榜/收件箱 | `@AuditLog` |
| `POST /api/admin/notes/{id}/restore` | 恢复已下架笔记 | 置为 `PUBLISHED`，清空 `takedownReason` 并回填热榜 | `@AuditLog` |
| `GET /api/admin/channels` | 全部频道（含停用） | 返回全量频道按 `sortOrder` 排序 | — |
| `POST /api/admin/channels` | 新增频道 | Body: `{ "name", "code", "description", "sortOrder", "enabled" }` | `@AuditLog` |
| `PUT /api/admin/channels/{id}` | 编辑/启停频道 | Body: 同上 | `@AuditLog` |
| `GET /api/admin/users` | 成员管理列表 | `keyword`, `page`, `size` -> `{ items, total }` | — |
| `PUT /api/admin/users/{id}/status` | 启用/禁用成员 | Body: `{ "status": "ACTIVE" | "DISABLED" }`；写 Redis 禁用态实时失效 JWT | `@AuditLog` |
| `GET /api/admin/audit-logs` | 审计日志分页列表 | `page`, `size` -> `{ items: [{ id, operator, action, targetType, targetId, detail, createdAt }], total }` | — |

### `GET /api/admin/overview` 响应示例

```json
{
  "kpis": {
    "totalUsers": 6,
    "publishedNotes": 16,
    "hiddenNotes": 1,
    "totalInteractions": 218
  },
  "dailyTrend": [
    { "date": "2026-11-23", "publishedCount": 2, "interactionCount": 28 }
  ],
  "channelShare": [
    { "channelId": 1, "channelName": "独立咖啡馆", "noteCount": 4 }
  ],
  "hotTop5": [
    { "noteId": 101, "title": "...", "hotScore": 64.52, "likeCount": 42 }
  ]
}
```
