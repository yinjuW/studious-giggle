<template>
  <div class="payment-page">
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><CreditCard /></el-icon>
        订单支付
      </h2>
      
      <!-- 订单信息 -->
      <div class="order-section">
        <h3 class="section-title">订单信息</h3>
        <el-form :model="paymentForm" label-width="100px" class="payment-form">
          <el-form-item label="订单ID">
            <el-input 
              v-model="paymentForm.orderId" 
              placeholder="请输入订单ID"
              style="width: 250px"
            />
            <el-button 
              type="primary" 
              link 
              @click="queryOrder" 
              :loading="queryLoading"
              style="margin-left: 10px"
            >
              查询订单
            </el-button>
          </el-form-item>
        </el-form>
        
        <!-- 订单详情展示 -->
        <div v-if="orderDetail" class="order-detail">
          <el-alert
            v-if="countdownText"
            :title="`支付倒计时：${countdownText}`"
            type="warning"
            :closable="false"
            style="margin-bottom: 12px"
          />
          <el-descriptions :column="2" border>
            <el-descriptions-item label="订单ID">{{ orderDetail.id }}</el-descriptions-item>
            <el-descriptions-item label="订单状态">
              <el-tag :type="getStatusType(orderDetail.status)">
                {{ getStatusText(orderDetail.status) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="航班ID">{{ orderDetail.flightId }}</el-descriptions-item>
            <el-descriptions-item label="座位号">{{ orderDetail.seatNo }}</el-descriptions-item>
            <el-descriptions-item label="订单金额">
              <span class="price">¥{{ orderDetail.amount || orderDetail.price || '-' }}</span>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ orderDetail.createTime || '-' }}</el-descriptions-item>
            <el-descriptions-item label="支付截止">{{ orderDetail.expireTime || '-' }}</el-descriptions-item>
          </el-descriptions>
        </div>
      </div>
      
      <el-divider />
      
      <!-- 支付操作 -->
      <div class="pay-section">
        <h3 class="section-title">支付确认</h3>
        
        <el-alert 
          v-if="orderDetail && orderDetail.status === 'PAID'"
          title="该订单已支付完成"
          type="success"
          show-icon
          :closable="false"
          style="margin-bottom: 20px"
        />
        
        <el-form :model="paymentForm" label-width="100px" class="payment-form">
          <el-form-item label="支付方式">
            <el-radio-group v-model="paymentForm.payType">
              <el-radio value="WECHAT">微信</el-radio>
              <el-radio value="ALIPAY">支付宝</el-radio>
              <el-radio value="BANK_CARD">银行卡</el-radio>
            </el-radio-group>
          </el-form-item>

          <el-form-item label="支付编号">
            <el-input 
              v-model="paymentForm.paymentNo" 
              placeholder="请输入支付编号，如 PAY202604220001"
              style="width: 300px"
            />
            <span class="form-tip">相同支付编号重复提交将触发幂等校验</span>
          </el-form-item>
          
          <el-form-item label="支付结果">
            <el-radio-group v-model="paymentForm.success">
              <el-radio :value="true">支付成功</el-radio>
              <el-radio :value="false">支付失败</el-radio>
            </el-radio-group>
          </el-form-item>
          
          <el-form-item>
            <el-button 
              type="primary" 
              size="large"
              :loading="payLoading"
              :disabled="!canPay"
              @click="handlePay"
            >
              <el-icon><Wallet /></el-icon>
              确认支付
            </el-button>
          </el-form-item>
        </el-form>
      </div>
      
      <!-- 支付结果 -->
      <div v-if="payResult" class="pay-result">
        <el-result 
          :icon="payResult.success ? 'success' : 'error'" 
          :title="payResult.success ? '支付成功' : '支付失败'"
        >
          <template #sub-title>
            <p>{{ payResult.msg }}</p>
          </template>
          <template #extra>
            <el-button v-if="payResult.success" type="primary" @click="goToCheckin">
              去值机
            </el-button>
            <el-button @click="goToOrders">查看订单</el-button>
          </template>
        </el-result>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
// 图标已在 main.js 全局注册，无需局部导入
import { paymentApi, orderApi } from '@/api'
import { useOrderStore } from '@/stores/order'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'

const router = useRouter()
const orderStore = useOrderStore()

const queryLoading = ref(false)
const payLoading = ref(false)
const orderDetail = ref(null)
const payResult = ref(null)
const countdownText = ref('')
let countdownTimer = null

const paymentForm = reactive({
  orderId: '',
  paymentNo: buildPaymentNo(),
  payType: 'ALIPAY',
  success: true
})

const canPay = computed(() => {
  return paymentForm.orderId && 
         paymentForm.paymentNo && 
         orderDetail.value && 
         orderDetail.value.status !== 'PAID' &&
         orderDetail.value.status !== 'CANCELLED'
})

function getStatusType(status) {
  const map = {
    'CREATED': 'info',
    'PENDING': 'warning',
    'PAID': 'success',
    'CANCELLED': 'danger'
  }
  return map[status] || 'info'
}

function getStatusText(status) {
  const map = {
    'CREATED': '待支付',
    'PENDING': '处理中',
    'PAID': '已支付',
    'CANCELLED': '已取消'
  }
  return map[status] || status
}

// 查询订单
async function queryOrder() {
  if (!paymentForm.orderId) {
    ElMessage.warning('请输入订单ID')
    return
  }
  const oid = parsePositiveIntId(paymentForm.orderId)
  if (oid == null) {
    ElMessage.warning('订单ID格式不正确，请输入有效数字')
    return
  }

  queryLoading.value = true
  payResult.value = null

  try {
    const res = await orderApi.detail(oid)
    orderDetail.value = res.data || res
    refreshCountdown()
    ElMessage.success('订单查询成功')
  } catch (error) {
    console.error('查询订单失败:', error)
    orderDetail.value = null
  } finally {
    queryLoading.value = false
  }
}

function refreshCountdown() {
  if (countdownTimer) {
    clearInterval(countdownTimer)
    countdownTimer = null
  }
  if (!orderDetail.value?.expireTime || orderDetail.value.status !== 'CREATED') {
    countdownText.value = ''
    return
  }
  const calc = () => {
    const expire = new Date(String(orderDetail.value.expireTime).replace(' ', 'T')).getTime()
    const now = Date.now()
    const diff = expire - now
    if (diff <= 0) {
      countdownText.value = '00:00'
      return
    }
    const m = Math.floor(diff / 60000)
    const s = Math.floor((diff % 60000) / 1000)
    countdownText.value = `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  }
  calc()
  countdownTimer = setInterval(calc, 1000)
}

async function handlePay() {
  if (!paymentForm.orderId || !paymentForm.paymentNo) {
    ElMessage.warning('请填写完整信息')
    return
  }
  const oid = parsePositiveIntId(paymentForm.orderId)
  if (oid == null) {
    ElMessage.warning('订单ID格式不正确，请输入有效数字')
    return
  }

  payLoading.value = true

  try {
    const res = await paymentApi.simulate(
      oid,
      paymentForm.paymentNo,
      paymentForm.payType,
      paymentForm.success
    )
    
    payResult.value = {
      success: res.code === 0 || res.code === 200,
      msg: res.msg || (paymentForm.success ? '支付成功' : '支付失败')
    }
    
    if (payResult.value.success) {
      orderStore.setOrderStatus('PAID')
      // 刷新订单状态
      await queryOrder()
    }
  } catch (error) {
    console.error('支付失败:', error)
    payResult.value = {
      success: false,
      msg: error.message || '支付请求失败'
    }
  } finally {
    payLoading.value = false
  }
}

function goToCheckin() {
  const id = paymentForm.orderId || orderDetail.value?.id
  if (id) {
    orderStore.setOrderId(Number(id))
    void routerPushSafe(router, { path: '/checkin', query: { orderId: String(id) } })
  } else {
    void routerPushSafe(router, '/checkin')
  }
}

function goToOrders() {
  void routerPushSafe(router, '/orders')
}

onMounted(() => {
  paymentForm.paymentNo = buildPaymentNo()
  // 如果有订单ID，自动填入并查询
  if (orderStore.orderId) {
    paymentForm.orderId = String(orderStore.orderId)
    queryOrder()
  }
})

function buildPaymentNo() {
  return `PAY${Date.now()}`
}

onBeforeUnmount(() => {
  if (countdownTimer) {
    clearInterval(countdownTimer)
    countdownTimer = null
  }
})
</script>

<style scoped>
.payment-page {
  max-width: 800px;
}

.page-card {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  box-shadow: 0 2px 12px 0 rgba(0, 0, 0, 0.05);
}

.page-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 18px;
  font-weight: 600;
  color: #303133;
  margin-bottom: 20px;
  padding-bottom: 15px;
  border-bottom: 1px solid #ebeef5;
}

.section-title {
  font-size: 16px;
  font-weight: 500;
  color: #303133;
  margin-bottom: 15px;
}

.order-detail {
  margin-top: 20px;
}

.payment-form {
  margin-top: 15px;
}

.form-tip {
  color: #909399;
  font-size: 12px;
  margin-left: 10px;
}

.price {
  color: #f56c6c;
  font-weight: 600;
  font-size: 18px;
}

.pay-result {
  margin-top: 30px;
  padding-top: 20px;
  border-top: 1px solid #ebeef5;
}
</style>
