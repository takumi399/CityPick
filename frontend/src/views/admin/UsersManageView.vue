<template>
  <div class="admin-panel">
    <section class="filter-toolbar">
      <el-input
        v-model.trim="keyword"
        placeholder="按用户名或昵称搜索成员..."
        clearable
        style="width: 280px"
        @keyup.enter="loadUsers(1)"
        @clear="loadUsers(1)"
      />
      <button type="button" class="cp-btn cp-btn--primary" @click="loadUsers(1)">搜索</button>
    </section>

    <div class="table-plate">
      <PageState
        v-if="loading || errorMessage"
        :loading="loading"
        :error="errorMessage"
        :rows="8"
        @retry="loadUsers(page)"
      />

      <template v-else>
        <el-table :data="items" stripe style="width: 100%" empty-text="未找到匹配的成员">
          <el-table-column label="成员" min-width="220">
            <template #default="{ row }">
              <div class="member-cell">
                <UserAvatar :src="row.avatarUrl" :name="row.nickname || row.username" :size="32" />
                <div class="member-cell__info">
                  <RouterLink :to="`/users/${row.id}`" class="member-cell__name">
                    {{ row.nickname || row.username }}
                  </RouterLink>
                  <span class="member-cell__handle">@{{ row.username }}</span>
                </div>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="角色" width="110">
            <template #default="{ row }">
              <el-tag :type="row.role === 'ADMIN' ? 'warning' : 'info'" size="small">
                {{ row.role === 'ADMIN' ? '管理员' : '成员' }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="简介" min-width="220">
            <template #default="{ row }">
              <span class="bio-text">{{ row.bio || '—' }}</span>
            </template>
          </el-table-column>

          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="USER_STATUS_META[row.status]?.type || 'info'" size="small">
                {{ USER_STATUS_META[row.status]?.label || row.status }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="140" fixed="right">
            <template #default="{ row }">
              <span v-if="row.id === authStore.userId" class="self-hint">当前登录</span>
              <button
                v-else
                type="button"
                class="action-link"
                :class="row.status === 'ACTIVE' ? 'action-link--danger' : 'action-link--primary'"
                @click="toggleStatus(row)"
              >
                {{ row.status === 'ACTIVE' ? '禁用账号' : '恢复启用' }}
              </button>
            </template>
          </el-table-column>
        </el-table>

        <div v-if="total > size" class="table-pagination">
          <el-pagination
            v-model:current-page="page"
            :page-size="size"
            :total="total"
            layout="total, prev, pager, next"
            background
            @current-change="loadUsers"
          />
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { USER_STATUS_META } from '@/utils/format'
import UserAvatar from '@/components/UserAvatar.vue'
import PageState from '@/components/PageState.vue'

const authStore = useAuthStore()
const keyword = ref('')
const items = ref([])
const total = ref(0)
const page = ref(1)
const size = 15
const loading = ref(true)
const errorMessage = ref('')

async function loadUsers(targetPage = 1) {
  page.value = targetPage
  loading.value = true
  errorMessage.value = ''
  try {
    const params = { page: targetPage, size }
    if (keyword.value) params.keyword = keyword.value
    const res = await adminApi.getUsers(params)
    items.value = res?.items || []
    total.value = res?.total ?? items.value.length
  } catch (err) {
    errorMessage.value = err?.message || '成员列表加载失败'
  } finally {
    loading.value = false
  }
}

async function toggleStatus(row) {
  const nextStatus = row.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const actionLabel = nextStatus === 'DISABLED' ? '禁用' : '启用'
  try {
    await ElMessageBox.confirm(
      nextStatus === 'DISABLED'
        ? `禁用成员「${row.nickname || row.username}」后，其当前登录令牌将立即失效。确定继续吗？`
        : `确定恢复启用成员「${row.nickname || row.username}」吗？`,
      `${actionLabel}确认`,
      {
        type: nextStatus === 'DISABLED' ? 'warning' : 'info',
        confirmButtonText: `确认${actionLabel}`,
        cancelButtonText: '取消',
      }
    )
    await adminApi.updateUserStatus(row.id, nextStatus)
    row.status = nextStatus
    ElMessage.success(`已${actionLabel}该成员`)
  } catch {
    // cancelled
  }
}

onMounted(() => loadUsers(1))
</script>

<style scoped>
.admin-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.filter-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  background: var(--bg);
  border-top: 2px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
  border-left: 1px solid var(--border);
  border-right: 1px solid var(--border);
  padding: 14px 18px;
}

.table-plate {
  background: var(--bg);
  border: 1px solid var(--border-strong);
  padding: 16px 18px;
}

.member-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.member-cell__info {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.member-cell__name {
  font-weight: 600;
  color: var(--ink-1);
}

.member-cell__name:hover {
  color: var(--accent);
}

.member-cell__handle {
  font-family: var(--font-mono);
  font-size: 11.5px;
  color: var(--ink-3);
}

.bio-text {
  font-size: 13px;
  color: var(--ink-2);
}

.self-hint {
  font-size: 12.5px;
  color: var(--ink-3);
}

.action-link {
  border: none;
  background: transparent;
  padding: 0;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
}

.action-link--primary {
  color: var(--accent);
}

.action-link--danger {
  color: var(--accent-2);
}

.table-pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
