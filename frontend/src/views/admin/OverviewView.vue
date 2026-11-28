<template>
  <div class="admin-overview">
    <div class="overview-toolbar">
      <p class="overview-subtitle">实时聚合社区成员、刊载产出、互动趋势与频道分布</p>
      <button type="button" class="cp-btn" :disabled="loading" @click="loadOverview">
        <el-icon :size="14"><Refresh /></el-icon>
        <span>刷新数据</span>
      </button>
    </div>

    <PageState
      v-if="loading || errorMessage || !overview"
      :loading="loading"
      :error="errorMessage"
      :empty="!loading && !errorMessage && !overview"
      :rows="8"
      empty-title="暂无运营概览数据"
      @retry="loadOverview"
    />

    <template v-else>
      <section class="editorial-kpi-band" aria-label="核心运营指标">
        <div class="kpi-cell">
          <div class="kpi-cell__label">注册成员总数</div>
          <div class="kpi-cell__value num-tabular">{{ overview.kpis?.totalUsers ?? 0 }}</div>
          <div class="kpi-cell__note">社区实名注册账号</div>
        </div>

        <div class="kpi-cell">
          <div class="kpi-cell__label">已发布笔记</div>
          <div class="kpi-cell__value num-tabular">{{ overview.kpis?.publishedNotes ?? 0 }}</div>
          <div class="kpi-cell__note">全站公开可见篇数</div>
        </div>

        <div class="kpi-cell">
          <div class="kpi-cell__label">已下架笔记</div>
          <div class="kpi-cell__value kpi-cell__value--warn num-tabular">{{ overview.kpis?.hiddenNotes ?? 0 }}</div>
          <div class="kpi-cell__note">内容治理屏蔽记录</div>
        </div>

        <div class="kpi-cell">
          <div class="kpi-cell__label">累计社区互动</div>
          <div class="kpi-cell__value num-tabular">{{ overview.kpis?.totalInteractions ?? 0 }}</div>
          <div class="kpi-cell__note">有效点赞与收藏总和</div>
        </div>
      </section>

      <section class="charts-grid">
        <div class="chart-plate chart-plate--wide">
          <div class="chart-plate__head">
            <h2 class="chart-plate__title">近 7 天发帖与互动趋势</h2>
            <span class="chart-plate__meta">每日发布笔记数与互动总量变化</span>
          </div>
          <div ref="trendChartRef" class="chart-canvas" aria-label="近 7 天发帖与互动趋势图"></div>
        </div>

        <div class="chart-plate">
          <div class="chart-plate__head">
            <h2 class="chart-plate__title">各频道笔记占比</h2>
            <span class="chart-plate__meta">已发布笔记在频道间的分布</span>
          </div>
          <div ref="channelChartRef" class="chart-canvas" aria-label="各频道笔记占比图"></div>
        </div>

        <div class="chart-plate chart-plate--full">
          <div class="chart-plate__head">
            <h2 class="chart-plate__title">近 7 天热度榜 Top 5</h2>
            <span class="chart-plate__meta">按热度分由高到低排列（点击柱条可前往详情）</span>
          </div>
          <div ref="hotChartRef" class="chart-canvas chart-canvas--bar" aria-label="热榜 Top 5 柱状图"></div>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup>
import { nextTick, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { Refresh } from '@element-plus/icons-vue'
import { adminApi } from '@/api'
import PageState from '@/components/PageState.vue'

const router = useRouter()

const overview = ref(null)
const loading = ref(true)
const errorMessage = ref('')

const trendChartRef = ref(null)
const channelChartRef = ref(null)
const hotChartRef = ref(null)

let trendChart = null
let channelChart = null
let hotChart = null
let resizeObserver = null

const PALETTE = ['#143D30', '#8C3128', '#3F6B5D', '#7C9289', '#B56A5C', '#99A6A0']

function disposeCharts() {
  trendChart?.dispose()
  channelChart?.dispose()
  hotChart?.dispose()
  trendChart = null
  channelChart = null
  hotChart = null
}

function renderCharts() {
  if (!overview.value) return
  disposeCharts()

  // 1. 近 7 天趋势图
  if (trendChartRef.value) {
    trendChart = echarts.init(trendChartRef.value)
    const trend = overview.value.dailyTrend || []
    trendChart.setOption({
      color: ['#143D30', '#8C3128'],
      tooltip: {
        trigger: 'axis',
        backgroundColor: '#0E1714',
        borderWidth: 0,
        textStyle: { color: '#F4F6F3', fontSize: 12 },
      },
      legend: {
        top: 0,
        right: 0,
        textStyle: { color: '#36403C', fontSize: 12 },
      },
      grid: { left: 40, right: 20, top: 38, bottom: 28 },
      xAxis: {
        type: 'category',
        data: trend.map((d) => String(d.date || '').slice(5)),
        axisLine: { lineStyle: { color: 'rgba(16,24,21,0.20)' } },
        axisLabel: { color: '#5D6964', fontSize: 12 },
      },
      yAxis: {
        type: 'value',
        minInterval: 1,
        splitLine: { lineStyle: { color: 'rgba(16,24,21,0.08)' } },
        axisLabel: { color: '#5D6964', fontSize: 12 },
      },
      series: [
        {
          name: '发布笔记',
          type: 'bar',
          barMaxWidth: 26,
          itemStyle: { borderRadius: [2, 2, 0, 0] },
          data: trend.map((d) => d.publishedCount ?? 0),
        },
        {
          name: '互动数',
          type: 'line',
          smooth: 0.25,
          symbolSize: 7,
          lineStyle: { width: 2.2 },
          areaStyle: { color: 'rgba(140, 49, 40, 0.09)' },
          data: trend.map((d) => d.interactionCount ?? 0),
        },
      ],
    })
  }

  // 2. 各频道笔记占比环形图
  if (channelChartRef.value) {
    channelChart = echarts.init(channelChartRef.value)
    const share = overview.value.channelShare || []
    channelChart.setOption({
      color: PALETTE,
      tooltip: {
        trigger: 'item',
        backgroundColor: '#0E1714',
        borderWidth: 0,
        textStyle: { color: '#F4F6F3', fontSize: 12 },
        formatter: '{b}: {c} 篇 ({d}%)',
      },
      legend: {
        bottom: 0,
        left: 'center',
        itemWidth: 10,
        itemHeight: 10,
        textStyle: { color: '#36403C', fontSize: 12 },
      },
      series: [
        {
          name: '频道分布',
          type: 'pie',
          radius: ['46%', '72%'],
          center: ['50%', '43%'],
          avoidLabelOverlap: true,
          itemStyle: {
            borderRadius: 1,
            borderColor: '#F9FAF8',
            borderWidth: 2,
          },
          label: { show: false },
          data: share.map((c) => ({
            name: c.channelName,
            value: c.noteCount ?? 0,
          })),
        },
      ],
    })
  }

  // 3. 热榜 Top 5 横向柱图
  if (hotChartRef.value) {
    hotChart = echarts.init(hotChartRef.value)
    const top5 = [...(overview.value.hotTop5 || [])].reverse()
    hotChart.setOption({
      color: ['#143D30'],
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        backgroundColor: '#0E1714',
        borderWidth: 0,
        textStyle: { color: '#F4F6F3', fontSize: 12 },
        formatter: (params) => {
          const idx = params?.[0]?.dataIndex ?? 0
          const row = top5[idx]
          if (!row) return ''
          return `${row.title}<br/>热度分：${Number(row.hotScore || 0).toFixed(1)} · 点赞：${row.likeCount ?? 0}`
        },
      },
      grid: { left: 16, right: 36, top: 12, bottom: 20, containLabel: true },
      xAxis: {
        type: 'value',
        splitLine: { lineStyle: { color: 'rgba(16,24,21,0.08)' } },
        axisLabel: { color: '#5D6964', fontSize: 12 },
      },
      yAxis: {
        type: 'category',
        data: top5.map((n) => (n.title?.length > 20 ? `${n.title.slice(0, 20)}...` : n.title)),
        axisLine: { lineStyle: { color: 'rgba(16,24,21,0.20)' } },
        axisLabel: { color: '#101614', fontSize: 12.5 },
      },
      series: [
        {
          name: '热度分',
          type: 'bar',
          barMaxWidth: 20,
          itemStyle: {
            borderRadius: [0, 2, 2, 0],
            color: (params) => (params.dataIndex === top5.length - 1 ? '#8C3128' : '#143D30'),
          },
          label: {
            show: true,
            position: 'right',
            color: '#36403C',
            fontSize: 12,
            formatter: ({ value }) => Number(value).toFixed(1),
          },
          data: top5.map((n) => Number(n.hotScore || 0)),
        },
      ],
    })

    hotChart.on('click', (params) => {
      const target = top5[params.dataIndex]
      if (target?.noteId) {
        router.push(`/notes/${target.noteId}`)
      }
    })
  }
}

async function loadOverview() {
  loading.value = true
  errorMessage.value = ''
  try {
    overview.value = await adminApi.getOverview()
  } catch (err) {
    errorMessage.value = err?.message || '无法加载运营概览数据'
    return
  } finally {
    loading.value = false
  }
  await nextTick()
  renderCharts()
}

function handleResize() {
  trendChart?.resize()
  channelChart?.resize()
  hotChart?.resize()
}

onMounted(() => {
  loadOverview()
  resizeObserver = new ResizeObserver(handleResize)
  resizeObserver.observe(document.body)
})

onUnmounted(() => {
  resizeObserver?.disconnect()
  disposeCharts()
})
</script>

<style scoped>
.admin-overview {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.overview-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.overview-subtitle {
  font-size: 13.5px;
  color: var(--ink-3);
}

/* 《经济学人》式通栏 4 列印刷数据带 */
.editorial-kpi-band {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  background: var(--bg);
  border-top: 2px solid var(--ink-1);
  border-bottom: 1px solid var(--border-strong);
  border-left: 1px solid var(--border);
  border-right: 1px solid var(--border);
}

.kpi-cell {
  padding: 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  border-right: 1px solid var(--border);
}

.kpi-cell:last-child {
  border-right: none;
}

.kpi-cell__label {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--ink-3);
}

.kpi-cell__value {
  font-family: var(--font-display);
  font-size: 34px;
  font-weight: 700;
  line-height: 1.1;
  color: var(--ink-1);
  margin: 2px 0;
}

.kpi-cell__value--warn {
  color: var(--accent-2);
}

.kpi-cell__note {
  font-size: 12px;
  color: var(--ink-3);
}

.charts-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr);
  gap: 18px;
}

.chart-plate {
  background: var(--bg);
  border: 1px solid var(--border-strong);
  border-top: 2px solid var(--ink-1);
  padding: 20px 22px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
}

.chart-plate--full {
  grid-column: 1 / -1;
}

.chart-plate__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.chart-plate__title {
  font-family: var(--font-display);
  font-size: 16.5px;
  font-weight: 700;
  color: var(--ink-1);
}

.chart-plate__meta {
  font-size: 12px;
  color: var(--ink-3);
}

.chart-canvas {
  width: 100%;
  height: 290px;
}

.chart-canvas--bar {
  height: 260px;
}

@media (max-width: 1080px) {
  .editorial-kpi-band {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .kpi-cell:nth-child(2) {
    border-right: none;
  }
  .kpi-cell:nth-child(1),
  .kpi-cell:nth-child(2) {
    border-bottom: 1px solid var(--border);
  }
  .charts-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 560px) {
  .editorial-kpi-band {
    grid-template-columns: minmax(0, 1fr);
  }
  .kpi-cell {
    border-right: none;
    border-bottom: 1px solid var(--border);
  }
  .kpi-cell:last-child {
    border-bottom: none;
  }
}
</style>
