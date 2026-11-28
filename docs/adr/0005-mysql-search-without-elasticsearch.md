---
status: accepted
---
# 关键词搜索仅使用 MySQL 而不引入 Elasticsearch

发现流的关键词筛选（匹配笔记标题、正文、地点与标签）直接由 MySQL 承担，不引入 Elasticsearch。本项目定位于夯实 Java、Spring Boot、MySQL 与 Redis 基础技术栈的轻量全栈社区，同系列另一项目已覆盖 Elasticsearch 检索链路，此处避免重复引入重型中间件与双写同步复杂度。

## Considered Options

- **接入 Elasticsearch**：中文分词与相关性打分更强，但增加至少 1 GB 常驻内存、索引同步与运维成本，偏离本项目“轻量基础栈”定位。

## Consequences

- MySQL 在千万级全文模糊检索与复杂分词相关性上存在上限；当前规模下通过频道/标签联合索引过滤与游标分页保证查询响应速度。
