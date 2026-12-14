<template>
  <div class="booking-page">
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><Ticket /></el-icon>
        航班信息
      </h2>
      <div v-if="orderStore.selectedFlight" class="flight-info">
        <el-descriptions :column="3" border>
          <el-descriptions-item label="航班号">{{ orderStore.selectedFlight.flightNo || `FL${orderStore.selectedFlight.id}` }}</el-descriptions-item>
          <el-descriptions-item label="出发地">{{ orderStore.selectedFlight.fromCity || `城市${orderStore.selectedFlight.fromId}` }}</el-descriptions-item>
          <el-descriptions-item label="目的地">{{ orderStore.selectedFlight.toCity || `城市${orderStore.selectedFlight.toId}` }}</el-descriptions-item>
          <el-descriptions-item label="出发时间">{{ orderStore.selectedFlight.departTime || orderStore.selectedFlight.departureTime || '-' }}</el-descriptions-item>
          <el-descriptions-item label="票价"><span class="price">¥{{ orderStore.selectedFlight.price || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="可用余座">{{ orderStore.selectedFlight.seats || '-' }}</el-descriptions-item>
        </el-descriptions>
      </div>
      <el-empty v-else description="请先选择航班">
        <el-button type="primary" @click="void routerPushSafe(router, '/flights')">去选择航班</el-button>
      </el-empty>
    </div>

    <div class="page-card" v-if="orderStore.selectedFlight">
      <h2 class="page-title">
        <el-icon><Chair /></el-icon>
        订单确认
      </h2>

      <el-steps :active="currentStep" finish-status="success" class="steps">
        <el-step title="选择乘客与座位" />
        <el-step title="锁定座位" />
        <el-step title="创建订单" />
      </el-steps>

      <div v-if="currentStep === 0" class="step-panel">
        <el-form :model="bookingForm" label-width="110px">
          <el-form-item label="舱位等级">
            <el-select v-model="bookingForm.cabinType" style="width: 200px">
              <el-option label="经济舱" value="ECONOMY" />
              <el-option label="商务舱" value="BUSINESS" />
              <el-option label="头等舱" value="FIRST" />
            </el-select>
          </el-form-item>
          <el-form-item label="常用乘客">
            <el-button type="primary" link @click="passengerDialogVisible = true">新增乘客</el-button>
            <el-alert
              type="info"
              :closable="false"
              show-icon
              class="seat-flow-hint"
              title="多乘客时：先勾选乘客，再点该行的「为此人选座」，最后在座位图中点击一个座位。仅一名乘客时可直接点座位图分配。"
            />
            <el-table
              :data="passengers"
              :row-class-name="passengerRowClassName"
              @selection-change="onPassengerSelectionChange"
              style="width: 100%; margin-top: 10px"
              max-height="260"
            >
              <el-table-column type="selection" width="55" />
              <el-table-column prop="passengerName" label="姓名" width="120" />
              <el-table-column prop="certNo" label="证件号" min-width="160" />
              <el-table-column prop="phone" label="手机号" width="120" />
              <el-table-column label="座位" width="100" align="center">
                <template #default="{ row }">
                  <span v-if="seatForPassenger(row.passengerId)" class="seat-cell">{{ seatForPassenger(row.passengerId) }}</span>
                  <span v-else class="muted">—</span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="130" align="center">
                <template #default="{ row }">
                  <el-button
                    link
                    type="primary"
                    size="small"
                    :disabled="!isPassengerRowSelected(row.passengerId)"
                    @click="togglePickSeatFor(row.passengerId)"
                  >
                    {{ String(activePickingPassengerId ?? '') === String(row.passengerId) ? '取消选座' : '为此人选座' }}
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </el-form-item>
          <el-form-item label="预订选座">
            <div class="seat-select-area">
              <el-alert
                type="info"
                :closable="false"
                show-icon
                class="seat-special-hint"
                title="特殊区域提示：安全出口排座位仅适合 18–70 周岁且身体健康、可协助应急操作的旅客。"
              />
              <SeatMap
                :seats="bookingSeatMap"
                :selected-seats="assignedSeatNosForMap"
                :cabin="bookingForm.cabinType"
                @pick="onSeatPick"
              />
              <div class="seat-picked">
                <div class="seat-picked-title">当前分配（每位已勾选乘客须各一座、座位不可重复）：</div>
                <ul v-if="seatAssignmentSummaryLines.length" class="seat-assign-list">
                  <li v-for="line in seatAssignmentSummaryLines" :key="line.id">{{ line.text }}</li>
                </ul>
                <span v-else class="muted">尚未分配座位</span>
              </div>
            </div>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="holdLoading" @click="handleHoldSeat">锁定座位</el-button>
          </el-form-item>
        </el-form>

        <div class="fare-detail">
          <div class="fare-title">费用明细</div>
          <div class="fare-row"><span>基础票价</span><span>¥{{ fareDetail.base.toFixed(2) }}</span></div>
          <div class="fare-row"><span>燃油附加费</span><span>¥{{ fareDetail.fuel.toFixed(2) }}</span></div>
          <div class="fare-row"><span>机场建设费</span><span>¥{{ fareDetail.airport.toFixed(2) }}</span></div>
          <div class="fare-row fare-total"><span>订单总计</span><span>¥{{ fareDetail.total.toFixed(2) }}</span></div>
        </div>
      </div>

      <div v-if="currentStep === 1" class="step-panel">
        <el-result icon="success" title="座位锁定成功">
          <template #sub-title>
            <p class="hold-ids-line">
              锁座 ID：
              <el-tag v-for="hid in orderStore.holdIds" :key="hid" type="success" class="hold-tag">{{ hid }}</el-tag>
            </p>
            <p class="sub-tip">已选择乘客 {{ lockedPassengerOrder.length }} 人，请继续创建订单</p>
            <ul v-if="lockSummaryLines.length" class="lock-summary">
              <li v-for="(t, i) in lockSummaryLines" :key="i">{{ t }}</li>
            </ul>
          </template>
          <template #extra>
            <el-button type="primary" :loading="orderLoading" @click="handleCreateOrder">创建订单</el-button>
          </template>
        </el-result>
      </div>

      <div v-if="currentStep === 2" class="step-panel">
        <el-result icon="success" title="订单创建成功">
          <template #sub-title>
            <p>订单ID：<el-tag type="primary" size="large">{{ orderStore.orderId }}</el-tag></p>
            <p>支付截止：{{ orderExpireTime || '创建后15分钟' }}</p>
            <p v-if="orderCountdown">剩余支付时间：<el-tag type="warning">{{ orderCountdown }}</el-tag></p>
          </template>
          <template #extra>
            <el-button type="primary" @click="goToPayment">去支付</el-button>
            <el-button @click="handleReset">重新预订</el-button>
          </template>
        </el-result>
      </div>
    </div>

    <el-dialog v-model="passengerDialogVisible" title="新增常用乘客" width="480px">
      <el-form :model="passengerForm" label-width="90px">
        <el-form-item label="姓名">
          <el-input v-model="passengerForm.passengerName" />
        </el-form-item>
        <el-form-item label="证件号">
          <el-input v-model="passengerForm.certNo" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="passengerForm.phone" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passengerDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingPassenger" @click="savePassenger">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { seatHoldApi, orderApi, userApi } from '@/api'
import { useOrderStore } from '@/stores/order'
import { routerPushSafe } from '@/utils/safeRouter'
import { parsePositiveIntId } from '@/utils/parseIds'
import SeatMap from '@/components/SeatMap.vue'

const router = useRouter()
const orderStore = useOrderStore()

const currentStep = ref(0)
const holdLoading = ref(false)
const orderLoading = ref(false)
const passengerDialogVisible = ref(false)
const savingPassenger = ref(false)
const passengers = ref([])
const selectedPassengerIds = ref([])
/** 乘客 ID（字符串）→ 座位号（大写），显式人座对应 */
const seatByPassenger = reactive({})
/** 正在为哪位乘客点座位图（null 表示未指定；单人时可不点） */
const activePickingPassengerId = ref(null)
/** 锁座成功时的乘客顺序（与 holdIds、座位批量请求一致，按 ID 升序） */
const lockedPassengerOrder = ref([])
const orderExpireTime = ref('')
const orderCountdown = ref('')
const bookingSeatMap = ref([])
let orderCountdownTimer = null

const bookingForm = reactive({
  flightId: '',
  cabinType: 'ECONOMY'
})

const passengerForm = reactive({
  passengerName: '',
  certNo: '',
  phone: '',
  certType: 'ID_CARD'
})

const fareDetail = computed(() => {
  const flight = orderStore.selectedFlight || {}
  const base = Number(flight.basePrice ?? 0)
  const fuel = Number(flight.fuelFee ?? 0)
  const airport = Number(flight.airportFee ?? 0)
  const unitTotal = Number(flight.price ?? base + fuel + airport)
  const pax = Math.max(1, selectedPassengerIds.value.length || 1)
  let baseU = base
  let fuelU = fuel
  let airportU = airport
  let totalU = unitTotal
  if (baseU > 0 || fuelU > 0 || airportU > 0) {
    return {
      base: baseU * pax,
      fuel: fuelU * pax,
      airport: airportU * pax,
      total: (baseU + fuelU + airportU) * pax
    }
  }
  const fallbackBase = Number((unitTotal * 0.85).toFixed(2))
  const fallbackFuel = Number((unitTotal * 0.08).toFixed(2))
  const fallbackAirport = Number((unitTotal - fallbackBase - fallbackFuel).toFixed(2))
  return {
    base: fallbackBase * pax,
    fuel: fallbackFuel * pax,
    airport: fallbackAirport * pax,
    total: unitTotal * pax
  }
})

/** 座位图高亮：所有已分配座位 */
const assignedSeatNosForMap = computed(() => {
  const set = new Set()
  for (const pid of selectedPassengerIds.value) {
    const s = seatByPassenger[String(pid)]
    if (s) set.add(s)
  }
  return [...set]
})

const seatAssignmentSummaryLines = computed(() =>
  selectedPassengerIds.value.map((pid) => ({
    id: pid,
    text: `${passengerNameById(pid)}：${seatByPassenger[String(pid)] || '未分配'}`
  }))
)

const lockSummaryLines = computed(() =>
  lockedPassengerOrder.value.map((pid) => {
    const name = passengerNameById(pid)
    const s = seatByPassenger[String(pid)] || '—'
    return `${name}：${s}`
  })
)

function passengerNameById(passengerId) {
  const row = passengers.value.find((p) => String(p.passengerId) === String(passengerId))
  return row?.passengerName || `乘客${passengerId}`
}

function seatForPassenger(passengerId) {
  return seatByPassenger[String(passengerId)] || ''
}

function isPassengerRowSelected(passengerId) {
  return selectedPassengerIds.value.some((id) => String(id) === String(passengerId))
}

function passengerRowClassName({ row }) {
  if (activePickingPassengerId.value != null && String(row.passengerId) === String(activePickingPassengerId.value)) {
    return 'row-picking-seat'
  }
  return ''
}

function togglePickSeatFor(passengerId) {
  if (!isPassengerRowSelected(passengerId)) return
  const id = String(passengerId)
  if (activePickingPassengerId.value != null && String(activePickingPassengerId.value) === id) {
    activePickingPassengerId.value = null
    return
  }
  activePickingPassengerId.value = passengerId
}

function clearSeatAssignments() {
  Object.keys(seatByPassenger).forEach((k) => {
    delete seatByPassenger[k]
  })
  activePickingPassengerId.value = null
}

/** 与后端一致的乘客顺序：ID 升序，对应座位列表同序 */
function orderedSelectedPassengerIds() {
  return [...selectedPassengerIds.value].sort((a, b) => Number(a) - Number(b))
}

function onPassengerSelectionChange(rows) {
  selectedPassengerIds.value = rows.map((x) => x.passengerId)
}

async function loadPassengers() {
  const res = await userApi.listPassengers()
  passengers.value = Array.isArray(res.data) ? res.data : []
}

async function loadBookingSeatMap() {
  const fid = parsePositiveIntId(bookingForm.flightId)
  if (fid == null) return
  const res = await seatHoldApi.seatMap(fid, bookingForm.cabinType)
  const list = Array.isArray(res.data) ? res.data : res.data?.seats
  bookingSeatMap.value = Array.isArray(list) ? list : []
}

function onSeatPick(seat) {
  if (!seat || seat.status === 'OCCUPIED') return
  const no = String(seat.seatNo || '').trim().toUpperCase()
  if (!no) return

  const pax = selectedPassengerIds.value.length
  if (pax === 0) {
    ElMessage.warning('请先勾选乘客')
    return
  }

  // 再点已分配座位：取消该乘客的这座
  for (const pid of selectedPassengerIds.value) {
    const key = String(pid)
    if (seatByPassenger[key] === no) {
      delete seatByPassenger[key]
      if (activePickingPassengerId.value != null && String(activePickingPassengerId.value) === key) {
        activePickingPassengerId.value = null
      }
      return
    }
  }

  let targetId = activePickingPassengerId.value
  if (targetId == null && pax === 1) {
    targetId = selectedPassengerIds.value[0]
  }
  if (targetId == null) {
    ElMessage.warning('请先在下表点击「为此人选座」，再在图中选座')
    return
  }
  if (!isPassengerRowSelected(targetId)) {
    ElMessage.warning('该乘客未勾选，请重新选择')
    activePickingPassengerId.value = null
    return
  }

  const tk = String(targetId)
  // 同一座位改给当前目标：从其他人身上摘掉
  for (const pid of selectedPassengerIds.value) {
    const k = String(pid)
    if (k !== tk && seatByPassenger[k] === no) {
      delete seatByPassenger[k]
    }
  }
  seatByPassenger[tk] = no
  ElMessage.success(`已分配 ${passengerNameById(targetId)} → ${no}`)
}

async function savePassenger() {
  if (!passengerForm.passengerName || !passengerForm.certNo) {
    ElMessage.warning('请填写乘客姓名与证件号')
    return
  }
  savingPassenger.value = true
  try {
    await userApi.createPassenger(passengerForm)
    passengerDialogVisible.value = false
    passengerForm.passengerName = ''
    passengerForm.certNo = ''
    passengerForm.phone = ''
    await loadPassengers()
    ElMessage.success('新增乘客成功')
  } finally {
    savingPassenger.value = false
  }
}

async function handleHoldSeat() {
  const orderedIds = orderedSelectedPassengerIds()
  const pax = orderedIds.length
  if (pax === 0) {
    ElMessage.warning('请至少选择一位乘客')
    return
  }
  const seats = orderedIds.map((id) => seatByPassenger[String(id)])
  if (seats.some((s) => !s)) {
    ElMessage.warning('请为每位已勾选乘客分配座位（可点「为此人选座」后在图中点选）')
    return
  }
  if (new Set(seats).size !== seats.length) {
    ElMessage.warning('每位乘客须使用不同座位')
    return
  }
  const fid = parsePositiveIntId(bookingForm.flightId)
  if (fid == null) {
    ElMessage.warning('航班信息无效，请返回航班列表重新选择航班后再预订')
    return
  }
  holdLoading.value = true
  try {
    const res = await seatHoldApi.holdBatch(fid, seats)
    const rows = Array.isArray(res.data) ? res.data : res.data?.holds
    if (Array.isArray(rows) && rows.length === pax && rows.every((r) => r && r.holdId)) {
      lockedPassengerOrder.value = orderedIds
      orderStore.setHoldIds(rows.map((r) => r.holdId))
      activePickingPassengerId.value = null
      currentStep.value = 1
      ElMessage.success(`已锁定 ${pax} 个座位`)
    } else {
      ElMessage.error(res.msg || '锁座失败')
    }
  } finally {
    holdLoading.value = false
  }
}

async function handleCreateOrder() {
  if (!orderStore.holdIds.length) {
    ElMessage.error('请先锁定座位')
    return
  }
  orderLoading.value = true
  try {
    const paxIds =
      lockedPassengerOrder.value.length > 0 ? [...lockedPassengerOrder.value] : orderedSelectedPassengerIds()
    const res = await orderApi.create({
      holdIds: [...orderStore.holdIds],
      passengerIds: paxIds,
      cabinType: bookingForm.cabinType
    })
    if (res.data && res.data.orderId) {
      orderStore.setOrderId(res.data.orderId)
      orderExpireTime.value = res.data.expireTime || ''
      startOrderCountdown()
      currentStep.value = 2
      ElMessage.success('订单创建成功')
    } else {
      ElMessage.error(res.msg || '创建订单失败')
    }
  } finally {
    orderLoading.value = false
  }
}

function startOrderCountdown() {
  if (orderCountdownTimer) {
    clearInterval(orderCountdownTimer)
    orderCountdownTimer = null
  }
  if (!orderExpireTime.value) {
    orderCountdown.value = ''
    return
  }
  const calc = () => {
    const expire = new Date(String(orderExpireTime.value).replace(' ', 'T')).getTime()
    const diff = expire - Date.now()
    if (diff <= 0) {
      orderCountdown.value = '00:00'
      return
    }
    const m = Math.floor(diff / 60000)
    const s = Math.floor((diff % 60000) / 1000)
    orderCountdown.value = `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
  }
  calc()
  orderCountdownTimer = setInterval(calc, 1000)
}

function goToPayment() {
  void routerPushSafe(router, '/payment')
}

function handleReset() {
  currentStep.value = 0
  orderStore.reset()
  selectedPassengerIds.value = []
  clearSeatAssignments()
  lockedPassengerOrder.value = []
  bookingForm.cabinType = 'ECONOMY'
  orderExpireTime.value = ''
  orderCountdown.value = ''
  if (orderCountdownTimer) {
    clearInterval(orderCountdownTimer)
    orderCountdownTimer = null
  }
  void routerPushSafe(router, '/flights')
}

onMounted(async () => {
  const sf = orderStore.selectedFlight
  if (sf && sf.id != null && sf.id !== '') {
    bookingForm.flightId = String(sf.id)
    await loadBookingSeatMap()
  }
  await loadPassengers()
})

watch(
  () => [...selectedPassengerIds.value],
  (ids) => {
    const set = new Set(ids.map((x) => String(x)))
    Object.keys(seatByPassenger).forEach((k) => {
      if (!set.has(k)) delete seatByPassenger[k]
    })
    if (activePickingPassengerId.value != null && !set.has(String(activePickingPassengerId.value))) {
      activePickingPassengerId.value = null
    }
  }
)

watch(() => bookingForm.cabinType, async () => {
  clearSeatAssignments()
  lockedPassengerOrder.value = []
  await loadBookingSeatMap()
})

onBeforeUnmount(() => {
  if (orderCountdownTimer) {
    clearInterval(orderCountdownTimer)
    orderCountdownTimer = null
  }
})
</script>

<style scoped>
.booking-page { max-width: 960px; }
.page-card {
  background: #fff;
  border-radius: 8px;
  padding: 20px;
  margin-bottom: 20px;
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
.price { color: #f56c6c; font-weight: 600; font-size: 18px; }
.steps { margin-bottom: 24px; }
.step-panel { padding: 8px 0; }
.form-tip { color: #909399; font-size: 12px; margin-left: 10px; }
.sub-tip { color: #909399; font-size: 14px; margin-top: 10px; }
.fare-detail {
  margin-top: 16px;
  width: 360px;
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 12px 14px;
  background: #fafafa;
}
.fare-title {
  font-weight: 700;
  margin-bottom: 8px;
  color: #374151;
}
.fare-row {
  display: flex;
  justify-content: space-between;
  margin: 6px 0;
  color: #4b5563;
  font-size: 14px;
}
.fare-total {
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed #d1d5db;
  font-weight: 700;
  color: #111827;
}
.seat-select-area {
  width: min(100%, 660px);
  padding: 12px 14px;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  background: #f8fafc;
}
.seat-special-hint {
  margin-bottom: 10px;
}
.seat-picked {
  margin-top: 10px;
  font-size: 13px;
  color: #475569;
}
.seat-tag {
  margin: 0 4px 4px 0;
}
.muted {
  color: #94a3b8;
}
.hold-ids-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}
.hold-tag {
  margin: 0;
  max-width: 100%;
  word-break: break-all;
}
.seat-flow-hint {
  margin: 10px 0 0;
}
:deep(.row-picking-seat) {
  background-color: #eff6ff !important;
}
.seat-cell {
  font-weight: 600;
  color: #1d4ed8;
}
.seat-picked-title {
  font-size: 13px;
  color: #64748b;
  margin-bottom: 6px;
}
.seat-assign-list {
  margin: 0;
  padding-left: 1.2em;
  font-size: 13px;
  color: #334155;
  line-height: 1.6;
}
.lock-summary {
  margin: 10px 0 0;
  padding-left: 1.2em;
  color: #606266;
  font-size: 14px;
  line-height: 1.6;
  text-align: left;
}
</style>
