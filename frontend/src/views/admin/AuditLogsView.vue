<template>
  <div class="admin-panel">
    <div class="panel-head">
      <p class="panel-desc">记录管理员执行的笔记下架/恢复、频道维护与成员状态变更等关键操作凭证</p>
      <button type="button" class="cp-btn" :disabled="loading" @click="loadLogs(page)">
        <el-icon :size="14"><Refresh /></el-icon>
        <span>刷新流水</span>
      </button>
    </div>

    <div class="table-plate">
      <PageState
        v-if="loading || errorMessage"
        :loading="loading"
        :error="errorMessage"
        :rows="8"
        @retry="loadLogs(page)"
      />

      <template v-else>
        <el-table :data="items" stripe style="width: 100%" empty-text="暂无审计日志记录">
          <el-table-column label="时间" width="165">
            <template #default="{ row }">
              <span class="num-tabular muted-text">{{ formatDateTime(row.createdAt) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作管理员" width="140">
            <template #default="{ row }">
              <span class="operator-name">
                {{ row.operator?.nickname || row.operator?.username || row.operatorName || `ID:${row.operatorId}` }}
              </span>
            </template>
          </el-table-column>

          <el-table-column label="动作类型" width="160">
            <template #default="{ row }">
              <code class="action-code">{{ row.action }}</code>
            </template>
          </el-table-column>

          <el-table-column label="目标对象" width="140">
            <template #default="{ row }">
              <span class="num-tabular target-text">{{ row.targetType }} #{{ row.targetId }}</span>
            </template>
          </el-table-column>

          <el-table-column label="操作详情" min-width="260">
            <template #default="{ row }">
              <span class="detail-text">{{ row.detail || '—' }}</span>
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
            @current-change="loadLogs"
          />
        </div>
      </template>
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { adminApi } from '@/api'
import { formatDateTime } from '@/utils/format'
import PageState from '@/components/PageState.vue'

const items = ref([])
const total = ref(0)
const page = ref(1)
const size = 20
const loading = ref(true)
const errorMessage = ref('')

async function loadLogs(targetPage = 1) {
  page.value = targetPage
  loading.value = true
  errorMessage.value = ''
  try {
    const res = await adminApi.getAuditLogs({ page: targetPage, size })
    items.value = res?.items || []
    total.value = res?.total ?? items.value.length
  } catch (err) {
    errorMessage.value = err?.message || '审计日志加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => loadLogs(1))
</script>

<style scoped>
.admin-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.panel-desc {
  font-size: 13.5px;
  color: var(--ink-3);
}

.table-plate {
  background: var(--bg);
  border-top: 2px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
  border-left: 1px solid var(--border);
  border-right: 1px solid var(--border);
  padding: 16px 18px;
}

.operator-name {
  font-weight: 600;
  color: var(--ink-1);
}

.action-code {
  font-family: var(--font-mono);
  font-size: 12px;
  padding: 2px 8px;
  background: var(--panel-2);
  color: var(--accent);
}

.target-text {
  font-size: 12.5px;
  color: var(--ink-2);
}

.detail-text {
  font-size: 13px;
  color: var(--ink-1);
  word-break: break-word;
}

.muted-text {
  font-size: 12.5px;
  color: var(--ink-3);
}

.table-pagination {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
