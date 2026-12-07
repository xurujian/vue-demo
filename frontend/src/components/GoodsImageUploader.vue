<script setup>
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { ArrowLeft, ArrowRight, Delete, Plus, Star, ZoomIn } from '@element-plus/icons-vue'
import { uploadGoodsImage } from '@/api/file'
import { resolveImageUrl } from '@/utils/image'

const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  limit: { type: Number, default: 9 }
})

const emit = defineEmits(['update:modelValue'])

const localImages = ref([...(props.modelValue || [])])
const uploadingCount = ref(0)
const previewVisible = ref(false)
const previewIndex = ref(0)

// 外部重置表单时同步内部列表
watch(
  () => props.modelValue,
  (value) => {
    const next = value || []
    if (JSON.stringify(next) !== JSON.stringify(localImages.value)) {
      localImages.value = [...next]
    }
  },
  { deep: true }
)

function commit(next) {
  localImages.value = next
  emit('update:modelValue', [...next])
}

function beforeUpload(file) {
  if (!/^image\/(jpeg|png|gif|webp|bmp)$/.test(file.type)) {
    ElMessage.warning('仅支持 jpg、png、gif、webp、bmp 格式的图片')
    return false
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning('单张图片不能超过 10MB')
    return false
  }
  return true
}

async function handleUpload(options) {
  if (localImages.value.length >= props.limit) {
    ElMessage.warning(`最多上传 ${props.limit} 张图片`)
    options.onError(new Error('已达到图片数量上限'))
    return
  }
  uploadingCount.value += 1
  try {
    const res = await uploadGoodsImage(options.file)
    commit([...localImages.value, res.data].slice(0, props.limit))
    options.onSuccess(res)
  } catch (error) {
    options.onError(error)
  } finally {
    uploadingCount.value -= 1
  }
}

function handleRemove(index) {
  const next = [...localImages.value]
  next.splice(index, 1)
  commit(next)
}

function moveImage(index, offset) {
  const target = index + offset
  if (target < 0 || target >= localImages.value.length) {
    return
  }
  const next = [...localImages.value]
  ;[next[index], next[target]] = [next[target], next[index]]
  commit(next)
}

function setCover(index) {
  if (index === 0) {
    return
  }
  const next = [...localImages.value]
  const [cover] = next.splice(index, 1)
  next.unshift(cover)
  commit(next)
}

function openPreview(index) {
  previewIndex.value = index
  previewVisible.value = true
}
</script>

<template>
  <div class="goods-image-uploader">
    <div class="image-grid">
      <div v-for="(url, index) in localImages" :key="`${index}-${url}`" class="image-item">
        <img :src="resolveImageUrl(url)" class="image-thumb" alt="商品图片" @click="openPreview(index)" />
        <span v-if="index === 0" class="cover-badge">封面</span>
        <div class="image-mask">
          <el-tooltip content="预览" placement="top">
            <el-button circle size="small" @click="openPreview(index)">
              <el-icon><ZoomIn /></el-icon>
            </el-button>
          </el-tooltip>
          <el-tooltip content="左移" placement="top">
            <el-button circle size="small" :disabled="index === 0" @click="moveImage(index, -1)">
              <el-icon><ArrowLeft /></el-icon>
            </el-button>
          </el-tooltip>
          <el-tooltip content="右移" placement="top">
            <el-button circle size="small" :disabled="index === localImages.length - 1" @click="moveImage(index, 1)">
              <el-icon><ArrowRight /></el-icon>
            </el-button>
          </el-tooltip>
          <el-tooltip content="设为封面" placement="top">
            <el-button circle size="small" :disabled="index === 0" @click="setCover(index)">
              <el-icon><Star /></el-icon>
            </el-button>
          </el-tooltip>
          <el-tooltip content="删除" placement="top">
            <el-button circle size="small" type="danger" @click="handleRemove(index)">
              <el-icon><Delete /></el-icon>
            </el-button>
          </el-tooltip>
        </div>
      </div>

      <el-upload
        v-if="localImages.length < limit"
        class="upload-entry"
        :show-file-list="false"
        :http-request="handleUpload"
        :before-upload="beforeUpload"
        accept="image/jpeg,image/png,image/gif,image/webp,image/bmp"
        multiple
      >
        <div v-loading="uploadingCount > 0" class="upload-trigger">
          <el-icon v-if="uploadingCount === 0"><Plus /></el-icon>
        </div>
      </el-upload>
    </div>

    <p class="uploader-tip">
      支持 jpg/png/gif/webp/bmp，单张不超过 10MB，最多 {{ limit }} 张；第一张为封面，展示端按顺序轮播。
    </p>

    <el-image-viewer
      v-if="previewVisible"
      :url-list="localImages.map(resolveImageUrl)"
      :initial-index="previewIndex"
      @close="previewVisible = false"
    />
  </div>
</template>

<style scoped>
.goods-image-uploader {
  width: 100%;
}

.image-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.image-item,
.upload-trigger {
  position: relative;
  width: 96px;
  height: 96px;
  border-radius: 6px;
  overflow: hidden;
  border: 1px dashed #dcdfe6;
  background-color: #fafafa;
}

.image-thumb {
  width: 100%;
  height: 100%;
  object-fit: cover;
  cursor: zoom-in;
  display: block;
}

.cover-badge {
  position: absolute;
  left: 0;
  top: 0;
  padding: 1px 6px;
  font-size: 12px;
  color: #ffffff;
  background-color: rgba(64, 158, 255, 0.9);
  border-bottom-right-radius: 6px;
}

.image-mask {
  position: absolute;
  inset: 0;
  display: flex;
  flex-wrap: wrap;
  align-content: center;
  justify-content: center;
  gap: 4px;
  padding: 4px;
  background-color: rgba(0, 0, 0, 0.5);
  opacity: 0;
  transition: opacity 0.2s;
}

.image-item:hover .image-mask {
  opacity: 1;
}

.image-mask .el-button {
  width: 24px;
  height: 24px;
  margin: 0;
  padding: 0;
}

.upload-entry :deep(.el-upload) {
  width: 100%;
  height: 100%;
}

.upload-trigger {
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  font-size: 24px;
  color: #8c939d;
  transition: border-color 0.2s, color 0.2s;
}

.upload-trigger:hover {
  border-color: #409eff;
  color: #409eff;
}

.uploader-tip {
  margin: 8px 0 0;
  font-size: 12px;
  line-height: 1.6;
  color: #909399;
}
</style>
