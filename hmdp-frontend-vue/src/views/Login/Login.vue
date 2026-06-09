<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showSuccessToast, showToast } from 'vant'
import { sendCode } from '@/api/user'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const form = reactive({ phone: '13800138000', code: '123456' })
const loading = ref(false)
const countdown = ref(0)
const canSend = computed(() => /^1\d{10}$/.test(form.phone) && countdown.value === 0)

const requestCode = async () => {
  if (!canSend.value) return showToast('请输入正确手机号')
  try {
    await sendCode(form.phone)
    showSuccessToast('验证码已生成，请在后端控制台或 Redis 中查看')
  } catch {
    showToast('验证码发送失败，请确认后端和 Redis 已启动')
    return
  }
  countdown.value = 60
  const timer = window.setInterval(() => {
    countdown.value--
    if (countdown.value <= 0) window.clearInterval(timer)
  }, 1000)
}

const submit = async () => {
  if (!/^1\d{10}$/.test(form.phone) || !form.code) return showToast('请完整填写登录信息')
  loading.value = true
  try {
    await userStore.login(form)
    showSuccessToast('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.replace(redirect)
  } catch (error) {
    const message = error instanceof Error ? error.message : '登录失败，请检查手机号和验证码'
    showToast(message)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <main class="login-page">
    <div class="login-visual">
      <div class="brand-mark">
        <img src="@/assets/brand.svg" alt="黑马点评" />
      </div>
      <p class="eyebrow">LOCAL LIFE GUIDE</p>
      <h1>发现城市的<br /><span>烟火与惊喜</span></h1>
      <p class="subtitle">吃喝玩乐，一站式探索身边好去处</p>
      <div class="visual-dots"><i /><i /><i /></div>
    </div>

    <section class="login-panel">
      <div class="panel-heading">
        <h2>手机号登录</h2>
        <span>未注册手机号将自动创建账号</span>
      </div>
      <van-field
        v-model="form.phone"
        type="tel"
        maxlength="11"
        label="+86"
        placeholder="请输入手机号"
        clearable
      />
      <van-field
        v-model="form.code"
        type="digit"
        maxlength="6"
        placeholder="请输入验证码"
        clearable
      >
        <template #button>
          <button class="code-button" :disabled="!canSend" @click="requestCode">
            {{ countdown ? `${countdown}s` : '获取验证码' }}
          </button>
        </template>
      </van-field>
      <van-button block round type="primary" size="large" :loading="loading" @click="submit">
        登录并开始探索
      </van-button>
      <p class="agreement">
        登录即代表同意《用户协议》和《隐私政策》
      </p>
    </section>
  </main>
</template>

<style scoped lang="scss">
.login-page {
  min-height: 100vh;
  overflow: hidden;
  background: #fff;

  .login-visual {
    position: relative;
    min-height: 390px;
    padding: 46px 30px;
    color: #fff;
    overflow: hidden;
    background:
      radial-gradient(circle at 85% 25%, rgb(255 209 102 / 48%), transparent 24%),
      linear-gradient(145deg, #ff7a45 0%, #ff4e2e 54%, #ee3523 100%);
    border-radius: 0 0 38px 38px;

    &::after {
      position: absolute;
      right: -52px;
      bottom: -78px;
      width: 250px;
      height: 250px;
      content: '';
      border: 44px solid rgb(255 255 255 / 10%);
      border-radius: 50%;
    }
  }

  .brand-mark {
    width: 54px;
    height: 54px;
    padding: 7px;
    background: #fff;
    border-radius: 18px;
    box-shadow: 0 10px 30px rgb(144 25 9 / 24%);

    img {
      width: 100%;
    }
  }

  .eyebrow {
    margin: 42px 0 10px;
    font-size: 11px;
    font-weight: 700;
    letter-spacing: 3px;
    opacity: 0.72;
  }

  h1 {
    margin: 0;
    font-size: 36px;
    line-height: 1.24;
    letter-spacing: -1px;

    span {
      color: #ffe29a;
    }
  }

  .subtitle {
    margin-top: 16px;
    font-size: 14px;
    opacity: 0.86;
  }

  .visual-dots {
    display: flex;
    gap: 7px;
    margin-top: 28px;

    i {
      width: 6px;
      height: 6px;
      background: rgb(255 255 255 / 45%);
      border-radius: 50%;

      &:first-child {
        width: 22px;
        background: #fff;
        border-radius: 4px;
      }
    }
  }

  .login-panel {
    margin: -24px 18px 0;
    padding: 25px 20px 20px;
    background: #fff;
    border-radius: 22px;
    box-shadow: 0 15px 45px rgb(62 42 35 / 11%);
    transform: translateY(0);
  }

  .panel-heading {
    margin-bottom: 18px;

    h2 {
      margin: 0 0 6px;
      font-size: 23px;
    }

    span {
      color: #999;
      font-size: 12px;
    }
  }

  :deep(.van-field) {
    margin-bottom: 14px;
    padding: 15px 14px;
    background: #f7f7f7;
    border-radius: 12px;

    &::after {
      display: none;
    }
  }

  .code-button {
    padding: 3px 0 3px 12px;
    color: #ff5a36;
    background: transparent;
    border: 0;
    border-left: 1px solid #ddd;

    &:disabled {
      color: #aaa;
    }
  }

  .agreement {
    margin: 14px 0 0;
    color: #aaa;
    font-size: 11px;
    text-align: center;
  }
}
</style>
