<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  deleteGoods,
  fetchGoodsList,
  updateGoods,
  updateGoodsStatus
} from '@/api/goods'
import GoodsImageUploader from '@/components/GoodsImageUploader.vue'
import { coverImage, resolveImageUrl, toImageList } from '@/utils/image'

const router = useRouter()

const loading = ref(false)
const keyword = ref('')
const goodsList = ref([])

const editDialogVisible = ref(false)
const editFormRef = ref()
const editLoading = ref(false)
const editForm = reactive({
  id: null,
  goodsName: '',
  description: '',
  price: 0,
  stock: 0,
  images: []
})

// 商品图片画廊（轮播预览）
const galleryVisible = ref(false)
const galleryTitle = ref('')
const galleryImages = ref([])
const galleryActiveIndex = ref(0)
const galleryCarouselRef = ref()

// 与后端保持一致的上限，避免提交超出字段范围的数值
const MAX_PRICE = 99999999.99
const MAX_STOCK = 10000000

const editRules = {
  goodsName: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
  price: [
    { required: true, message: '请输入商品价格', trigger: 'blur' },
    { type: 'number', min: 0.01, max: MAX_PRICE, message: `价格需在 0.01 ~ ${MAX_PRICE} 元之间`, trigger: 'blur' }
  ],
  stock: [
    { required: true, message: '请输入库存数量', trigger: 'blur' },
    { type: 'number', min: 0, max: MAX_STOCK, message: `库存需在 0 ~ ${MAX_STOCK} 件之间`, trigger: 'blur' }
  ]
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

async function loadGoods() {
  loading.value = true
  try {
    const res = await fetchGoodsList(keyword.value)
    goodsList.value = res.data || []
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

async function handleToggleStatus(row) {
  const target = row.status === 1 ? 0 : 1
  const action = target === 1 ? '上架' : '下架'
  try {
    await ElMessageBox.confirm(`确定${action}商品【${row.goodsName}】吗？`, '提示', {
      confirmButtonText: action,
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }

  try {
    await updateGoodsStatus({ id: row.id, status: target })
    ElMessage.success(`${action}成功`)
    await loadGoods()
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

function openEdit(row) {
  editForm.id = row.id
  editForm.goodsName = row.goodsName
  editForm.description = row.description || ''
  editForm.price = Number(row.price)
  editForm.stock = row.stock
  editForm.images = [...toImageList(row.images)]
  editDialogVisible.value = true
}

function openGallery(row) {
  galleryTitle.value = row.goodsName
  galleryImages.value = toImageList(row.images)
  galleryActiveIndex.value = 0
  galleryVisible.value = true
}

function handleGalleryChange(index) {
  galleryActiveIndex.value = index
}

async function handleEdit() {
  const valid = await editFormRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  editLoading.value = true
  try {
    await updateGoods({ ...editForm })
    ElMessage.success('商品修改成功')
    editDialogVisible.value = false
    await loadGoods()
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    editLoading.value = false
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除商品【${row.goodsName}】吗？删除后不可恢复。`, '提示', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }

  try {
    await deleteGoods(row.id)
    ElMessage.success('删除成功')
    await loadGoods()
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

onMounted(loadGoods)
</script>

<template>
  <div class="goods-list">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>商品列表</span>
          <div class="header-actions">
            <el-input
              v-model="keyword"
              placeholder="按商品名称搜索"
              clearable
              class="search-input"
              @keyup.enter="loadGoods"
              @clear="loadGoods"
            />
            <el-button @click="loadGoods">查询</el-button>
            <el-button type="primary" @click="router.push('/goods/publish')">上架商品</el-button>
          </div>
        </div>
      </template>

      <el-table v-loading="loading" :data="goodsList" border stripe>
        <el-table-column prop="id" label="ID" width="60" />
        <el-table-column label="图片" width="90">
          <template #default="{ row }">
            <div class="thumb-cell" @click="openGallery(row)">
              <img
                v-if="coverImage(row.images)"
                :src="resolveImageUrl(coverImage(row.images))"
                class="goods-thumb"
                alt="商品图片"
              />
              <div v-else class="goods-thumb thumb-empty">暂无</div>
              <span v-if="toImageList(row.images).length > 1" class="thumb-count">
                {{ toImageList(row.images).length }}张
              </span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="goodsName" label="商品名称" min-width="150" />
        <el-table-column label="商品描述" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.description || '-' }}</template>
        </el-table-column>
        <el-table-column label="价格" width="110">
          <template #default="{ row }">￥{{ Number(row.price).toFixed(2) }}</template>
        </el-table-column>
        <el-table-column prop="stock" label="库存" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '已上架' : '已下架' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button
              :type="row.status === 1 ? 'warning' : 'success'"
              link
              @click="handleToggleStatus(row)"
            >
              {{ row.status === 1 ? '下架' : '上架' }}
            </el-button>
            <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
            <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无商品，点击右上角「上架商品」新增" :image-size="80" />
        </template>
      </el-table>
    </el-card>

    <el-dialog v-model="editDialogVisible" title="编辑商品" width="620px">
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="90px" @submit.prevent>
        <el-form-item label="商品名称" prop="goodsName">
          <el-input v-model="editForm.goodsName" maxlength="100" show-word-limit />
        </el-form-item>
        <el-form-item label="商品描述" prop="description">
          <el-input
            v-model="editForm.description"
            type="textarea"
            :rows="4"
            placeholder="请输入商品描述（选填），支持换行，最多 1000 字"
            maxlength="1000"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="价格" prop="price">
          <el-input-number v-model="editForm.price" :min="0.01" :max="MAX_PRICE" :precision="2" :step="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="库存" prop="stock">
          <el-input-number v-model="editForm.stock" :min="0" :max="MAX_STOCK" :step="1" controls-position="right" />
        </el-form-item>
        <el-form-item label="商品图片" prop="images">
          <GoodsImageUploader v-model="editForm.images" :limit="9" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="editLoading" @click="handleEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="galleryVisible" :title="`商品图片 - ${galleryTitle}`" width="600px">
      <el-carousel
        v-if="galleryImages.length"
        ref="galleryCarouselRef"
        height="360px"
        :autoplay="galleryImages.length > 1"
        :interval="3000"
        indicator-position="outside"
        arrow="always"
        @change="handleGalleryChange"
      >
        <el-carousel-item v-for="(url, index) in galleryImages" :key="`${index}-${url}`">
          <img :src="resolveImageUrl(url)" class="gallery-image" alt="商品图片" />
        </el-carousel-item>
      </el-carousel>
      <el-empty v-else description="该商品暂无图片" :image-size="80" />

      <div v-if="galleryImages.length > 1" class="gallery-thumbs">
        <img
          v-for="(url, index) in galleryImages"
          :key="`thumb-${index}`"
          :src="resolveImageUrl(url)"
          class="gallery-thumb"
          :class="{ active: index === galleryActiveIndex }"
          alt="商品缩略图"
          @click="galleryCarouselRef?.setActiveItem(index)"
        />
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.goods-list :deep(.el-card) { border: none; border-radius: 8px; }
.goods-list :deep(.el-card__header) { padding: 14px 18px; }
.goods-list :deep(.el-card__body) { padding: 16px 18px 18px; }
.goods-list :deep(.el-table th.el-table__cell) { background: #f7f8fa; color: #606266; }
.goods-list :deep(.el-table td.el-table__cell) { padding: 12px 0; }

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

@media (max-width: 760px) {
  .card-header { align-items: flex-start; }
  .header-actions { width: 100%; }
  .search-input { flex: 1; }
}

.search-input {
  width: 180px;
}

.thumb-cell {
  position: relative;
  width: 56px;
  height: 56px;
  cursor: zoom-in;
}

.goods-thumb {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 4px;
  display: block;
}

.thumb-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #c0c4cc;
  background-color: #f5f7fa;
  border: 1px dashed #dcdfe6;
}

.thumb-count {
  position: absolute;
  right: 2px;
  bottom: 2px;
  padding: 0 4px;
  font-size: 12px;
  line-height: 16px;
  color: #ffffff;
  background-color: rgba(0, 0, 0, 0.55);
  border-radius: 4px;
}

.gallery-image {
  width: 100%;
  height: 100%;
  object-fit: contain;
  background-color: #f5f7fa;
}

.gallery-thumbs {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.gallery-thumb {
  width: 60px;
  height: 60px;
  object-fit: cover;
  border-radius: 4px;
  border: 2px solid transparent;
  cursor: pointer;
  transition: border-color 0.2s;
}

.gallery-thumb.active {
  border-color: #409eff;
}
</style>
