<template>
  <div class="admin-panel">
    <div class="panel-head">
      <p class="panel-desc">维护社区一级内容频道，支持新增、修改名称排序与启停控制</p>
      <button type="button" class="cp-btn cp-btn--primary" @click="openCreate">
        <el-icon :size="14"><Plus /></el-icon>
        <span>新增频道</span>
      </button>
    </div>

    <div class="table-plate">
      <PageState
        v-if="loading || errorMessage"
        :loading="loading"
        :error="errorMessage"
        :rows="6"
        @retry="loadChannels"
      />

      <el-table v-else :data="channels" stripe style="width: 100%" empty-text="暂无频道数据">
        <el-table-column prop="sortOrder" label="排序" width="80" align="center">
          <template #default="{ row }">
            <span class="num-tabular">{{ row.sortOrder }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="name" label="频道名称" min-width="150">
          <template #default="{ row }">
            <span class="channel-name">{{ row.name }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="code" label="唯一编码" width="140">
          <template #default="{ row }">
            <code class="code-pill">{{ row.code }}</code>
          </template>
        </el-table-column>

        <el-table-column prop="description" label="描述说明" min-width="220">
          <template #default="{ row }">
            <span class="desc-text">{{ row.description || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="启用状态" width="120">
          <template #default="{ row }">
            <el-switch
              :model-value="Boolean(row.enabled)"
              @change="(val) => toggleEnabled(row, val)"
            />
          </template>
        </el-table-column>

        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <button type="button" class="action-link" @click="openEdit(row)">编辑</button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog
      v-model="dialog.open"
      :title="dialog.isEdit ? '编辑频道' : '新增频道'"
      width="460px"
    >
      <el-form ref="formRef" :model="dialog.form" :rules="rules" label-position="top">
        <el-form-item label="频道名称" prop="name">
          <el-input v-model.trim="dialog.form.name" maxlength="32" placeholder="例如：独立咖啡馆" />
        </el-form-item>
        <el-form-item label="频道编码（Code）" prop="code">
          <el-input
            v-model.trim="dialog.form.code"
            maxlength="32"
            placeholder="例如：cafe（唯一英文标识）"
          />
        </el-form-item>
        <el-form-item label="排序权重（越小越靠前）" prop="sortOrder">
          <el-input-number v-model="dialog.form.sortOrder" :min="0" :max="999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="频道描述">
          <el-input
            v-model.trim="dialog.form.description"
            type="textarea"
            :rows="2"
            maxlength="120"
            placeholder="简述该频道涵盖的城市空间类型"
          />
        </el-form-item>
        <el-form-item label="启用状态">
          <el-switch v-model="dialog.form.enabled" active-text="启用" inactive-text="停用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <button type="button" class="cp-btn" @click="dialog.open = false">取消</button>
        <button
          type="button"
          class="cp-btn cp-btn--primary"
          :disabled="dialog.submitting"
          @click="saveChannel"
        >
          {{ dialog.submitting ? '保存中...' : '保存频道' }}
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { adminApi } from '@/api'
import { useMetaStore } from '@/stores/meta'
import PageState from '@/components/PageState.vue'

const metaStore = useMetaStore()
const channels = ref([])
const loading = ref(true)
const errorMessage = ref('')
const formRef = ref(null)

const dialog = reactive({
  open: false,
  isEdit: false,
  editId: null,
  submitting: false,
  form: {
    name: '',
    code: '',
    description: '',
    sortOrder: 10,
    enabled: true,
  },
})

const rules = {
  name: [{ required: true, message: '请填写频道名称', trigger: 'blur' }],
  code: [{ required: true, message: '请填写频道编码', trigger: 'blur' }],
}

async function loadChannels() {
  loading.value = true
  errorMessage.value = ''
  try {
    const res = await adminApi.getChannels()
    channels.value = Array.isArray(res) ? res : res?.items || []
  } catch (err) {
    errorMessage.value = err?.message || '频道列表加载失败'
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialog.isEdit = false
  dialog.editId = null
  dialog.form = {
    name: '',
    code: '',
    description: '',
    sortOrder: (channels.value.length + 1) * 10,
    enabled: true,
  }
  dialog.open = true
}

function openEdit(row) {
  dialog.isEdit = true
  dialog.editId = row.id
  dialog.form = {
    name: row.name,
    code: row.code,
    description: row.description || '',
    sortOrder: row.sortOrder ?? 10,
    enabled: Boolean(row.enabled),
  }
  dialog.open = true
}

async function saveChannel() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  dialog.submitting = true
  try {
    const payload = { ...dialog.form }
    if (dialog.isEdit) {
      await adminApi.updateChannel(dialog.editId, payload)
      ElMessage.success('频道已更新')
    } else {
      await adminApi.createChannel(payload)
      ElMessage.success('频道已创建')
    }
    dialog.open = false
    await loadChannels()
    metaStore.fetchChannels(true)
  } finally {
    dialog.submitting = false
  }
}

async function toggleEnabled(row, enabled) {
  try {
    await adminApi.updateChannel(row.id, {
      name: row.name,
      code: row.code,
      description: row.description || '',
      sortOrder: row.sortOrder ?? 10,
      enabled,
    })
    row.enabled = enabled
    ElMessage.success(enabled ? `已启用「${row.name}」` : `已停用「${row.name}」`)
    metaStore.fetchChannels(true)
  } catch {
    // revert handled by not mutating on failure
  }
}

onMounted(loadChannels)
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

.channel-name {
  font-weight: 600;
  color: var(--ink-1);
}

.code-pill {
  font-family: var(--font-mono);
  font-size: 12px;
  padding: 2px 8px;
  background: var(--panel-2);
  color: var(--ink-2);
}

.desc-text {
  font-size: 13px;
  color: var(--ink-2);
}

.action-link {
  border: none;
  background: transparent;
  padding: 0;
  color: var(--accent);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
}
</style>
