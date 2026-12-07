<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteAddress, fetchAddressList, saveAddress } from '@/api/address'

const loading = ref(false)
const addressList = ref([])

const dialogVisible = ref(false)
const saving = ref(false)
const formRef = ref()
const form = reactive({
  id: null,
  receiverName: '',
  receiverPhone: '',
  receiverAddress: '',
  isDefault: false
})

const rules = {
  receiverName: [
    { required: true, message: '请输入收货人姓名', trigger: 'blur' },
    { max: 50, message: '收货人姓名不能超过50字', trigger: 'blur' }
  ],
  receiverPhone: [
    { required: true, message: '请输入收货人手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '请输入正确的11位手机号', trigger: 'blur' }
  ],
  receiverAddress: [
    { required: true, message: '请输入收货地址', trigger: 'blur' },
    { max: 255, message: '收货地址不能超过255字', trigger: 'blur' }
  ]
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

async function loadAddresses() {
  loading.value = true
  try {
    const res = await fetchAddressList()
    addressList.value = res.data || []
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.id = null
  form.receiverName = ''
  form.receiverPhone = ''
  form.receiverAddress = ''
  form.isDefault = addressList.value.length === 0
  dialogVisible.value = true
}

function openEdit(row) {
  form.id = row.id
  form.receiverName = row.receiverName
  form.receiverPhone = row.receiverPhone
  form.receiverAddress = row.receiverAddress
  form.isDefault = row.isDefault === 1
  dialogVisible.value = true
}

async function handleSave() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }
  saving.value = true
  try {
    await saveAddress({ ...form })
    ElMessage.success(form.id ? '地址修改成功' : '地址新增成功')
    dialogVisible.value = false
    await loadAddresses()
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    saving.value = false
  }
}

async function handleSetDefault(row) {
  if (row.isDefault === 1) {
    return
  }
  try {
    await saveAddress({
      id: row.id,
      receiverName: row.receiverName,
      receiverPhone: row.receiverPhone,
      receiverAddress: row.receiverAddress,
      isDefault: true
    })
    ElMessage.success('默认地址已更新')
    await loadAddresses()
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确定删除收货地址【${row.receiverName} ${row.receiverAddress}】吗？`, '提示', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }

  try {
    await deleteAddress(row.id)
    ElMessage.success('删除成功')
    await loadAddresses()
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

onMounted(loadAddresses)
</script>

<template>
  <div class="address-view">
    <el-card shadow="never">
      <template #header>
        <div class="card-header">
          <span>收货地址（共 {{ addressList.length }} 个）</span>
          <el-button type="primary" @click="openCreate">新增地址</el-button>
        </div>
      </template>

      <el-table v-loading="loading" :data="addressList" border stripe>
        <el-table-column prop="receiverName" label="收货人" width="120" />
        <el-table-column prop="receiverPhone" label="手机号" width="140" />
        <el-table-column prop="receiverAddress" label="收货地址" min-width="260" show-overflow-tooltip />
        <el-table-column label="默认" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.isDefault === 1" type="success" effect="plain">默认</el-tag>
            <span v-else class="text-muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link @click="openEdit(row)">编辑</el-button>
            <el-button v-if="row.isDefault !== 1" type="success" link @click="handleSetDefault(row)">设为默认</el-button>
            <el-button type="danger" link @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无收货地址，点击右上角「新增地址」添加" :image-size="80" />
        </template>
      </el-table>
    </el-card>

    <el-dialog v-model="dialogVisible" :title="form.id ? '编辑收货地址' : '新增收货地址'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px" @submit.prevent>
        <el-form-item label="收货人" prop="receiverName">
          <el-input v-model="form.receiverName" maxlength="50" show-word-limit placeholder="请输入收货人姓名" />
        </el-form-item>
        <el-form-item label="手机号" prop="receiverPhone">
          <el-input v-model="form.receiverPhone" maxlength="11" placeholder="请输入11位手机号" />
        </el-form-item>
        <el-form-item label="收货地址" prop="receiverAddress">
          <el-input
            v-model="form.receiverAddress"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请输入省市区与详细地址"
          />
        </el-form-item>
        <el-form-item label="设为默认">
          <el-switch v-model="form.isDefault" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.text-muted {
  color: #c0c4cc;
}
</style>
