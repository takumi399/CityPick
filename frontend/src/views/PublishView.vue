<template>
  <div class="cp-container publish-page">
    <header class="publish-head">
      <div>
        <h1 class="publish-head__title">{{ isEdit ? '修订探店稿件' : '撰写城市探店笔记' }}</h1>
        <p class="publish-head__desc">
          上传 1~6 张本地实景照片，记录地点、频道与真实体验，首图将作为刊载封面
        </p>
      </div>
      <RouterLink
        v-if="isEdit"
        :to="`/notes/${editId}`"
        class="cp-btn"
      >
        查看详情
      </RouterLink>
    </header>

    <PageState
      v-if="pageLoading || loadError"
      :loading="pageLoading"
      :error="loadError"
      :rows="8"
      @retry="loadExistingNote"
    />

    <div v-else class="publish-desk">
      <div v-if="isHiddenNote" class="hidden-warning" role="alert">
        <el-icon :size="18"><Warning /></el-icon>
        <div>
          <strong>该笔记已被总编室下架（原因：{{ existingReason || '违反社区规范' }}）</strong>
          <p>你可以修改正文或保存为草稿留存，但无法由作者自行重新发布；如需恢复请联系管理员。</p>
        </div>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="publish-form"
      >
        <section class="form-section">
          <div class="form-section__head">
            <h2 class="form-section__title">实景配图（{{ form.imageUrls.length }} / 6）</h2>
            <span class="form-section__hint">支持 JPG / PNG / WEBP，单张不超过 5MB</span>
          </div>

          <div class="image-uploader-grid">
            <div
              v-for="(url, index) in form.imageUrls"
              :key="`${url}-${index}`"
              class="uploaded-item"
            >
              <img :src="url" :alt="`配图 ${index + 1}`" />
              <span v-if="index === 0" class="cover-flag">封面</span>
              <div class="uploaded-item__mask">
                <button
                  v-if="index > 0"
                  type="button"
                  class="img-action-btn"
                  @click="setAsCover(index)"
                >
                  设为封面
                </button>
                <div class="img-order-btns">
                  <button
                    v-if="index > 0"
                    type="button"
                    class="img-icon-btn"
                    title="左移"
                    @click="moveImage(index, -1)"
                  >
                    <el-icon :size="13"><ArrowLeft /></el-icon>
                  </button>
                  <button
                    v-if="index < form.imageUrls.length - 1"
                    type="button"
                    class="img-icon-btn"
                    title="右移"
                    @click="moveImage(index, 1)"
                  >
                    <el-icon :size="13"><ArrowRight /></el-icon>
                  </button>
                  <button
                    type="button"
                    class="img-icon-btn img-icon-btn--danger"
                    title="移除"
                    @click="removeImage(index)"
                  >
                    <el-icon :size="13"><Delete /></el-icon>
                  </button>
                </div>
              </div>
            </div>

            <label
              v-if="form.imageUrls.length < 6"
              class="upload-dropzone"
              :class="{ 'is-uploading': uploading }"
            >
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp"
                multiple
                class="upload-file-input"
                :disabled="uploading"
                @change="handleFileSelect"
              />
              <el-icon :size="22"><Plus /></el-icon>
              <span>{{ uploading ? '正在上传...' : '添加图片' }}</span>
            </label>
          </div>
        </section>

        <div class="form-row-two">
          <el-form-item label="笔记标题" prop="title">
            <el-input
              v-model="form.title"
              maxlength="120"
              show-word-limit
              placeholder="一句打动人的探店标题（1~120 字）"
              size="large"
            />
          </el-form-item>

          <el-form-item label="所属频道" prop="channelId">
            <el-select
              v-model="form.channelId"
              placeholder="请选择内容频道"
              size="large"
              style="width: 100%"
            >
              <el-option
                v-for="ch in metaStore.channels"
                :key="ch.id"
                :label="ch.name"
                :value="ch.id"
              />
            </el-select>
          </el-form-item>
        </div>

        <el-form-item label="地点（Spot）" prop="spot">
          <el-input
            v-model="form.spot"
            maxlength="80"
            placeholder="城市区域与空间名称，例如：静安·永康路 / 西湖·满觉陇"
            size="large"
          >
            <template #prefix>
              <el-icon><Location /></el-icon>
            </template>
          </el-input>
        </el-form-item>

        <el-form-item label="主题标签（可选，最多 8 个）">
          <div class="tags-editor">
            <div v-if="form.tags.length" class="selected-tags">
              <span v-for="(tag, idx) in form.tags" :key="tag" class="selected-tag">
                <span># {{ tag }}</span>
                <button type="button" class="selected-tag__remove" @click="removeTag(idx)">
                  <el-icon :size="12"><Close /></el-icon>
                </button>
              </span>
            </div>

            <div class="tag-input-row">
              <el-input
                v-model.trim="customTagInput"
                placeholder="输入自定义标签后回车添加"
                @keydown.enter.prevent="addCustomTag"
              />
              <button type="button" class="cp-btn" @click="addCustomTag">添加标签</button>
            </div>

            <div v-if="suggestedTags.length" class="suggested-tags">
              <span class="suggested-tags__label">社区热词：</span>
              <button
                v-for="tag in suggestedTags"
                :key="tag"
                type="button"
                class="suggest-tag-btn"
                @click="addTag(tag)"
              >
                + {{ tag }}
              </button>
            </div>
          </div>
        </el-form-item>

        <el-form-item label="探店正文" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="8"
            maxlength="10000"
            show-word-limit
            placeholder="写下空间氛围、动线细节、饮品或展陈亮点、适合人群与到访建议..."
          />
        </el-form-item>

        <div class="publish-actions">
          <button
            type="button"
            class="cp-btn"
            :disabled="submitting || uploading"
            @click="submitNote(false)"
          >
            {{ submitting && !publishIntent ? '保存中...' : '存为草稿' }}
          </button>
          <button
            type="button"
            class="cp-btn cp-btn--primary"
            :disabled="submitting || uploading || isHiddenNote"
            @click="submitNote(true)"
          >
            {{ submitting && publishIntent ? '发布中...' : isEdit ? '保存并发布' : '立即发布' }}
          </button>
        </div>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  Plus,
  Delete,
  ArrowLeft,
  ArrowRight,
  Location,
  Close,
  Warning,
} from '@element-plus/icons-vue'
import { noteApi, uploadApi } from '@/api'
import { useAuthStore } from '@/stores/auth'
import { useMetaStore } from '@/stores/meta'
import PageState from '@/components/PageState.vue'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()
const metaStore = useMetaStore()

const formRef = ref(null)
const pageLoading = ref(false)
const loadError = ref('')
const uploading = ref(false)
const submitting = ref(false)
const publishIntent = ref(true)
const customTagInput = ref('')
const existingStatus = ref('')
const existingReason = ref('')

const form = reactive({
  title: '',
  channelId: null,
  spot: '',
  tags: [],
  imageUrls: [],
  content: '',
})

const editId = computed(() => (route.params.id ? Number(route.params.id) : null))
const isEdit = computed(() => Boolean(editId.value))
const isHiddenNote = computed(() => isEdit.value && existingStatus.value === 'HIDDEN')

const rules = {
  title: [
    { required: true, message: '请填写笔记标题', trigger: 'blur' },
    { min: 1, max: 120, message: '标题长度不能超过 120 字', trigger: 'blur' },
  ],
  channelId: [{ required: true, message: '请选择所属频道', trigger: 'change' }],
  content: [
    { required: true, message: '请填写探店正文', trigger: 'blur' },
    { min: 1, max: 10000, message: '正文不能超过 10000 字', trigger: 'blur' },
  ],
}

const suggestedTags = computed(() =>
  metaStore.hotTags
    .map((t) => t.name || t)
    .filter((name) => name && !form.tags.includes(name))
    .slice(0, 10)
)

async function handleFileSelect(event) {
  const files = Array.from(event.target.files || [])
  event.target.value = ''
  if (!files.length) return

  const remaining = 6 - form.imageUrls.length
  const queue = files.slice(0, remaining)
  if (files.length > remaining) {
    ElMessage.warning(`最多上传 6 张配图，本次仅处理前 ${remaining} 张`)
  }

  const allowedTypes = ['image/jpeg', 'image/png', 'image/webp']
  uploading.value = true
  try {
    for (const file of queue) {
      if (!allowedTypes.includes(file.type)) {
        ElMessage.error(`${file.name} 格式不支持，仅限 JPG / PNG / WEBP`)
        continue
      }
      if (file.size > 5 * 1024 * 1024) {
        ElMessage.error(`${file.name} 超过 5MB 限制`)
        continue
      }
      const res = await uploadApi.uploadImage(file)
      if (res?.url) {
        form.imageUrls.push(res.url)
      }
    }
  } finally {
    uploading.value = false
  }
}

function setAsCover(index) {
  const [picked] = form.imageUrls.splice(index, 1)
  form.imageUrls.unshift(picked)
}

function moveImage(index, delta) {
  const next = index + delta
  if (next < 0 || next >= form.imageUrls.length) return
  const arr = [...form.imageUrls]
  const temp = arr[index]
  arr[index] = arr[next]
  arr[next] = temp
  form.imageUrls = arr
}

function removeImage(index) {
  form.imageUrls.splice(index, 1)
}

function addTag(name) {
  const clean = name.trim()
  if (!clean) return
  if (form.tags.includes(clean)) return
  if (form.tags.length >= 8) {
    ElMessage.warning('最多添加 8 个标签')
    return
  }
  form.tags.push(clean)
}

function addCustomTag() {
  if (!customTagInput.value) return
  addTag(customTagInput.value)
  customTagInput.value = ''
}

function removeTag(index) {
  form.tags.splice(index, 1)
}

async function loadExistingNote() {
  if (!editId.value) return
  pageLoading.value = true
  loadError.value = ''
  try {
    const detail = await noteApi.getDetail(editId.value)
    if (detail.author?.id && authStore.userId && detail.author.id !== authStore.userId) {
      loadError.value = '仅笔记作者本人可以编辑该笔记'
      return
    }
    form.title = detail.title || ''
    form.channelId = detail.channel?.id ?? null
    form.spot = detail.spot || ''
    form.tags = Array.isArray(detail.tags) ? [...detail.tags] : []
    form.imageUrls = Array.isArray(detail.images) && detail.images.length
      ? [...detail.images]
      : detail.coverUrl
        ? [detail.coverUrl]
        : []
    form.content = detail.content || ''
    existingStatus.value = detail.status || ''
    existingReason.value = detail.takedownReason || ''
  } catch (err) {
    loadError.value = err?.message || '读取待编辑笔记失败'
  } finally {
    pageLoading.value = false
  }
}

async function submitNote(publish) {
  if (!formRef.value) return
  if (form.imageUrls.length < 1 || form.imageUrls.length > 6) {
    ElMessage.warning('请上传 1~6 张实景配图')
    return
  }
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  publishIntent.value = publish
  submitting.value = true
  try {
    const payload = {
      title: form.title.trim(),
      content: form.content.trim(),
      channelId: form.channelId,
      spot: form.spot.trim(),
      tags: form.tags,
      imageUrls: form.imageUrls,
      publish,
    }
    const saved = isEdit.value
      ? await noteApi.update(editId.value, payload)
      : await noteApi.create(payload)
    ElMessage.success(publish ? '笔记已发布' : '已保存为草稿')
    router.push(`/notes/${saved.id}`)
  } finally {
    submitting.value = false
  }
}

watch(
  () => route.params.id,
  (val) => {
    if (val) {
      loadExistingNote()
    } else {
      form.title = ''
      form.channelId = metaStore.channels[0]?.id ?? null
      form.spot = ''
      form.tags = []
      form.imageUrls = []
      form.content = ''
      existingStatus.value = ''
      existingReason.value = ''
    }
  }
)

onMounted(async () => {
  await Promise.allSettled([metaStore.fetchChannels(), metaStore.fetchHotTags(15)])
  if (!isEdit.value && metaStore.channels.length && !form.channelId) {
    form.channelId = metaStore.channels[0].id
  }
  if (isEdit.value) {
    await loadExistingNote()
  }
})
</script>

<style scoped>
.publish-page {
  max-width: 920px;
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.publish-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding-bottom: 18px;
  border-bottom: 2px solid var(--ink-1);
}

.publish-head__title {
  font-family: var(--font-display);
  font-size: clamp(1.65rem, 2.6vw, 2.2rem);
  font-weight: 700;
  letter-spacing: -0.02em;
}

.publish-head__desc {
  margin-top: 6px;
  font-size: 13.5px;
  color: var(--ink-3);
}

.publish-desk {
  background: var(--bg);
  border: 1px solid var(--border-strong);
  padding: 28px 30px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.hidden-warning {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 14px 16px;
  background: var(--danger-soft);
  border: 1px solid rgba(155, 44, 36, 0.30);
  color: var(--danger);
  font-size: 13.5px;
}

.hidden-warning p {
  margin-top: 4px;
  color: var(--ink-2);
}

.publish-form {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.form-section {
  margin-bottom: 18px;
  padding-bottom: 20px;
  border-bottom: 1px solid var(--border);
}

.form-section__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.form-section__title {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
}

.form-section__hint {
  font-size: 12.5px;
  color: var(--ink-3);
}

.image-uploader-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(126px, 1fr));
  gap: 12px;
}

.uploaded-item {
  position: relative;
  aspect-ratio: 1 / 1;
  border-radius: var(--r);
  overflow: hidden;
  background: var(--panel-2);
  border: 1px solid var(--border);
}

.uploaded-item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cover-flag {
  position: absolute;
  top: 8px;
  left: 8px;
  padding: 2px 8px;
  background: var(--accent);
  color: var(--on-accent);
  font-size: 11px;
  font-weight: 600;
}

.uploaded-item__mask {
  position: absolute;
  inset: 0;
  background: rgba(16, 22, 20, 0.52);
  opacity: 0;
  transition: opacity 0.18s ease;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: space-between;
  padding: 10px;
}

.uploaded-item:hover .uploaded-item__mask {
  opacity: 1;
}

.img-action-btn {
  border: 1px solid var(--border-strong);
  background: var(--bg);
  color: var(--ink-1);
  font-size: 11.5px;
  font-weight: 600;
  padding: 4px 10px;
  cursor: pointer;
}

.img-order-btns {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: auto;
}

.img-icon-btn {
  width: 26px;
  height: 26px;
  border: 1px solid var(--border-strong);
  background: var(--bg);
  color: var(--ink-1);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.img-icon-btn--danger {
  color: var(--danger);
}

.upload-dropzone {
  aspect-ratio: 1 / 1;
  border: 1px dashed var(--border-strong);
  background: var(--page);
  color: var(--ink-2);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.16s ease, background-color 0.16s ease;
}

.upload-dropzone:hover {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
}

.upload-file-input {
  display: none;
}

.form-row-two {
  display: grid;
  grid-template-columns: minmax(0, 1.6fr) minmax(0, 1fr);
  gap: 16px;
}

.tags-editor {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.selected-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.selected-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  background: var(--accent-soft);
  border: 1px solid rgba(20, 61, 48, 0.25);
  color: var(--accent);
  font-size: 12.5px;
  font-weight: 500;
}

.selected-tag__remove {
  border: none;
  background: transparent;
  color: inherit;
  padding: 0;
  display: inline-flex;
  cursor: pointer;
}

.tag-input-row {
  display: flex;
  gap: 8px;
}

.suggested-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.suggested-tags__label {
  font-size: 12px;
  color: var(--ink-3);
}

.suggest-tag-btn {
  border: 1px solid var(--border);
  background: var(--page);
  color: var(--ink-2);
  padding: 3px 10px;
  font-size: 12px;
  cursor: pointer;
}

.suggest-tag-btn:hover {
  background: var(--panel-2);
  border-color: var(--ink-1);
  color: var(--ink-1);
}

.publish-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  padding-top: 16px;
  border-top: 1px solid var(--border-strong);
}

@media (max-width: 768px) {
  .publish-desk {
    padding: 20px 16px;
  }
  .form-row-two {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
