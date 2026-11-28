<template>
  <div class="admin-panel">
    <section class="filter-toolbar">
      <el-select
        v-model="filters.status"
        placeholder="全部状态"
        clearable
        style="width: 150px"
        @change="loadNotes(1)"
      >
        <el-option label="已发布" value="PUBLISHED" />
        <el-option label="草稿" value="DRAFT" />
        <el-option label="已下架" value="HIDDEN" />
        <el-option label="已删除" value="DELETED" />
      </el-select>

      <el-select
        v-model="filters.channelId"
        placeholder="全部频道"
        clearable
        style="width: 170px"
        @change="loadNotes(1)"
      >
        <el-option
          v-for="ch in channels"
          :key="ch.id"
          :label="ch.name"
          :value="ch.id"
        />
      </el-select>

      <el-input
        v-model.trim="filters.keyword"
        placeholder="搜索标题、地点或作者..."
        clearable
        style="width: 260px"
        @keyup.enter="loadNotes(1)"
        @clear="loadNotes(1)"
      />

      <button type="button" class="cp-btn cp-btn--primary" @click="loadNotes(1)">筛选</button>
      <button v-if="hasFilter" type="button" class="cp-btn" @click="resetFilters">清空</button>
    </section>

    <div class="table-plate">
      <PageState
        v-if="loading || errorMessage"
        :loading="loading"
        :error="errorMessage"
        :rows="8"
        @retry="loadNotes(page)"
      />

      <template v-else>
        <el-table :data="items" stripe style="width: 100%" empty-text="暂无符合条件的笔记">
          <el-table-column label="笔记" min-width="260">
            <template #default="{ row }">
              <div class="note-cell">
                <img
                  v-if="row.coverUrl"
                  :src="row.coverUrl"
                  :alt="row.title"
                  class="note-cell__thumb"
                />
                <div class="note-cell__info">
                  <RouterLink :to="`/notes/${row.id}`" class="note-cell__title">
                    {{ row.title }}
                  </RouterLink>
                  <div class="note-cell__sub">
                    <span>{{ row.channel?.name || '未分类' }}</span>
                    <span v-if="row.spot"> · {{ row.spot }}</span>
                  </div>
                </div>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="作者" width="140">
            <template #default="{ row }">
              <RouterLink v-if="row.author?.id" :to="`/users/${row.author.id}`" class="author-link">
                {{ row.author?.nickname || row.author?.username }}
              </RouterLink>
            </template>
          </el-table-column>

          <el-table-column label="状态" width="110">
            <template #default="{ row }">
              <el-tag :type="NOTE_STATUS_META[row.status]?.type || 'info'" size="small">
                {{ NOTE_STATUS_META[row.status]?.label || row.status }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="赞 / 藏 / 评" width="130" align="right">
            <template #default="{ row }">
              <span class="num-tabular metrics-text">
                {{ row.likeCount ?? 0 }} / {{ row.bookmarkCount ?? 0 }} / {{ row.commentCount ?? 0 }}
              </span>
            </template>
          </el-table-column>

          <el-table-column label="下架原因" min-width="170">
            <template #default="{ row }">
              <span v-if="row.takedownReason" class="reason-text">{{ row.takedownReason }}</span>
              <span v-else class="muted-text">—</span>
            </template>
          </el-table-column>

          <el-table-column label="时间" width="150">
            <template #default="{ row }">
              <span class="num-tabular muted-text">{{ formatDateTime(row.publishedAt || row.createdAt) }}</span>
            </template>
          </el-table-column>

          <el-table-column label="治理操作" width="160" fixed="right">
            <template #default="{ row }">
              <div class="row-actions">
                <RouterLink :to="`/notes/${row.id}`" class="action-link">查看</RouterLink>
                <button
                  v-if="row.status === 'PUBLISHED'"
                  type="button"
                  class="action-link action-link--danger"
                  @click="openTakedown(row)"
                >
                  下架
                </button>
                <button
                  v-else-if="row.status === 'HIDDEN'"
                  type="button"
                  class="action-link action-link--primary"
                  @click="handleRestore(row)"
                >
                  恢复
                </button>
              </div>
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
            @current-change="loadNotes"
          />
        </div>
      </template>
    </div>

    <el-dialog v-model="takedownDialog.open" title="下架违规笔记" width="460px">
      <el-form label-position="top">
        <p class="dialog-note-title">目标笔记：{{ takedownDialog.noteTitle }}</p>
        <el-form-item label="下架原因（必填，将展示给作者本人）" required>
          <el-input
            v-model.trim="takedownDialog.reason"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请填写明确的下架依据，例如：包含未授权广告引流或与实际探店地点不符"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <button type="button" class="cp-btn" @click="takedownDialog.open = false">取消</button>
        <button
          type="button"
          class="cp-btn cp-btn--danger"
          :disabled="takedownDialog.submitting || !takedownDialog.reason"
          @click="confirmTakedown"
        >
          {{ takedownDialog.submitting ? '提交中...' : '确认下架' }}
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminApi } from '@/api'
import { formatDateTime, NOTE_STATUS_META } from '@/utils/format'
import PageState from '@/components/PageState.vue'

const filters = reactive({
  status: '',
  channelId: null,
  keyword: '',
})

const channels = ref([])
const items = ref([])
const total = ref(0)
const page = ref(1)
const size = 15
const loading = ref(true)
const errorMessage = ref('')

const takedownDialog = reactive({
  open: false,
  noteId: null,
  noteTitle: '',
  reason: '',
  submitting: false,
})

const hasFilter = computed(() => Boolean(filters.status || filters.channelId || filters.keyword))

async function loadChannels() {
  try {
    const res = await adminApi.getChannels()
    channels.value = Array.isArray(res) ? res : res?.items || []
  } catch {
    // ignore
  }
}

async function loadNotes(targetPage = 1) {
  page.value = targetPage
  loading.value = true
  errorMessage.value = ''
  try {
    const params = { page: targetPage, size }
    if (filters.status) params.status = filters.status
    if (filters.channelId) params.channelId = filters.channelId
    if (filters.keyword) params.keyword = filters.keyword
    const res = await adminApi.getNotes(params)
    items.value = res?.items || []
    total.value = res?.total ?? items.value.length
  } catch (err) {
    errorMessage.value = err?.message || '笔记治理列表加载失败'
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.status = ''
  filters.channelId = null
  filters.keyword = ''
  loadNotes(1)
}

function openTakedown(row) {
  takedownDialog.noteId = row.id
  takedownDialog.noteTitle = row.title
  takedownDialog.reason = ''
  takedownDialog.open = true
}

async function confirmTakedown() {
  if (!takedownDialog.reason) {
    ElMessage.warning('请填写下架原因')
    return
  }
  takedownDialog.submitting = true
  try {
    await adminApi.takedownNote(takedownDialog.noteId, takedownDialog.reason)
    ElMessage.success('已下架该笔记并写入审计日志')
    takedownDialog.open = false
    await loadNotes(page.value)
  } finally {
    takedownDialog.submitting = false
  }
}

async function handleRestore(row) {
  try {
    await ElMessageBox.confirm(`确定恢复笔记「${row.title}」为公开已发布状态吗？`, '恢复确认', {
      type: 'info',
      confirmButtonText: '确认恢复',
      cancelButtonText: '取消',
    })
    await adminApi.restoreNote(row.id)
    ElMessage.success('已恢复笔记上架')
    await loadNotes(page.value)
  } catch {
    // cancelled
  }
}

onMounted(async () => {
  await loadChannels()
  await loadNotes(1)
})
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

.note-cell {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.note-cell__thumb {
  width: 52px;
  height: 40px;
  border-radius: var(--r-sm);
  object-fit: cover;
  flex-shrink: 0;
  background: var(--panel-2);
}

.note-cell__info {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.note-cell__title {
  font-weight: 600;
  color: var(--ink-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.note-cell__title:hover {
  color: var(--accent);
}

.note-cell__sub {
  font-size: 12px;
  color: var(--ink-3);
}

.author-link {
  color: var(--ink-2);
}

.author-link:hover {
  color: var(--accent);
}

.metrics-text {
  font-size: 12.5px;
  color: var(--ink-2);
}

.reason-text {
  font-size: 12.5px;
  color: var(--accent-2);
}

.muted-text {
  font-size: 12.5px;
  color: var(--ink-3);
}

.row-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.action-link {
  border: none;
  background: transparent;
  padding: 0;
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-2);
  cursor: pointer;
  white-space: nowrap;
}

.action-link:hover {
  color: var(--ink-1);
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

.dialog-note-title {
  margin-bottom: 12px;
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ink-2);
}

.cp-btn--danger {
  background: var(--accent-2);
  border-color: var(--accent-2);
  color: var(--on-accent);
}
</style>
