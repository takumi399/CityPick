#!/usr/bin/env bash
# CityPick-城觅 端到端接口冒烟验证脚本
# 用法：./scripts/smoke-test.sh [BASE_URL]
set -euo pipefail

BASE_URL="${1:-${BASE_URL:-http://127.0.0.1:8081}}"
PASS=0
CREATED_NOTE_ID=""
ADMIN_TOKEN=""

need_cmd() {
  command -v "$1" >/dev/null 2>&1 || {
    echo "缺少依赖命令: $1" >&2
    exit 1
  }
}

need_cmd curl
need_cmd jq

check_eq() {
  local name="$1" actual="$2" expected="$3"
  if [[ "$actual" != "$expected" ]]; then
    echo "[FAIL] $name: expected '$expected', got '$actual'" >&2
    exit 1
  fi
  PASS=$((PASS + 1))
  echo "[PASS] $name"
}

check_non_empty() {
  local name="$1" actual="$2"
  if [[ -z "$actual" || "$actual" == "null" ]]; then
    echo "[FAIL] $name: expected non-empty value, got '$actual'" >&2
    exit 1
  fi
  PASS=$((PASS + 1))
  echo "[PASS] $name ($actual)"
}

# 发起 HTTP 请求，分别把状态码和响应体写入全局变量 LAST_CODE / LAST_BODY
LAST_CODE=""
LAST_BODY=""
req() {
  local method="$1" path="$2" token="${3:-}" body="${4:-}"
  local tmp
  tmp="$(mktemp)"
  local -a args=(-sS -o "$tmp" -w "%{http_code}" -X "$method" "${BASE_URL}${path}")
  if [[ -n "$token" ]]; then
    args+=(-H "Authorization: Bearer ${token}")
  fi
  if [[ -n "$body" ]]; then
    args+=(-H "Content-Type: application/json" -d "$body")
  fi
  LAST_CODE="$(curl "${args[@]}")"
  LAST_BODY="$(cat "$tmp")"
  rm -f "$tmp"
}

cleanup() {
  if [[ -n "$CREATED_NOTE_ID" && -n "$ADMIN_TOKEN" ]]; then
    curl -sS -o /dev/null -X DELETE "${BASE_URL}/api/notes/${CREATED_NOTE_ID}" \
      -H "Authorization: Bearer ${ADMIN_TOKEN}" || true
  fi
}
trap cleanup EXIT

echo "=== CityPick-城觅 端到端接口冒烟测试 ($BASE_URL) ==="

# 1. 健康检查与匿名访问
req GET "/actuator/health"
check_eq "健康检查 HTTP 200" "$LAST_CODE" "200"
check_eq "健康检查 status=UP" "$(echo "$LAST_BODY" | jq -r '.status')" "UP"

req GET "/api/notes/discover?limit=12"
check_eq "匿名访问发现流 HTTP 200" "$LAST_CODE" "200"
DISCOVER_COUNT="$(echo "$LAST_BODY" | jq '.data.items | length')"
[[ "$DISCOVER_COUNT" -ge 1 ]] || { echo "[FAIL] 发现流应至少有 1 篇种子笔记" >&2; exit 1; }
PASS=$((PASS + 1))
echo "[PASS] 匿名发现流返回 ${DISCOVER_COUNT} 篇笔记"
SEED_NOTE_ID="$(echo "$LAST_BODY" | jq -r '.data.items[0].id')"
SEED_AUTHOR_ID="$(echo "$LAST_BODY" | jq -r '.data.items[0].author.id')"

req GET "/api/notes/hot?limit=10"
check_eq "匿名访问实时热榜 HTTP 200" "$LAST_CODE" "200"
HOT_COUNT="$(echo "$LAST_BODY" | jq '.data.items | length')"
[[ "$HOT_COUNT" -ge 1 ]] || { echo "[FAIL] 实时热榜不能为空" >&2; exit 1; }
PASS=$((PASS + 1))
echo "[PASS] 实时热榜返回 ${HOT_COUNT} 条榜单记录"

req GET "/api/notes/${SEED_NOTE_ID}"
check_eq "匿名访问笔记详情 HTTP 200" "$LAST_CODE" "200"
check_eq "笔记详情 code=0" "$(echo "$LAST_BODY" | jq -r '.code')" "0"

req GET "/api/users/${SEED_AUTHOR_ID}"
check_eq "匿名访问创作者主页 HTTP 200" "$LAST_CODE" "200"
check_non_empty "创作者昵称非空" "$(echo "$LAST_BODY" | jq -r '.data.user.nickname')"

req GET "/api/notes/following"
check_eq "未登录访问关注流返回 401" "$LAST_CODE" "401"

# 2. 登录与当前身份校验
req POST "/api/auth/login" "" '{"username":"linxi","password":"city1234"}'
check_eq "linxi 登录 HTTP 200" "$LAST_CODE" "200"
LINXI_TOKEN="$(echo "$LAST_BODY" | jq -r '.data.token')"
LINXI_ID="$(echo "$LAST_BODY" | jq -r '.data.user.id')"
check_non_empty "linxi 获取 JWT" "$LINXI_TOKEN"

req GET "/api/auth/me" "$LINXI_TOKEN"
check_eq "获取 /api/auth/me HTTP 200" "$LAST_CODE" "200"
check_eq "/api/auth/me username=linxi" "$(echo "$LAST_BODY" | jq -r '.data.username')" "linxi"

# 另登录 yoyo 与 chengmo 仅用于获取用户 ID 及权限对比
req POST "/api/auth/login" "" '{"username":"yoyo","password":"city1234"}'
check_eq "yoyo 登录 HTTP 200" "$LAST_CODE" "200"
YOYO_TOKEN="$(echo "$LAST_BODY" | jq -r '.data.token')"
YOYO_ID="$(echo "$LAST_BODY" | jq -r '.data.user.id')"

req POST "/api/auth/login" "" '{"username":"chengmo","password":"city1234"}'
check_eq "chengmo 登录 HTTP 200" "$LAST_CODE" "200"
CHENGMO_ID="$(echo "$LAST_BODY" | jq -r '.data.user.id')"

# 3. 草稿创建 -> 草稿列表校验 -> 发布为公开笔记
CREATE_DRAFT_PAYLOAD='{"title":"冒烟测试草稿笔记-街角手冲","content":"冒烟自动化验证：先存为草稿再发布，最后自动清理。","channelId":1,"spot":"静安·测试路","tags":["冒烟验证","手冲咖啡"],"imageUrls":["/uploads/seed/note-01.jpg"],"publish":false}'
req POST "/api/notes" "$LINXI_TOKEN" "$CREATE_DRAFT_PAYLOAD"
check_eq "创建草稿笔记 HTTP 200" "$LAST_CODE" "200"
CREATED_NOTE_ID="$(echo "$LAST_BODY" | jq -r '.data.id')"
check_eq "草稿初始状态为 DRAFT" "$(echo "$LAST_BODY" | jq -r '.data.status')" "DRAFT"

req GET "/api/users/${LINXI_ID}/notes?tab=drafts&page=1&size=20" "$LINXI_TOKEN"
check_eq "查询个人草稿列表 HTTP 200" "$LAST_CODE" "200"
DRAFT_FOUND="$(echo "$LAST_BODY" | jq --argjson nid "$CREATED_NOTE_ID" '[.data.items[].id] | index($nid) != null')"
check_eq "个人草稿列表包含新草稿" "$DRAFT_FOUND" "true"

PUBLISH_PAYLOAD='{"title":"冒烟测试公开笔记-街角手冲","content":"冒烟自动化验证：已发布状态，检验互动、评论与治理闭环。","channelId":1,"spot":"静安·测试路","tags":["冒烟验证","手冲咖啡"],"imageUrls":["/uploads/seed/note-01.jpg"],"publish":true}'
req PUT "/api/notes/${CREATED_NOTE_ID}" "$LINXI_TOKEN" "$PUBLISH_PAYLOAD"
check_eq "发布草稿为公开笔记 HTTP 200" "$LAST_CODE" "200"
check_eq "发布后状态为 PUBLISHED" "$(echo "$LAST_BODY" | jq -r '.data.status')" "PUBLISHED"

# 4. 点赞与取消点赞、收藏与取消收藏幂等计数检查
req POST "/api/notes/${CREATED_NOTE_ID}/like" "$LINXI_TOKEN"
check_eq "首次点赞 HTTP 200" "$LAST_CODE" "200"
check_eq "首次点赞 likeCount=1" "$(echo "$LAST_BODY" | jq -r '.data.likeCount')" "1"

req POST "/api/notes/${CREATED_NOTE_ID}/like" "$LINXI_TOKEN"
check_eq "重复点赞幂等 HTTP 200" "$LAST_CODE" "200"
check_eq "重复点赞 likeCount 仍为 1" "$(echo "$LAST_BODY" | jq -r '.data.likeCount')" "1"

req DELETE "/api/notes/${CREATED_NOTE_ID}/like" "$LINXI_TOKEN"
check_eq "取消点赞 HTTP 200" "$LAST_CODE" "200"
check_eq "取消点赞 likeCount=0" "$(echo "$LAST_BODY" | jq -r '.data.likeCount')" "0"

req POST "/api/notes/${CREATED_NOTE_ID}/bookmark" "$LINXI_TOKEN"
check_eq "首次收藏 HTTP 200" "$LAST_CODE" "200"
check_eq "首次收藏 bookmarkCount=1" "$(echo "$LAST_BODY" | jq -r '.data.bookmarkCount')" "1"

req POST "/api/notes/${CREATED_NOTE_ID}/bookmark" "$LINXI_TOKEN"
check_eq "重复收藏幂等 HTTP 200" "$LAST_CODE" "200"
check_eq "重复收藏 bookmarkCount 仍为 1" "$(echo "$LAST_BODY" | jq -r '.data.bookmarkCount')" "1"

req DELETE "/api/notes/${CREATED_NOTE_ID}/bookmark" "$LINXI_TOKEN"
check_eq "取消收藏 HTTP 200" "$LAST_CODE" "200"
check_eq "取消收藏 bookmarkCount=0" "$(echo "$LAST_BODY" | jq -r '.data.bookmarkCount')" "0"

# 5. 一级评论 + 二级回复 + 级联删除校验
req POST "/api/notes/${CREATED_NOTE_ID}/comments" "$LINXI_TOKEN" '{"content":"冒烟测试一级评论"}'
check_eq "发表一级评论 HTTP 200" "$LAST_CODE" "200"
ROOT_COMMENT_ID="$(echo "$LAST_BODY" | jq -r '.data.id')"
check_non_empty "一级评论 ID" "$ROOT_COMMENT_ID"

REPLY_PAYLOAD="$(jq -nc --argjson rid "$ROOT_COMMENT_ID" --argjson uid "$LINXI_ID" '{content:"冒烟测试二级回复",rootId:$rid,replyToUserId:$uid}')"
req POST "/api/notes/${CREATED_NOTE_ID}/comments" "$YOYO_TOKEN" "$REPLY_PAYLOAD"
check_eq "发表二级回复 HTTP 200" "$LAST_CODE" "200"
check_eq "二级回复 rootId 匹配" "$(echo "$LAST_BODY" | jq -r '.data.rootId')" "$ROOT_COMMENT_ID"

req GET "/api/notes/${CREATED_NOTE_ID}/comments?page=1&size=20"
check_eq "获取评论树 HTTP 200" "$LAST_CODE" "200"
check_eq "评论树存在 1 条二级回复" "$(echo "$LAST_BODY" | jq -r '.data.items[0].replies | length')" "1"

req DELETE "/api/comments/${ROOT_COMMENT_ID}" "$LINXI_TOKEN"
check_eq "删除一级评论 HTTP 200" "$LAST_CODE" "200"

req GET "/api/notes/${CREATED_NOTE_ID}/comments?page=1&size=20"
check_eq "删除一级评论后评论列表 total=0" "$(echo "$LAST_BODY" | jq -r '.data.total')" "0"

req GET "/api/notes/${CREATED_NOTE_ID}" "$LINXI_TOKEN"
check_eq "连带删除后笔记 commentCount=0" "$(echo "$LAST_BODY" | jq -r '.data.commentCount')" "0"

# 6. 关注/取关、自关注 400、共同关注接口
req POST "/api/users/${LINXI_ID}/follow" "$LINXI_TOKEN"
check_eq "自关注返回 HTTP 400" "$LAST_CODE" "400"

req POST "/api/users/${YOYO_ID}/follow" "$LINXI_TOKEN"
check_eq "关注 yoyo HTTP 200" "$LAST_CODE" "200"
check_eq "关注后 followed=true" "$(echo "$LAST_BODY" | jq -r '.data.followed')" "true"

req GET "/api/users/${CHENGMO_ID}/mutual-following?page=1&size=20" "$LINXI_TOKEN"
check_eq "共同关注接口 HTTP 200" "$LAST_CODE" "200"
MUTUAL_TOTAL="$(echo "$LAST_BODY" | jq -r '.data.total')"
[[ "$MUTUAL_TOTAL" -ge 1 ]] || { echo "[FAIL] linxi 与 chengmo 应至少有 1 位共同关注" >&2; exit 1; }
PASS=$((PASS + 1))
echo "[PASS] 共同关注列表返回 ${MUTUAL_TOTAL} 人"

req DELETE "/api/users/${YOYO_ID}/follow" "$LINXI_TOKEN"
check_eq "取消关注 yoyo HTTP 200" "$LAST_CODE" "200"
check_eq "取关后 followed=false" "$(echo "$LAST_BODY" | jq -r '.data.followed')" "false"

# 7. 管理员下架 -> 访客/他人不可见 & 作者可见下架原因 -> 恢复上架 -> 审计日志
req POST "/api/auth/login" "" '{"username":"admin","password":"admin123"}'
check_eq "管理员 admin 登录 HTTP 200" "$LAST_CODE" "200"
ADMIN_TOKEN="$(echo "$LAST_BODY" | jq -r '.data.token')"
check_non_empty "admin 获取 JWT" "$ADMIN_TOKEN"

req POST "/api/admin/notes/${CREATED_NOTE_ID}/takedown" "$ADMIN_TOKEN" '{"reason":"冒烟测试临时下架原因"}'
check_eq "管理员下架笔记 HTTP 200" "$LAST_CODE" "200"
check_eq "下架后状态为 HIDDEN" "$(echo "$LAST_BODY" | jq -r '.data.status')" "HIDDEN"

req GET "/api/notes/${CREATED_NOTE_ID}"
check_eq "下架后匿名访问返回 404" "$LAST_CODE" "404"

req GET "/api/notes/${CREATED_NOTE_ID}" "$YOYO_TOKEN"
check_eq "下架后非作者登录访问返回 404" "$LAST_CODE" "404"

req GET "/api/notes/${CREATED_NOTE_ID}" "$LINXI_TOKEN"
check_eq "下架后作者本人仍可访问详情 HTTP 200" "$LAST_CODE" "200"
check_eq "作者可见下架原因" "$(echo "$LAST_BODY" | jq -r '.data.takedownReason')" "冒烟测试临时下架原因"

req POST "/api/admin/notes/${CREATED_NOTE_ID}/restore" "$ADMIN_TOKEN"
check_eq "管理员恢复上架 HTTP 200" "$LAST_CODE" "200"
check_eq "恢复后状态为 PUBLISHED" "$(echo "$LAST_BODY" | jq -r '.data.status')" "PUBLISHED"

req GET "/api/notes/${CREATED_NOTE_ID}"
check_eq "恢复上架后匿名恢复可访问 HTTP 200" "$LAST_CODE" "200"

req GET "/api/admin/audit-logs?page=1&size=20" "$ADMIN_TOKEN"
check_eq "查询审计日志 HTTP 200" "$LAST_CODE" "200"
AUDIT_HIT="$(echo "$LAST_BODY" | jq --argjson nid "$CREATED_NOTE_ID" '[.data.items[] | select(.targetId == $nid and .action == "NOTE_TAKEDOWN")] | length')"
[[ "$AUDIT_HIT" -ge 1 ]] || { echo "[FAIL] 审计日志未记录临时下架操作" >&2; exit 1; }
PASS=$((PASS + 1))
echo "[PASS] 审计日志包含下架记录"

# 8. 登出黑名单验证 & 清理临时笔记
req POST "/api/auth/logout" "$LINXI_TOKEN"
check_eq "linxi 登出 HTTP 200" "$LAST_CODE" "200"

req GET "/api/auth/me" "$LINXI_TOKEN"
check_eq "登出后原 JWT 立即失效返回 401" "$LAST_CODE" "401"

req DELETE "/api/notes/${CREATED_NOTE_ID}" "$ADMIN_TOKEN"
check_eq "清理临时测试笔记 HTTP 200" "$LAST_CODE" "200"
CREATED_NOTE_ID=""

echo "=== 全部冒烟校验通过：${PASS} CHECKS PASSED ==="
