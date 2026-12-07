<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { changePassword, createUser, fetchGrantedMenus, fetchUserList, grantMenus } from '@/api/user'
import { fetchAllMenuTree } from '@/api/menu'
import { useUserStore } from '@/store/user'

const router = useRouter()
const userStore = useUserStore()
// 仅超级管理员可见用户列表与菜单授权
const isRoot = computed(() => userStore.isRoot)

const ROLE_TEXT = {
  ROOT: { text: '超级管理员', type: 'danger' },
  ADMIN: { text: '后台用户', type: 'warning' },
  USER: { text: '普通用户', type: 'info' }
}

function roleOf(role) {
  return ROLE_TEXT[role] || { text: role || '-', type: 'info' }
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

// ===== 用户列表（仅超级管理员）=====
const userLoading = ref(false)
const userList = ref([])

async function loadUsers() {
  if (!isRoot.value) {
    return
  }
  userLoading.value = true
  try {
    const res = await fetchUserList()
    userList.value = res.data || []
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    userLoading.value = false
  }
}

// ===== 菜单授权（仅超级管理员）=====
const grantVisible = ref(false)
const grantSaving = ref(false)
const grantLoading = ref(false)
const grantTarget = ref(null)
const grantRole = ref('USER')
const menuTree = ref([])
const menuTreeRef = ref()

// 叶子菜单ID：回填勾选时只勾叶子，父目录由树自动推导半选状态
function leafIdSet(nodes) {
  const ids = new Set()
  const walk = (list) => {
    for (const node of list) {
      if (node.children && node.children.length) {
        walk(node.children)
      } else {
        ids.add(node.id)
      }
    }
  }
  walk(nodes)
  return ids
}

// 商品管理、系统管理默认仅超级管理员可见，勾选保存后才对后台用户开放
function isRootOnlyMenu(menu) {
  const path = menu.path || ''
  return path === '/goods' || path.startsWith('/goods/') || path === '/system' || path.startsWith('/system/')
}

async function openGrant(row) {
  grantTarget.value = row
  grantRole.value = row.role === 'ADMIN' ? 'ADMIN' : 'USER'
  grantVisible.value = true
  grantLoading.value = true
  try {
    if (!menuTree.value.length) {
      const menuRes = await fetchAllMenuTree()
      menuTree.value = menuRes.data || []
    }
    const res = await fetchGrantedMenus(row.id)
    grantRole.value = res.data.role === 'ADMIN' ? 'ADMIN' : 'USER'
    const leaves = leafIdSet(menuTree.value)
    const checkedLeaves = (res.data.menuIds || []).filter((id) => leaves.has(id))
    await nextTick()
    menuTreeRef.value?.setCheckedKeys(checkedLeaves)
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    grantLoading.value = false
  }
}

async function handleGrant() {
  if (!grantTarget.value) {
    return
  }
  grantSaving.value = true
  try {
    // 保存勾选 + 半选的父目录，保证后台菜单树完整
    const menuIds = grantRole.value === 'ADMIN'
      ? [
          ...(menuTreeRef.value?.getCheckedKeys() || []),
          ...(menuTreeRef.value?.getHalfCheckedKeys() || [])
        ]
      : []
    await grantMenus({ userId: grantTarget.value.id, role: grantRole.value, menuIds })
    ElMessage.success(`已更新用户 ${grantTarget.value.username} 的权限`)
    grantVisible.value = false
    await loadUsers()
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    grantSaving.value = false
  }
}

// ===== 修改密码 =====
const passwordFormRef = ref()
const createFormRef = ref()
const passwordLoading = ref(false)
const createLoading = ref(false)

const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const createForm = reactive({
  username: '',
  password: '',
  nickname: '',
  phone: '',
  role: 'USER'
})

const passwordRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于6位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (rule, value, callback) => {
        if (value !== passwordForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

const createRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于6位', trigger: 'blur' }
  ],
  phone: [{ pattern: /^1\d{10}$/, message: '请输入正确的手机号', trigger: 'blur' }]
}

async function handleChangePassword() {
  const valid = await passwordFormRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  passwordLoading.value = true
  try {
    await changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    })
    ElMessage.success('密码修改成功，请重新登录')
    userStore.reset()
    router.replace('/login')
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    passwordLoading.value = false
  }
}

async function handleCreateUser() {
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  createLoading.value = true
  try {
    await createUser({ ...createForm })
    ElMessage.success(`账户 ${createForm.username} 创建成功`)
    createFormRef.value.resetFields()
    createForm.role = 'USER'
    await loadUsers()
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    createLoading.value = false
  }
}

onMounted(loadUsers)
</script>

<template>
  <div class="user-manage">
    <el-card v-if="isRoot" shadow="never" class="user-list-card">
      <template #header>
        <div class="card-header">
          <span>用户与权限（共 {{ userList.length }} 个）</span>
          <el-button link type="primary" @click="loadUsers">刷新</el-button>
        </div>
      </template>

      <el-table v-loading="userLoading" :data="userList" border stripe>
        <el-table-column prop="id" label="ID" width="70" />
        <el-table-column prop="username" label="用户名" min-width="120" />
        <el-table-column prop="nickname" label="昵称" min-width="110">
          <template #default="{ row }">{{ row.nickname || '-' }}</template>
        </el-table-column>
        <el-table-column prop="phone" label="手机号" width="130">
          <template #default="{ row }">{{ row.phone || '-' }}</template>
        </el-table-column>
        <el-table-column label="角色" width="120">
          <template #default="{ row }">
            <el-tag :type="roleOf(row.role).type" effect="plain">{{ roleOf(row.role).text }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="165">
          <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.role !== 'ROOT'" type="primary" link @click="openGrant(row)">
              授权菜单
            </el-button>
            <span v-else class="text-muted">全部权限</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无用户" :image-size="80" />
        </template>
      </el-table>
    </el-card>

    <div class="form-row">
      <el-card shadow="never" class="form-card">
        <template #header>修改密码</template>
        <el-form
          ref="passwordFormRef"
          :model="passwordForm"
          :rules="passwordRules"
          label-width="90px"
          @submit.prevent
        >
          <el-form-item label="原密码" prop="oldPassword">
            <el-input v-model="passwordForm.oldPassword" type="password" show-password placeholder="请输入原密码" />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="至少6位" />
          </el-form-item>
          <el-form-item label="确认密码" prop="confirmPassword">
            <el-input v-model="passwordForm.confirmPassword" type="password" show-password placeholder="请再次输入新密码" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="passwordLoading" @click="handleChangePassword">确认修改</el-button>
          </el-form-item>
        </el-form>
        <p class="tip">密码修改成功后当前登录态会失效，需要重新登录。</p>
      </el-card>

      <el-card shadow="never" class="form-card">
        <template #header>创建账户</template>
        <el-form
          ref="createFormRef"
          :model="createForm"
          :rules="createRules"
          label-width="90px"
          @submit.prevent
        >
          <el-form-item label="用户名" prop="username">
            <el-input v-model="createForm.username" placeholder="登录用户名，创建后不可重复" clearable />
          </el-form-item>
          <el-form-item label="初始密码" prop="password">
            <el-input v-model="createForm.password" type="password" show-password placeholder="至少6位" />
          </el-form-item>
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="createForm.nickname" placeholder="选填" clearable />
          </el-form-item>
          <el-form-item label="手机号" prop="phone">
            <el-input v-model="createForm.phone" placeholder="选填" clearable />
          </el-form-item>
          <el-form-item label="角色">
            <el-radio-group v-model="createForm.role">
              <el-radio value="USER">普通用户（只看下单）</el-radio>
              <el-radio value="ADMIN" :disabled="!isRoot">后台用户（授权菜单）</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="createLoading" @click="handleCreateUser">创建账户</el-button>
          </el-form-item>
        </el-form>
        <p class="tip">新账户密码将使用 BCrypt 加密后存储；后台用户在「授权菜单」中配置可见功能。</p>
      </el-card>
    </div>

    <el-dialog
      v-model="grantVisible"
      :title="`权限配置${grantTarget ? ' - ' + grantTarget.username : ''}`"
      width="520px"
    >
      <el-form label-width="90px" @submit.prevent>
        <el-form-item label="角色">
          <el-radio-group v-model="grantRole">
            <el-radio value="ADMIN">后台用户</el-radio>
            <el-radio value="USER">普通用户</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="grantRole === 'ADMIN'" label="后台菜单">
          <div v-loading="grantLoading" class="menu-tree-box">
            <el-tree
              ref="menuTreeRef"
              :data="menuTree"
              :props="{ label: 'menuName', children: 'children' }"
              node-key="id"
              show-checkbox
              default-expand-all
            >
              <template #default="{ data }">
                <span class="menu-node">
                  <span>{{ data.menuName }}</span>
                  <el-tag v-if="isRootOnlyMenu(data)" size="small" type="danger" effect="plain">默认仅 root</el-tag>
                </span>
              </template>
            </el-tree>
          </div>
        </el-form-item>
      </el-form>
      <p class="tip">
        普通用户仅可见下单、订单列表、收货地址；商品管理、系统管理默认仅超级管理员可见，勾选保存后才对后台用户开放；首页默认可见。
      </p>
      <template #footer>
        <el-button @click="grantVisible = false">取消</el-button>
        <el-button type="primary" :loading="grantSaving" @click="handleGrant">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.user-manage {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.user-list-card {
  width: 100%;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.form-row {
  display: flex;
  gap: 20px;
  flex-wrap: wrap;
}

.form-card {
  flex: 1;
  min-width: 360px;
}

.form-card .tip {
  margin: 0;
  font-size: 13px;
  color: #909399;
}

.text-muted {
  color: #c0c4cc;
}

.menu-tree-box {
  width: 100%;
  max-height: 320px;
  padding: 8px 12px;
  overflow-y: auto;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
}

.menu-node {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
</style>
