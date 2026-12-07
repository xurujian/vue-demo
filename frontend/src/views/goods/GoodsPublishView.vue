<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { addGoods } from '@/api/goods'
import GoodsImageUploader from '@/components/GoodsImageUploader.vue'

const router = useRouter()

const formRef = ref()
const loading = ref(false)

const form = reactive({
  goodsName: '',
  description: '',
  price: 9.9,
  stock: 100,
  images: []
})

// 与后端保持一致的上限，避免提交超出字段范围的数值
const MAX_PRICE = 99999999.99
const MAX_STOCK = 10000000

const rules = {
  goodsName: [{ required: true, message: '请输入商品名称', trigger: 'blur' }],
  price: [
    { required: true, message: '请输入商品价格', trigger: 'blur' },
    { type: 'number', min: 0.01, max: MAX_PRICE, message: `价格需在 0.01 ~ ${MAX_PRICE} 元之间`, trigger: 'blur' }
  ],
  stock: [
    { required: true, message: '请输入库存', trigger: 'blur' },
    { type: 'number', min: 0, max: MAX_STOCK, message: `库存需在 0 ~ ${MAX_STOCK} 件之间`, trigger: 'blur' }
  ]
}

async function handleSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  loading.value = true
  try {
    await addGoods({ ...form })
    ElMessage.success(`商品【${form.goodsName}】上架成功`)
    router.push('/goods/list')
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

function handleReset() {
  formRef.value.resetFields()
}
</script>

<template>
  <div class="goods-publish">
    <el-card shadow="never" class="form-card">
      <template #header>
        <div class="card-header">
          <span>商品上架</span>
          <el-button link type="primary" @click="router.push('/goods/list')">返回商品列表</el-button>
        </div>
      </template>

      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px" class="publish-form" @submit.prevent>
        <el-form-item label="商品名称" prop="goodsName">
          <el-input v-model="form.goodsName" placeholder="请输入商品名称" maxlength="100" show-word-limit clearable />
        </el-form-item>
        <el-form-item label="商品描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="4"
            placeholder="请输入商品描述（选填），支持换行，最多 1000 字"
            maxlength="1000"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="商品价格" prop="price">
          <el-input-number v-model="form.price" :min="0.01" :max="MAX_PRICE" :precision="2" :step="1" controls-position="right" />
          <span class="unit">元</span>
        </el-form-item>
        <el-form-item label="上架库存" prop="stock">
          <el-input-number v-model="form.stock" :min="0" :max="MAX_STOCK" :step="1" controls-position="right" />
          <span class="unit">件</span>
        </el-form-item>
        <el-form-item label="商品图片" prop="images">
          <GoodsImageUploader v-model="form.images" :limit="9" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="handleSubmit">立即上架</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <p class="tip">商品提交后默认处于「已上架」状态，可在商品列表中下架、编辑或删除。</p>
    </el-card>
  </div>
</template>

<style scoped>
.form-card {
  max-width: 720px;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.publish-form {
  max-width: 640px;
}

.unit {
  margin-left: 8px;
  color: #909399;
}

.tip {
  margin: 8px 0 0;
  font-size: 13px;
  color: #909399;
}
</style>
