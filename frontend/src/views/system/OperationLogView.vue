<script setup>
import { onMounted, ref } from 'vue'
import { fetchOperationLogs } from '@/api/operationLog'

const loading = ref(false)
const keyword = ref('')
const moduleName = ref('')
const status = ref('')
const logs = ref([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

async function loadLogs() {
  loading.value = true
  try {
    const res = await fetchOperationLogs({
      page: currentPage.value,
      size: pageSize.value,
      keyword: keyword.value,
      module: moduleName.value,
      status: status.value === '' ? undefined : Number(status.value)
    })
    const data = res.data || {}
    logs.value = data.records || []
    total.value = Number(data.total || 0)
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  currentPage.value = 1
  loadLogs()
}

function handlePageChange(page) {
  currentPage.value = page
  loadLogs()
}

function handleSizeChange(size) {
  pageSize.value = size
  currentPage.value = 1
  loadLogs()
}

onMounted(loadLogs)
</script>

<template>
  <div class="operation-log-page">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <div>
            <h2>操作日志</h2>
            <p>查看用户关键写操作、执行状态和耗时</p>
          </div>
          <div class="header-actions">
            <el-input v-model="keyword" clearable placeholder="操作人 / 动作 / 路径" class="keyword-input" @keyup.enter="handleSearch" />
            <el-input v-model="moduleName" clearable placeholder="模块名称" class="module-input" @keyup.enter="handleSearch" />
            <el-select v-model="status" clearable placeholder="执行状态" class="status-select">
              <el-option label="成功" value="1" />
              <el-option label="失败" value="0" />
            </el-select>
            <el-button type="primary" @click="handleSearch">查询</el-button>
          </div>
        </div>
      </template>

      <el-table v-loading="loading" :data="logs" border stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column label="操作人" width="120">
          <template #default="{ row }">{{ row.username || '-' }}</template>
        </el-table-column>
        <el-table-column prop="module" label="模块" width="110" />
        <el-table-column prop="action" label="动作" width="150" />
        <el-table-column prop="method" label="方法" width="70" />
        <el-table-column prop="path" label="请求路径" min-width="220" show-overflow-tooltip />
        <el-table-column label="状态" width="80">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'" effect="plain">
              {{ row.status === 1 ? '成功' : '失败' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="durationMs" label="耗时" width="90">
          <template #default="{ row }">{{ row.durationMs }} ms</template>
        </el-table-column>
        <el-table-column prop="ip" label="IP" width="130" />
        <el-table-column prop="createTime" label="操作时间" width="170">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="结果摘要" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.message || '-' }}</template>
        </el-table-column>
      </el-table>

      <div v-if="total > 0" class="pagination">
        <el-pagination
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          background
          @current-change="handlePageChange"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>
  </div>
</template>

<style scoped>
.operation-log-page :deep(.el-card) { border: none; }
.card-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.card-header h2 { margin: 0 0 4px; font-size: 18px; }
.card-header p { margin: 0; color: #909399; font-size: 12px; }
.header-actions { display: flex; align-items: center; gap: 8px; }
.keyword-input { width: 180px; }
.module-input { width: 120px; }
.status-select { width: 110px; }
.pagination { display: flex; justify-content: flex-end; margin-top: 16px; }
@media (max-width: 900px) {
  .card-header { align-items: flex-start; flex-direction: column; }
  .header-actions { width: 100%; flex-wrap: wrap; }
}
</style>
