<script setup>
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/store/user'
import { confirmPasswordReset, registerGoods, sendPasswordResetCode, sendRegisterEmailCode } from '@/api/auth'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const formRef = ref()
const loading = ref(false)

const activeMode = ref('login')
const resetCountdown = ref(0)
let resetTimer = null

const form = reactive({
  username: '',
  phone: '',
  email: '',
  registerEmailCode: '',
  registerUsername: '',
  resetEmail: '',
  nickname: '',
  password: '',
  confirmPassword: '',
  resetCode: '',
  resetPassword: '',
  resetConfirmPassword: ''
})

const phoneRule = {
  pattern: /^1[3-9]\d{9}$/,
  message: '请输入有效的11位手机号',
  trigger: 'blur'
}

const rules = computed(() => activeMode.value === 'forgot'
  ? {
      resetEmail: [{ required: true, message: '请输入邮箱', trigger: 'blur' }, { type: 'email', message: '请输入有效的邮箱地址', trigger: 'blur' }],
      resetCode: [{ required: true, message: '请输入验证码', trigger: 'blur' }, { pattern: /^\d{6}$/, message: '验证码为6位数字', trigger: 'blur' }],
      resetPassword: [{ required: true, message: '请输入新密码', trigger: 'blur' }, { min: 6, max: 32, message: '密码长度需为6到32位', trigger: 'blur' }],
      resetConfirmPassword: [{
        validator: (rule, value, callback) => value === form.resetPassword ? callback() : callback(new Error('两次密码不一致')),
        trigger: 'blur'
      }]
    }
  : activeMode.value === 'login'
  ? {
      username: [{ required: true, message: '请输入用户名、手机号或昵称', trigger: 'blur' }],
      password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
    }
  : {
      registerUsername: [{ required: true, message: '请输入用户名', trigger: 'blur' }, { pattern: /^[A-Za-z0-9_\u4e00-\u9fa5]{2,20}$/, message: '用户名需为2到20位', trigger: 'blur' }],
      email: [{ required: true, message: '请输入邮箱', trigger: 'blur' }, { type: 'email', message: '请输入有效的邮箱地址', trigger: 'blur' }],
      registerEmailCode: [{ required: true, message: '请输入邮箱验证码', trigger: 'blur' }, { pattern: /^\d{6}$/, message: '验证码为6位数字', trigger: 'blur' }],
      phone: [{ pattern: /^1[3-9]\d{9}$/, message: '请输入有效的11位手机号', trigger: 'blur' }],
      nickname: [{ max: 20, message: '昵称最多20个字符', trigger: 'blur' }],
      password: [{ required: true, message: '请输入密码', trigger: 'blur' }, { min: 6, max: 32, message: '密码长度需为6到32位', trigger: 'blur' }],
      confirmPassword: [{
        validator: (rule, value, callback) => value === form.password ? callback() : callback(new Error('两次密码不一致')),
        trigger: 'blur'
      }]
    })

function startResetCountdown() {
  resetCountdown.value = 60
  resetTimer = setInterval(() => {
    resetCountdown.value -= 1
    if (resetCountdown.value <= 0) {
      clearInterval(resetTimer)
      resetTimer = null
    }
  }, 1000)
}

async function sendRegisterCode() {
  if (!form.email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email)) {
    ElMessage.warning('请输入有效的邮箱地址')
    return
  }
  if (resetCountdown.value > 0) return
  try {
    await sendRegisterEmailCode({ email: form.email })
    ElMessage.success('验证码已发送到邮箱')
    startResetCountdown()
  } catch {}
}

async function sendResetCode() {
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.resetEmail || '')) {
    ElMessage.warning('请输入有效的邮箱地址')
    return
  }
  if (resetCountdown.value > 0) return

  try {
    await sendPasswordResetCode({ email: form.resetEmail })
    ElMessage.success('验证码已发送')
    startResetCountdown()
  } catch {
    // 错误提示已由请求拦截器统一处理
  }
}

async function handleSubmit() {
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) {
    return
  }

  loading.value = true
  try {
    if (activeMode.value === 'forgot') {
      await confirmPasswordReset({
        email: form.resetEmail,
        code: form.resetCode,
        password: form.resetPassword
      })
      ElMessage.success('密码重置成功，请重新登录')
      activeMode.value = 'login'
      form.username = form.resetEmail
      form.password = ''
      form.resetCode = ''
      form.resetPassword = ''
      form.resetConfirmPassword = ''
      return
    }

    if (activeMode.value === 'register') {
      await registerGoods({
        username: form.registerUsername,
        email: form.email,
        code: form.registerEmailCode,
        phone: form.phone,
        nickname: form.nickname,
        password: form.password
      })
      ElMessage.success('注册成功，正在登录')
      await userStore.login({ username: form.registerUsername, password: form.password })
    } else {
      await userStore.login({ username: form.username.trim(), password: form.password })
      ElMessage.success('登录成功')
    }
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
      ? route.query.redirect
      : ''
    // 普通用户登录后直接进下单页，后台用户/超级管理员进首页
    router.replace(redirect || (userStore.isOrderOnly ? '/order/create' : '/dashboard'))
  } catch {
    // 错误提示已由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}
onBeforeUnmount(() => {
  if (resetTimer) clearInterval(resetTimer)
})
</script>

<template>
  <div class="login-page">
    <el-card class="login-card" shadow="always">
      <div class="login-header">
        <h2>交易系统</h2>
        <p>{{ activeMode === 'login' ? '登录后进入商城与休闲功能' : activeMode === 'register' ? '使用邮箱验证码注册普通用户账号' : '通过邮箱验证码重置密码' }}</p>
      </div>

      <el-segmented v-model="activeMode" block :options="[
        { label: '账号登录', value: 'login' },
        { label: '邮箱注册', value: 'register' },
        { label: '忘记密码', value: 'forgot' }
      ]" class="mode-switch" />

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-form-item v-if="activeMode === 'login'" label="用户名 / 手机号 / 昵称" prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入用户名、手机号或昵称"
            size="large"
            clearable
            @keyup.enter="handleSubmit"
          />
        </el-form-item>
        <template v-if="activeMode === 'register'">
          <el-form-item label="用户名" prop="registerUsername">
            <el-input v-model="form.registerUsername" placeholder="请输入登录用户名" size="large" maxlength="20" clearable />
          </el-form-item>
          <el-form-item label="邮箱" prop="email">
            <div class="reset-email-row">
              <el-input v-model="form.email" placeholder="请输入邮箱地址" size="large" maxlength="100" clearable />
              <el-button size="large" :disabled="resetCountdown > 0" @click="sendRegisterCode">
                {{ resetCountdown > 0 ? `${resetCountdown}秒后重发` : '发送验证码' }}
              </el-button>
            </div>
          </el-form-item>
          <el-form-item label="邮箱验证码" prop="registerEmailCode">
            <el-input v-model="form.registerEmailCode" placeholder="请输入6位邮箱验证码" size="large" maxlength="6" clearable />
          </el-form-item>
          <el-form-item label="手机号（选填）" prop="phone">
            <el-input v-model="form.phone" placeholder="请输入11位手机号" size="large" maxlength="11" clearable />
          </el-form-item>
          <el-form-item label="昵称" prop="nickname">
            <el-input v-model="form.nickname" placeholder="选填，昵称" size="large" maxlength="20" clearable />
          </el-form-item>
        </template>

        <template v-if="activeMode === 'forgot'">
          <el-form-item label="邮箱" prop="resetEmail">
            <div class="reset-email-row">
              <el-input v-model="form.resetEmail" placeholder="请输入注册邮箱" size="large" maxlength="100" clearable />
              <el-button size="large" :disabled="resetCountdown > 0" @click="sendResetCode">
                {{ resetCountdown > 0 ? `${resetCountdown}秒后重发` : '发送验证码' }}
              </el-button>
            </div>
          </el-form-item>
          <el-form-item label="验证码" prop="resetCode">
            <el-input v-model="form.resetCode" placeholder="请输入6位验证码" size="large" maxlength="6" clearable />
          </el-form-item>
          <el-form-item label="新密码" prop="resetPassword">
            <el-input v-model="form.resetPassword" type="password" placeholder="请输入新密码" size="large" show-password />
          </el-form-item>
          <el-form-item label="确认新密码" prop="resetConfirmPassword">
            <el-input v-model="form.resetConfirmPassword" type="password" placeholder="请再次输入新密码" size="large" show-password />
          </el-form-item>
        </template>

        <el-form-item v-if="activeMode !== 'forgot'" label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="请输入密码"
            size="large"
            show-password
            @keyup.enter="handleSubmit"
          />
        </el-form-item>
        <el-form-item v-if="activeMode === 'register'" label="确认密码" prop="confirmPassword">
          <el-input v-model="form.confirmPassword" type="password" placeholder="请再次输入密码" size="large" show-password />
        </el-form-item>

        <el-button
          class="login-button"
          type="primary"
          size="large"
          :loading="loading"
          @click="handleSubmit"
        >
          {{ activeMode === 'login' ? '登 录' : activeMode === 'register' ? '注 册' : '重置密码' }}
        </el-button>
      </el-form>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  background: linear-gradient(135deg, #1f2d3d 0%, #2f4b6e 55%, #3a6186 100%);
}

.login-card {
  width: 400px;
  border-radius: 12px;
}

.login-header {
  margin-bottom: 20px;
  text-align: center;
}

.login-header h2 {
  margin: 0 0 8px;
  font-size: 22px;
  color: #303133;
}

.login-header p {
  margin: 0;
  font-size: 13px;
  color: #909399;
}

.mode-switch { margin-bottom: 18px; }

.reset-email-row { display: grid; grid-template-columns: 1fr 112px; gap: 8px; width: 100%; }

.login-button {
  width: 100%;
  margin-top: 8px;
}
</style>
