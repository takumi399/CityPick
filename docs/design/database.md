# CityPick 城觅 数据库设计文档

> 本文档对齐 [GLOSSARY.md](../../GLOSSARY.md) 与 [ADR 0001~0005](../adr/0001-mysql-source-of-truth-for-interactions.md)，作为 Flyway `V1__init_schema.sql` 与 MyBatis-Plus 持久层的权威数据模型规范。

## 1. 存储选型与设计原则

- **引擎与字符集**：MySQL 8.4（InnoDB），统一使用 `utf8mb4` / `utf8mb4_unicode_ci`，时间字段采用 `DATETIME(3)` 存储毫秒级精度（用于游标排序与热榜时间衰减计算）。
- **逻辑命名与主键**：11 张表（10 张核心业务表 + 1 张运营审计表 `audit_logs`）均使用单列自增 `BIGINT` 主键 `id`，业务防重依赖联合唯一索引（见 ADR 0001）。
- **外键约束**：关键从属表（如 `note_images`、`note_tags`、`note_likes`、`note_bookmarks`、`comments`、`user_follows`）通过 `ON DELETE CASCADE` 与主表保持引用完整性，应用层结合软删与事务管理状态流转。
- **MySQL 与 Redis 职责边界**：
  - MySQL 为用户、笔记、频道、标签、点赞、收藏、两级评论、关注关系与审计日志的唯一真相源（SoT）。
  - Redis 承担笔记详情 Cache-Aside 缓存、关注流 ZSet 写扩散收件箱、近 7 天实时热榜 ZSet、共同关注 Set `SINTER`、有效浏览 5 分钟去重、JWT 黑名单与禁用状态实时校验、接口限流与防重提交锁。

---

## 2. E-R 关系概览

```mermaid
erDiagram
    users ||--o{ notes : "author_id"
    channels ||--o{ notes : "channel_id"
    notes ||--o{ note_images : "note_id"
    notes ||--o{ note_tags : "note_id"
    tags ||--o{ note_tags : "tag_id"
    notes ||--o{ note_likes : "note_id"
    users ||--o{ note_likes : "user_id"
    notes ||--o{ note_bookmarks : "note_id"
    users ||--o{ note_bookmarks : "user_id"
    notes ||--o{ comments : "note_id"
    users ||--o{ comments : "user_id"
    users ||--o{ user_follows : "follower_id / followee_id"
    users ||--o{ audit_logs : "operator_id"
```

---

## 3. 表结构详述

### 3.1 `users`（成员与管理员）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 成员 ID |
| `username` | `VARCHAR(64)` | NOT NULL, UNIQUE | 登录用户名（唯一） |
| `password_hash` | `VARCHAR(255)` | NOT NULL | BCrypt 密码哈希 |
| `nickname` | `VARCHAR(64)` | NOT NULL | 展示昵称 |
| `avatar_url` | `VARCHAR(512)` | NULL | 头像路径 |
| `bio` | `VARCHAR(255)` | NULL | 个人简介 |
| `role` | `VARCHAR(16)` | NOT NULL, DEFAULT `'MEMBER'` | 角色：`MEMBER` / `ADMIN` |
| `status` | `VARCHAR(16)` | NOT NULL, DEFAULT `'ACTIVE'` | 状态：`ACTIVE` / `DISABLED` |
| `created_at` | `DATETIME(3)` | NOT NULL | 创建时间 |
| `updated_at` | `DATETIME(3)` | NOT NULL | 更新时间 |

- **索引**：`uk_users_username (username)`；`idx_users_status_created (status, created_at DESC)`。

### 3.2 `channels`（频道）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 频道 ID |
| `name` | `VARCHAR(64)` | NOT NULL | 频道展示名（如“独立咖啡馆”） |
| `code` | `VARCHAR(64)` | NOT NULL, UNIQUE | 频道唯一编码（如 `cafe`） |
| `description` | `VARCHAR(255)` | NULL | 频道描述 |
| `sort_order` | `INT` | NOT NULL, DEFAULT `0` | 展示排序（升序） |
| `enabled` | `TINYINT(1)` | NOT NULL, DEFAULT `1` | 是否启用：`1` 启用 / `0` 停用 |
| `created_at` | `DATETIME(3)` | NOT NULL | 创建时间 |
| `updated_at` | `DATETIME(3)` | NOT NULL | 更新时间 |

- **索引**：`uk_channels_code (code)`；`idx_channels_enabled_sort (enabled, sort_order ASC, id ASC)`。

### 3.3 `notes`（探店笔记）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 笔记 ID |
| `author_id` | `BIGINT` | NOT NULL | 作者 `users.id` |
| `channel_id` | `BIGINT` | NOT NULL | 所属唯一频道 `channels.id` |
| `title` | `VARCHAR(120)` | NOT NULL | 笔记标题 |
| `content` | `TEXT` | NOT NULL | 正文内容 |
| `spot` | `VARCHAR(120)` | NULL | 地点纯文本（如“静安·永康路”） |
| `cover_url` | `VARCHAR(512)` | NOT NULL | 封面图 URL（配图第一张） |
| `status` | `VARCHAR(16)` | NOT NULL, DEFAULT `'DRAFT'` | `DRAFT` / `PUBLISHED` / `HIDDEN` / `DELETED` |
| `takedown_reason` | `VARCHAR(255)` | NULL | 管理员下架时必填的原因（仅管理员与作者可见） |
| `like_count` | `INT` | NOT NULL, DEFAULT `0` | 点赞计数（冗余反范式） |
| `bookmark_count` | `INT` | NOT NULL, DEFAULT `0` | 收藏计数 |
| `comment_count` | `INT` | NOT NULL, DEFAULT `0` | 有效评论与回复总数 |
| `view_count` | `INT` | NOT NULL, DEFAULT `0` | 有效浏览总数 |
| `published_at` | `DATETIME(3)` | NULL | 首次发布时间（草稿为 NULL） |
| `created_at` | `DATETIME(3)` | NOT NULL | 创建时间 |
| `updated_at` | `DATETIME(3)` | NOT NULL | 更新时间 |

- **索引**：
  - `idx_notes_status_pub_id (status, published_at DESC, id DESC)`：支撑发现流全频道游标分页。
  - `idx_notes_status_channel_pub_id (status, channel_id, published_at DESC, id DESC)`：支撑按频道过滤的发现流游标分页。
  - `idx_notes_author_status_upd (author_id, status, updated_at DESC, id DESC)`：支撑个人主页“已发布作品 / 草稿箱”及后台按作者检索。
  - `idx_notes_status_updated (status, updated_at DESC)`：支撑管理员后台按状态筛选列表。

### 3.4 `note_images`（笔记配图）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 配图记录 ID |
| `note_id` | `BIGINT` | NOT NULL | 关联笔记 ID |
| `image_url` | `VARCHAR(512)` | NOT NULL | 图片访问路径（如 `/uploads/...`） |
| `sort_order` | `INT` | NOT NULL, DEFAULT `0` | 顺序（`0` 为封面） |

- **索引**：`idx_note_images_note_sort (note_id, sort_order ASC, id ASC)`。

### 3.5 `tags`（标签）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 标签 ID |
| `name` | `VARCHAR(40)` | NOT NULL, UNIQUE | 标签名称（唯一，如“适合办公”） |
| `use_count` | `INT` | NOT NULL, DEFAULT `0` | 关联引用次数 |

- **索引**：`uk_tags_name (name)`。

### 3.6 `note_tags`（笔记-标签关联）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 关联 ID |
| `note_id` | `BIGINT` | NOT NULL | 笔记 ID |
| `tag_id` | `BIGINT` | NOT NULL | 标签 ID |

- **索引**：`uk_note_tags_note_tag (note_id, tag_id)`；`idx_note_tags_tag_note (tag_id, note_id)`（支撑发现流按标签反向筛笔记）。

### 3.7 `note_likes`（点赞记录）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 点赞 ID |
| `note_id` | `BIGINT` | NOT NULL | 笔记 ID |
| `user_id` | `BIGINT` | NOT NULL | 点赞成员 ID |
| `created_at` | `DATETIME(3)` | NOT NULL | 点赞时间 |

- **索引**：
  - `uk_note_likes_note_user (note_id, user_id)`：MySQL 真相源防重唯一索引，并发点赞仅首次插入成功并递增 `notes.like_count`。
  - `idx_note_likes_user_created (user_id, created_at DESC)`：支撑个人主页“我赞过的”分页查询。

### 3.8 `note_bookmarks`（收藏记录）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 收藏 ID |
| `note_id` | `BIGINT` | NOT NULL | 笔记 ID |
| `user_id` | `BIGINT` | NOT NULL | 收藏成员 ID |
| `created_at` | `DATETIME(3)` | NOT NULL | 收藏时间 |

- **索引**：
  - `uk_note_bookmarks_note_user (note_id, user_id)`：防重唯一索引，保证幂等收藏与准确计数。
  - `idx_note_bookmarks_user_created (user_id, created_at DESC)`：支撑个人主页“我的收藏”分页查询（仅本人可见）。

### 3.9 `comments`（评论与二级回复）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 评论 ID |
| `note_id` | `BIGINT` | NOT NULL | 所属笔记 ID |
| `user_id` | `BIGINT` | NOT NULL | 发表成员 ID |
| `root_id` | `BIGINT` | NULL | 所属一级评论 ID；为 `NULL` 表示自身为一级评论 |
| `reply_to_user_id` | `BIGINT` | NULL | 被回复成员 ID（二级回复可空） |
| `content` | `VARCHAR(1000)` | NOT NULL | 评论正文 |
| `status` | `VARCHAR(16)` | NOT NULL, DEFAULT `'ACTIVE'` | `ACTIVE` / `DELETED` |
| `created_at` | `DATETIME(3)` | NOT NULL | 发表时间 |

- **索引**：
  - `idx_comments_note_root_created (note_id, status, root_id, created_at ASC, id ASC)`：按笔记拉取有效一级评论及二级回复。
  - `idx_comments_root_id (root_id)`：删除一级评论时级联软删所属二级回复并重算 `comment_count`。

### 3.10 `user_follows`（关注关系）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 关注记录 ID |
| `follower_id` | `BIGINT` | NOT NULL | 关注发起者（粉丝） |
| `followee_id` | `BIGINT` | NOT NULL | 被关注创作者 |
| `created_at` | `DATETIME(3)` | NOT NULL | 关注时间 |

- **索引**：
  - `uk_user_follows_pair (follower_id, followee_id)`：防止重复关注，同步维护个人关注集并同步写入 Redis Set（支撑 `SINTER` 共同关注）。
  - `idx_user_follows_followee (followee_id, follower_id)`：反查粉丝列表与写扩散推送目标粉丝集合。

### 3.11 `audit_logs`（管理端审计日志）

| 字段 | 类型 | 约束 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGINT` | PK, AUTO_INCREMENT | 日志 ID |
| `operator_id` | `BIGINT` | NOT NULL | 操作管理员 `users.id` |
| `action` | `VARCHAR(64)` | NOT NULL | 动作标识（如 `NOTE_TAKEDOWN` / `NOTE_RESTORE` / `CHANNEL_SAVE` / `USER_STATUS`） |
| `target_type` | `VARCHAR(32)` | NOT NULL | 目标类型（`NOTE` / `CHANNEL` / `USER`） |
| `target_id` | `BIGINT` | NOT NULL | 目标记录 ID |
| `detail` | `VARCHAR(1000)` | NULL | 结构化摘要或原因文本 |
| `created_at` | `DATETIME(3)` | NOT NULL | 操作时间 |

- **索引**：`idx_audit_logs_created (created_at DESC, id DESC)`；`idx_audit_logs_operator (operator_id, created_at DESC)`。

---

## 4. 关键查询与游标分页设计

### 4.1 发现流游标分页（无深分页退化、无重无漏）

传统 `OFFSET` 分页在瀑布流加载时若新笔记发布会导致页间重复或遗漏。发现流统一采用 `(published_at, id)` 复合游标：

- **游标格式**：`{publishedAtEpochMs}_{id}`（例如 `1764300000000_42`）。
- **排序规则**：`ORDER BY n.published_at DESC, n.id DESC`。
- **下一页过滤条件**（手写 MyBatis XML）：

```sql
AND (
  n.published_at < #{cursorPublishedAt}
  OR (n.published_at = #{cursorPublishedAt} AND n.id < #{cursorId})
)
```

- **拉取策略**：查询 `LIMIT #{limit + 1}`；若返回 `limit + 1` 条，则截断为前 `limit` 条，设 `hasMore = true` 并以最后一条记录生成 `nextCursor`，否则 `hasMore = false, nextCursor = null`。
- **筛选扩展**（参见 ADR 0005）：
  - `channelId` 命中 `idx_notes_status_channel_pub_id`；
  - `tag` 通过 `EXISTS (SELECT 1 FROM note_tags nt JOIN tags t ON t.id = nt.tag_id WHERE nt.note_id = n.id AND t.name = #{tag})` 过滤；
  - `keyword` 使用 `LIKE CONCAT('%', #{keyword}, '%')` 匹配 `n.title`、`n.content`、`n.spot` 或关联标签名，并基于游标窗口在毫秒级内返回结果。

### 4.2 关注流写扩散收件箱（Redis ZSet + MySQL 回源）

- **Key 设计**：`cp:feed:inbox:{userId}`，Score 为 `published_at` 毫秒时间戳，Member 为 `noteId`。
- **写入与裁剪**：创作者首次将笔记置为 `PUBLISHED` 时，查询其粉丝列表并向每个粉丝的 `cp:feed:inbox:{followerId}` `ZADD`，随后执行 `ZREMRANGEBYRANK key 0 -201` 仅保留最新 200 条。
- **游标读取**：以 `cursor`（`{publishedAtEpochMs}_{id}`）解析出最大时间戳上界执行 `ZREVRANGEBYSCORE`，批量回查笔记卡片与关注关系并过滤掉非 `PUBLISHED` 或已取关作者的笔记；若收件箱 Key 不存在则回源 MySQL 重建。

### 4.3 唯一索引防重与计数一致性（ADR 0001）

- 点赞 / 收藏写操作在同一个 `@Transactional` 事务中先执行 `INSERT IGNORE`（或捕获 `DuplicateKeyException`）：仅当影响行数为 `1` 时执行 `UPDATE notes SET like_count = like_count + 1 WHERE id = ?`；取消操作同理，仅当 `DELETE` 影响行数为 `1` 时执行 `GREATEST(like_count - 1, 0)` 扣减。
- 事务提交后删除笔记详情缓存 `cp:note:detail:{noteId}` 并重算实时热榜 `cp:hot:notes:7d` 分值，保证个人赞藏列表与数字计数零偏差。

---

## 5. Redis Key 命名总览

| Key 模式 | 类型 | TTL | 用途 |
| --- | --- | --- | --- |
| `cp:auth:blacklist:{jti}` | String | JWT 剩余有效期 | 主动登出后的令牌吊销黑名单 |
| `cp:auth:disabled:{userId}` | String | 7 天（或与令牌周期一致） | 管理员禁用成员后实时失效现存 JWT |
| `cp:note:detail:{noteId}` | String (JSON) | 30 分钟 + 0~5 分钟随机抖动 | 笔记详情 Cache-Aside 缓存 |
| `cp:note:detail:null:{noteId}` | String (`"1"`) | 60 秒 | 不存在或不可见笔记的空值缓存防穿透 |
| `cp:lock:note:detail:{noteId}` | String (UUID) | 5 秒 (`SET NX EX`) | 详情回源重建互斥锁防击穿 |
| `cp:note:view:dedup:{noteId}:{viewerKey}` | String (`"1"`) | 5 分钟 | 有效浏览去重（`user:{id}` 或 `ip:{addr}`） |
| `cp:feed:inbox:{userId}` | ZSet | 7 天滑动刷新 | 关注流写扩散收件箱（最多 200 条） |
| `cp:hot:notes:7d` | ZSet | 无（定时任务清理超期） | 近 7 天实时热榜，Score 为 `hotScore` |
| `cp:user:following:{userId}` | Set | 30 分钟（缺失回源 MySQL） | 成员关注集合，用于 `SINTER` 算共同关注 |
| `cp:ratelimit:{scope}:{key}` | ZSet | 窗口时长 | `@RateLimit` 滑动窗口限流 |
| `cp:resubmit:{userId}:{opKey}` | String (`"1"`) | 3~5 秒 | `@PreventResubmit` 防重提交锁 |
