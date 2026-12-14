<template>
  <div class="checkin-page">
    <div class="page-card">
      <h2 class="page-title">
        <el-icon><Checked /></el-icon>
        在线值机
      </h2>

      <el-form :model="checkinForm" inline class="top-form">
        <el-form-item label="订单ID">
          <el-input v-model="checkinForm.orderId" placeholder="请输入订单ID" style="width: 180px" />
        </el-form-item>
        <el-form-item label="乘客">
          <el-select
            v-model="checkinForm.passengerId"
            placeholder="请选择乘客"
            filterable
            style="width: 220px"
            :disabled="!passengerOptions.length"
            @change="onPassengerChange"
          >
            <el-option
              v-for="p in passengerOptions"
              :key="p.passengerId"
              :label="`${p.passengerName}（ID:${p.passengerId}）`"
              :value="String(p.passengerId)"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="queryLoading" @click="queryCheckin">查询订单与座位图</el-button>
        </el-form-item>
      </el-form>

      <div v-if="flightBrief.flightNo" class="flight-banner">
        <div class="fb-main">
          <span class="fb-no">{{ flightBrief.flightNo }}</span>
          <span class="fb-route">{{ flightBrief.departureCityName }} → {{ flightBrief.arrivalCityName }}</span>
        </div>
        <div class="fb-sub">
          计划起飞 {{ flightBrief.departTime || '-' }} · 计划到达 {{ flightBrief.arriveTime || '-' }} · 建议登机时间
          {{ flightBrief.boardingTime || '-' }}
        </div>
        <div class="fb-cabin">
          购票舱位：<el-tag type="danger" effect="plain">{{ cabinLabel(orderCabin) }}</el-tag>
          <span class="fb-tip">座位图仅展示本舱位区域（民航窄体机 3-3 布局 + 中间过道）</span>
        </div>
      </div>

      <el-tabs
        v-if="seatMapPayload?.seats?.length"
        v-model="activeCabinTab"
        class="cabin-tabs"
        type="card"
      >
        <el-tab-pane label="头等舱" name="FIRST" />
        <el-tab-pane label="商务舱" name="BUSINESS" />
        <el-tab-pane label="经济舱" name="ECONOMY" />
      </el-tabs>
      <p v-if="seatMapPayload?.seats?.length" class="cabin-hint">
        当前购票舱位为 <strong>{{ cabinLabel(orderCabin) }}</strong>，仅该舱位区域座位可办理值机；其他舱位仅作布局预览。
      </p>
      <el-alert
        v-if="checkinWindowBlocked && checkinWindowMessage"
        type="warning"
        :closable="false"
        show-icon
        class="dlg-hint"
        :title="checkinWindowMessage"
      />
      <el-alert
        v-if="orderLevelCheckinBlockMessage && !checkinWindowBlocked"
        type="warning"
        :closable="false"
        show-icon
        class="dlg-hint"
        :title="orderLevelCheckinBlockMessage"
      />
      <el-alert
        v-if="hasPreselectedSeat"
        type="success"
        :closable="false"
        show-icon
        class="dlg-hint"
        title="该订单已在预订阶段锁定座位，值机阶段可直接确认，无需重复选座"
      />
      <div class="seat-map-section" v-if="seatRows.length > 0">
        <div class="section-head">
          <h3 class="section-title">机舱座位图</h3>
          <div class="legend">可点击座位完成值机选座（已预选订单将自动锁定当前座位）</div>
        </div>
        <SeatMap
          :seats="seatMapPayload?.seats || []"
          :selected-seat="checkinForm.seatNo"
          :cabin="displayCabin"
          @pick="selectSeat"
        />
      </div>

      <el-form :model="checkinForm" label-width="100px" class="bottom-form">
        <el-form-item label="已选座位">
          <el-input
            v-model="checkinForm.seatNo"
            :disabled="hasPreselectedSeat"
            :placeholder="hasPreselectedSeat ? '预订阶段已锁定座位' : '点击座位图或手动输入（如 12A）'"
            style="max-width: 280px"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            type="primary"
            :loading="startLoading"
            :disabled="startCheckinButtonDisabled"
            @click="handleStartCheckin"
          >
            {{ hasPreselectedSeat ? '确认值机并生成登机牌' : '确认值机' }}
          </el-button>
        </el-form-item>
      </el-form>

      <div v-if="checkinRecords.length > 0" class="checkin-records" ref="boardingPassSectionRef">
        <h3 class="section-title">值机记录与登机牌</h3>
        <div v-if="latestBoardingPass" class="boarding-pass-card">
          <div class="boarding-left">
            <div class="boarding-title">电子登机牌</div>
            <div class="boarding-grid">
              <div class="bg-item">
                <span class="k">航班号</span><span class="v">{{ latestBoardingPass.flightNo || '-' }}</span>
              </div>
              <div class="bg-item">
                <span class="k">航程</span
                ><span class="v"
                  >{{ latestBoardingPass.departureCityName || '-' }} → {{ latestBoardingPass.arrivalCityName || '-' }}</span
                >
              </div>
              <div class="bg-item">
                <span class="k">舱位</span
                ><span class="v cabin-strong">{{ cabinLabel(resolveBoardingPassCabin(latestBoardingPass)) }}</span>
              </div>
              <div class="bg-item">
                <span class="k">起飞</span><span class="v">{{ latestBoardingPass.departTime || '-' }}</span>
              </div>
              <div class="bg-item">
                <span class="k">到达</span><span class="v">{{ latestBoardingPass.arriveTime || '-' }}</span>
              </div>
              <div class="bg-item">
                <span class="k">登机口</span><span class="v">{{ latestBoardingPass.gateNo || '-' }}</span>
              </div>
              <div class="bg-item">
                <span class="k">登机时间</span><span class="v">{{ latestBoardingPass.boardingTime || '-' }}</span>
              </div>
              <div class="bg-item">
                <span class="k">订单号</span><span class="v">{{ latestBoardingPass.orderId }}</span>
              </div>
              <div class="bg-item">
                <span class="k">乘客ID</span><span class="v">{{ latestBoardingPass.passengerId }}</span>
              </div>
              <div class="bg-item">
                <span class="k">座位</span><span class="v seat-strong">{{ latestBoardingPass.seatNo }}</span>
              </div>
            </div>
            <a
              v-if="latestBoardingPass.boardingPassUrl"
              :href="latestBoardingPass.boardingPassUrl"
              target="_blank"
              rel="noreferrer"
              class="bp-link"
            >
              查看图片登机牌
            </a>
            <div class="bp-actions">
              <el-button size="small" plain @click="downloadBoardingPass">下载登机牌</el-button>
              <el-button size="small" type="primary" plain @click="printBoardingPass">打印登机牌</el-button>
            </div>
          </div>
          <div class="boarding-qr-wrap">
            <img v-if="boardingQrDataUrl" :src="boardingQrDataUrl" alt="电子登机牌二维码" class="boarding-qr" />
            <div v-else class="boarding-qr" aria-hidden="true">QR</div>
            <div class="qr-caption">扫码核验</div>
          </div>
        </div>
        <el-table :data="checkinRecords" stripe>
          <el-table-column prop="id" label="值机ID" width="90" />
          <el-table-column prop="passengerId" label="乘客ID" width="100" />
          <el-table-column prop="seatNo" label="座位号" width="100" />
          <el-table-column label="舱位" width="100">
            <template #default="{ row }">
              {{ cabinLabel(resolveBoardingPassCabin(row)) }}
            </template>
          </el-table-column>
          <el-table-column prop="gateNo" label="登机口" width="100" />
          <el-table-column prop="status" label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 'CHECKED_IN' ? 'success' : 'danger'">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="boardingPassUrl" label="电子登机牌" min-width="220">
            <template #default="{ row }">
              <a v-if="row.boardingPassUrl" :href="row.boardingPassUrl" target="_blank" rel="noreferrer">{{ row.boardingPassUrl }}</a>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180">
            <template #default="{ row }">
              <el-button size="small" type="warning" @click="openChangeSeatDialog(row)" :disabled="row.status === 'CANCELLED'">换座</el-button>
              <el-button size="small" type="danger" @click="handleCancelCheckin(row)" :disabled="row.status === 'CANCELLED'">取消</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="changeSeatVisible" title="换座" width="480px">
      <el-alert type="info" :closable="false" show-icon class="dlg-hint" title="换座须遵守购票舱位分区；安全出口排仅适合 18–70 周岁且身体健康的旅客。" />
      <el-form :model="changeSeatForm" label-width="100px" style="margin-top: 12px">
        <el-form-item label="当前座位">
          <el-tag>{{ changeSeatForm.currentSeatNo }}</el-tag>
        </el-form-item>
        <el-form-item label="新座位号">
          <el-input v-model="changeSeatForm.newSeatNo" placeholder="如 14C（须为本舱位可用座位）" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="changeSeatVisible = false">取消</el-button>
        <el-button type="primary" :loading="changeLoading" @click="handleChangeSeat">确认换座</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted, computed, watch, nextTick } from 'vue'
import { onBeforeRouteUpdate, useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { checkinApi, orderApi } from '@/api'
import { useOrderStore } from '@/stores/order'
import { parsePositiveIntId } from '@/utils/parseIds'
import SeatMap from '@/components/SeatMap.vue'
import QRCode from 'qrcode'

const route = useRoute()
const orderStore = useOrderStore()
const queryLoading = ref(false)
const startLoading = ref(false)
const changeLoading = ref(false)
const changeSeatVisible = ref(false)
const checkinRecords = ref([])
const seatMapPayload = ref(null)
/** 与后端座位图返回的 checkinEligible 一致：不可值机时禁用选座/确认并提示原因 */
const checkinWindowBlocked = ref(false)
const checkinWindowMessage = ref('')
const passengerOptions = ref([])
const activeCabinTab = ref('ECONOMY')
const orderSnapshot = ref(null)
const boardingQrDataUrl = ref('')
const boardingPassSectionRef = ref(null)

const checkinForm = reactive({
  orderId: '',
  passengerId: '',
  seatNo: ''
})

const changeSeatForm = reactive({
  orderId: '',
  passengerId: '',
  currentSeatNo: '',
  newSeatNo: ''
})

const orderCabin = computed(() => seatMapPayload.value?.orderCabin || 'ECONOMY')

/** 订单状态/起飞时间导致的不可值机说明（与后端 {@code assertOrderEligibleForStartCheckin} + 时间窗一致） */
const orderLevelCheckinBlockMessage = computed(() => {
  const snap = orderSnapshot.value
  if (!snap || typeof snap !== 'object') return ''
  const st = String(snap.status || '')
  if (st === 'COMPLETED') return '该订单行程已结束，无法办理值机'
  if (st === 'CHECKED_IN') return '该订单已办理网上值机，请到下方查看登机牌与值机记录'
  if (st === 'REFUNDED') return '该订单已退票，无法办理值机'
  if (st === 'CANCELLED') return '该订单已取消，无法办理值机'
  if (st === 'CREATED') return '订单尚未支付，请先完成支付后再办理值机'
  if (st === 'PAID') {
    const raw = snap.departTime ?? snap.departureTime ?? snap.flightDepartTime
    if (raw != null && raw !== '') {
      const ts = Date.parse(String(raw).replace(' ', 'T'))
      if (Number.isFinite(ts) && Date.now() >= ts) {
        return '航班已起飞或行程已结束，无法办理值机'
      }
    }
  }
  return ''
})

const startCheckinButtonDisabled = computed(
  () => !!(checkinWindowBlocked.value || orderLevelCheckinBlockMessage.value)
)

const flightBrief = computed(() => seatMapPayload.value?.flight || {})

const passengerCtx = computed(() => seatMapPayload.value?.passenger || {})
const hasPreselectedSeat = computed(() => {
  const status = String(orderSnapshot.value?.status || '')
  return !!orderSnapshot.value?.seatNo && (status === 'PAID' || status === 'CHECKED_IN')
})

const displayCabin = computed(() => activeCabinTab.value || orderCabin.value)

const seatsFlat = computed(() => {
  const raw = seatMapPayload.value?.seats
  const list = Array.isArray(raw) ? raw : []
  return list
    .filter(s => s.cabin === displayCabin.value)
    .map(s => ({
      ...s,
      row: Number(s.row),
      col: String(s.col || '').toUpperCase(),
      seatNo: String(s.seatNo || '').toUpperCase(),
      specialType: s.specialType || (s.exitRow ? 'EXIT' : ''),
      status: s.status
    }))
})

const seatRows = computed(() => {
  const byRow = new Map()
  for (const s of seatsFlat.value) {
    if (!byRow.has(s.row)) {
      byRow.set(s.row, { row: s.row, cols: {}, exitRow: !!s.exitRow })
    }
    const block = byRow.get(s.row)
    block.cols[s.col] = s
    if (s.exitRow) block.exitRow = true
  }
  return Array.from(byRow.values()).sort((a, b) => a.row - b.row)
})

const latestBoardingPass = computed(() => {
  const list = checkinRecords.value || []
  return list.find(x => x.status === 'CHECKED_IN') || null
})

const boardingPassPayloadText = computed(() => {
  const bp = latestBoardingPass.value
  if (!bp) return ''
  return JSON.stringify(
    {
      type: 'E_BOARDING_PASS',
      orderId: bp.orderId,
      passengerId: bp.passengerId,
      flightNo: bp.flightNo,
      seatNo: bp.seatNo,
      gateNo: bp.gateNo,
      cabinType: resolveBoardingPassCabin(bp),
      cabinLabel: cabinLabel(resolveBoardingPassCabin(bp)),
      boardingTime: bp.boardingTime,
      departTime: bp.departTime,
      arriveTime: bp.arriveTime
    },
    null,
    0
  )
})

function cabinLabel(c) {
  if (c === 'FIRST') return '头等舱'
  if (c === 'BUSINESS') return '商务舱'
  return '经济舱'
}

/** 登机牌/行数据上的 cabinType（后端）与座位图 orderCabin 对齐 */
function resolveBoardingPassCabin(bp) {
  if (!bp) return orderCabin.value
  return bp.cabinType || orderCabin.value
}

/** 路由 query 可能是 string | string[] */
function firstQuery(v) {
  if (v == null || v === '') return ''
  return Array.isArray(v) ? String(v[0] ?? '') : String(v)
}

/** 从 URL（/checkin?orderId=&passengerId=）或订单 store 进入时自动查询 */
async function bootstrapFromEntryContext() {
  const qOrder = firstQuery(route.query.orderId).trim()
  const qPassenger = firstQuery(route.query.passengerId).trim()
  let oid = qOrder
  if (!oid && orderStore.orderId != null && String(orderStore.orderId) !== '') {
    oid = String(orderStore.orderId).trim()
  }
  if (!oid) return
  checkinForm.orderId = oid
  checkinForm.passengerId = qPassenger
  await queryCheckin()
}

function normalizeMapResponse(mapRes) {
  const d = mapRes?.data
  if (Array.isArray(d)) {
    seatMapPayload.value = { seats: d, flight: {}, orderCabin: 'ECONOMY', passenger: {} }
    activeCabinTab.value = 'ECONOMY'
    checkinWindowBlocked.value = false
    checkinWindowMessage.value = ''
    return
  }
  seatMapPayload.value = d && typeof d === 'object' ? d : { seats: [], flight: {}, orderCabin: 'ECONOMY', passenger: {} }
  activeCabinTab.value = seatMapPayload.value.orderCabin || 'ECONOMY'
  const eligible = seatMapPayload.value.checkinEligible !== false
  checkinWindowBlocked.value = !eligible
  checkinWindowMessage.value = !eligible ? String(seatMapPayload.value.checkinWindowMessage || '当前不可办理网上值机') : ''
}

async function loadPassengersFromOrder() {
  passengerOptions.value = []
  if (!checkinForm.orderId) return
  const oid = parsePositiveIntId(checkinForm.orderId)
  if (oid == null) return
  try {
    const res = await orderApi.detail(oid)
    orderSnapshot.value = res.data || {}
    const pax = Array.isArray(res.data?.passengers) ? res.data.passengers : []
    passengerOptions.value = pax
    if (res.data?.seatNo) {
      checkinForm.seatNo = String(res.data.seatNo).toUpperCase()
    }
    if (!checkinForm.passengerId && pax.length === 1) {
      checkinForm.passengerId = String(pax[0].passengerId)
    }
  } catch {
    orderSnapshot.value = null
    passengerOptions.value = []
  }
}

async function onPassengerChange() {
  if (!checkinForm.orderId) return
  await refreshSeatMapOnly()
}

async function refreshSeatMapOnly() {
  if (!checkinForm.orderId) return
  const oid = parsePositiveIntId(checkinForm.orderId)
  if (oid == null) return
  const pid = checkinForm.passengerId ? parsePositiveIntId(checkinForm.passengerId) : undefined
  if (checkinForm.passengerId && pid == null) return
  const mapRes = await checkinApi.seatMap(oid, pid)
  normalizeMapResponse(mapRes)
}

async function queryCheckin() {
  if (!checkinForm.orderId) {
    ElMessage.warning('请输入订单ID')
    return
  }
  const oid = parsePositiveIntId(checkinForm.orderId)
  if (oid == null) {
    ElMessage.warning('订单ID格式不正确，请输入有效数字')
    return
  }
  const pidOpt = checkinForm.passengerId ? parsePositiveIntId(checkinForm.passengerId) : undefined
  if (checkinForm.passengerId && pidOpt == null) {
    ElMessage.warning('乘客ID格式不正确')
    return
  }
  queryLoading.value = true
  try {
    await loadPassengersFromOrder()
    const [recordRes, mapRes] = await Promise.all([
      checkinApi.get(oid),
      checkinApi.seatMap(oid, pidOpt)
    ])
    checkinRecords.value = Array.isArray(recordRes.data) ? recordRes.data : []
    normalizeMapResponse(mapRes)
  } finally {
    queryLoading.value = false
  }
}

function eligibleForExit() {
  return passengerCtx.value?.eligibleExitSeat === true
}

async function selectSeat(seat) {
  if (orderLevelCheckinBlockMessage.value) {
    ElMessage.warning(orderLevelCheckinBlockMessage.value)
    return
  }
  if (checkinWindowBlocked.value) {
    ElMessage.warning(checkinWindowMessage.value || '当前不可办理值机')
    return
  }
  if (!seat || seat.status === 'OCCUPIED') return
  if (hasPreselectedSeat.value) {
    ElMessage.info(`该订单已绑定座位 ${orderSnapshot.value?.seatNo}，值机阶段无需改选`)
    return
  }
  if (seat.cabin !== orderCabin.value) {
    ElMessage.warning(`仅可选择「${cabinLabel(orderCabin)}」区域座位办理值机，请切换到对应舱位标签后选择`)
    return
  }
  if (!checkinForm.passengerId) {
    ElMessage.warning('请先选择乘客，以便校验安全出口座位资格')
    return
  }
  const isExit = seat.exitRow || seat.specialType === 'EXIT'
  if (isExit) {
    if (!eligibleForExit()) {
      ElMessage.error('安全出口座位仅适合年满 18 周岁且不超过 70 周岁、身体健康的旅客，请为符合条件的乘客选座或选择其他座位')
      return
    }
    try {
      await ElMessageBox.confirm(
        '安全出口座位需年满 18 周岁、身体健康，可协助应急操作。确认选择该座位吗？',
        '安全出口座位确认',
        { type: 'warning', confirmButtonText: '确认选择', cancelButtonText: '取消' }
      )
    } catch {
      return
    }
  }
  checkinForm.seatNo = seat.seatNo
  ElMessage.success(`已选择座位 ${seat.seatNo}`)
}

async function handleStartCheckin() {
  if (orderLevelCheckinBlockMessage.value) {
    ElMessage.warning(orderLevelCheckinBlockMessage.value)
    return
  }
  if (checkinWindowBlocked.value) {
    ElMessage.warning(checkinWindowMessage.value || '当前不可办理值机')
    return
  }
  if (hasPreselectedSeat.value && !checkinForm.seatNo) {
    checkinForm.seatNo = String(orderSnapshot.value?.seatNo || '').toUpperCase()
  }
  if (!checkinForm.orderId || !checkinForm.passengerId || !checkinForm.seatNo) {
    ElMessage.warning('请填写订单、乘客并选择座位')
    return
  }
  const oid = parsePositiveIntId(checkinForm.orderId)
  const pid = parsePositiveIntId(checkinForm.passengerId)
  if (oid == null || pid == null) {
    ElMessage.warning('订单或乘客ID格式不正确')
    return
  }
  startLoading.value = true
  try {
    await checkinApi.start(
      oid,
      pid,
      checkinForm.seatNo.trim().toUpperCase()
    )
    ElMessage.success('值机成功')
    await queryCheckin()
    await nextTick()
    scrollToBoardingPass()
  } finally {
    startLoading.value = false
  }
}

function scrollToBoardingPass() {
  if (!boardingPassSectionRef.value) return
  boardingPassSectionRef.value.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function composeBoardingPassHtml() {
  const bp = latestBoardingPass.value
  if (!bp) return ''
  return `
<!doctype html>
<html>
<head>
  <meta charset="utf-8" />
  <title>电子登机牌-${bp.flightNo || ''}</title>
  <style>
    body{font-family:Arial,"Microsoft YaHei",sans-serif;padding:20px;color:#111827}
    .card{max-width:640px;border:1px solid #dbeafe;border-radius:10px;padding:16px;background:#f8fbff}
    .title{font-size:20px;font-weight:700;margin-bottom:12px}
    .grid{display:grid;grid-template-columns:1fr 1fr;gap:8px 16px}
    .k{font-size:12px;color:#6b7280}
    .v{font-size:14px;font-weight:600}
    .seat{font-size:20px;color:#dc2626;font-weight:800}
    .qr{margin-top:12px;width:160px;height:160px;border:1px dashed #60a5fa}
  </style>
</head>
<body>
  <div class="card">
    <div class="title">电子登机牌</div>
    <div class="grid">
      <div><div class="k">航班号</div><div class="v">${bp.flightNo || '-'}</div></div>
      <div><div class="k">航程</div><div class="v">${bp.departureCityName || '-'} → ${bp.arrivalCityName || '-'}</div></div>
      <div><div class="k">起飞时间</div><div class="v">${bp.departTime || '-'}</div></div>
      <div><div class="k">到达时间</div><div class="v">${bp.arriveTime || '-'}</div></div>
      <div><div class="k">登机口</div><div class="v">${bp.gateNo || '-'}</div></div>
      <div><div class="k">登机时间</div><div class="v">${bp.boardingTime || '-'}</div></div>
      <div><div class="k">舱位</div><div class="v">${cabinLabel(resolveBoardingPassCabin(bp))}</div></div>
      <div><div class="k">订单号</div><div class="v">${bp.orderId || '-'}</div></div>
      <div><div class="k">乘客ID</div><div class="v">${bp.passengerId || '-'}</div></div>
      <div><div class="k">座位号</div><div class="seat">${bp.seatNo || '-'}</div></div>
    </div>
    ${boardingQrDataUrl.value ? `<img class="qr" src="${boardingQrDataUrl.value}" alt="二维码" />` : ''}
  </div>
</body>
</html>`
}

function downloadBoardingPass() {
  const bp = latestBoardingPass.value
  if (!bp) {
    ElMessage.warning('暂无可下载的登机牌')
    return
  }
  if (bp.boardingPassUrl) {
    const a = document.createElement('a')
    a.href = bp.boardingPassUrl
    a.target = '_blank'
    a.rel = 'noreferrer'
    a.download = `boarding-pass-${bp.orderId || 'unknown'}.png`
    a.click()
    return
  }
  const html = composeBoardingPassHtml()
  const blob = new Blob([html], { type: 'text/html;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `boarding-pass-${bp.orderId || 'unknown'}.html`
  a.click()
  URL.revokeObjectURL(url)
}

function printBoardingPass() {
  if (!latestBoardingPass.value) {
    ElMessage.warning('暂无可打印的登机牌')
    return
  }
  const printWindow = window.open('', '_blank', 'width=860,height=900')
  if (!printWindow) {
    ElMessage.error('浏览器拦截了打印窗口，请允许弹窗后重试')
    return
  }
  printWindow.document.open()
  printWindow.document.write(composeBoardingPassHtml())
  printWindow.document.close()
  printWindow.focus()
  printWindow.print()
}

function openChangeSeatDialog(record) {
  changeSeatForm.orderId = record.orderId
  changeSeatForm.passengerId = record.passengerId
  changeSeatForm.currentSeatNo = record.seatNo
  changeSeatForm.newSeatNo = ''
  changeSeatVisible.value = true
}

async function fetchExitEligibility(orderId, passengerId) {
  const oid = parsePositiveIntId(orderId)
  const pid = parsePositiveIntId(passengerId)
  if (oid == null || pid == null) return false
  const res = await checkinApi.seatMap(oid, pid)
  const d = res?.data
  const ctx = d && typeof d === 'object' && !Array.isArray(d) ? d.passenger : null
  return ctx?.eligibleExitSeat === true
}

async function handleChangeSeat() {
  if (!changeSeatForm.newSeatNo) {
    ElMessage.warning('请输入新座位号')
    return
  }
  const isExitRow = /^12[A-F]|^21[A-F]/i.test(changeSeatForm.newSeatNo.trim())
  if (isExitRow) {
    const ok = await fetchExitEligibility(changeSeatForm.orderId, changeSeatForm.passengerId)
    if (!ok) {
      ElMessage.error('该乘客不符合安全出口座位要求')
      return
    }
    try {
      await ElMessageBox.confirm(
        '安全出口座位需年满 18 周岁、身体健康，可协助应急操作。确认换到该座位吗？',
        '安全出口座位确认',
        { type: 'warning' }
      )
    } catch {
      return
    }
  }
  const oid = parsePositiveIntId(changeSeatForm.orderId)
  const pid = parsePositiveIntId(changeSeatForm.passengerId)
  if (oid == null || pid == null) {
    ElMessage.warning('订单或乘客信息无效')
    return
  }
  changeLoading.value = true
  try {
    await checkinApi.changeSeat(
      oid,
      pid,
      changeSeatForm.newSeatNo.trim().toUpperCase()
    )
    ElMessage.success('换座成功')
    changeSeatVisible.value = false
    await queryCheckin()
  } finally {
    changeLoading.value = false
  }
}

async function handleCancelCheckin(record) {
  await ElMessageBox.confirm('确定要取消该值机记录吗？', '提示', { type: 'warning' })
  const oid = parsePositiveIntId(record.orderId)
  const pid = parsePositiveIntId(record.passengerId)
  if (oid == null || pid == null) {
    ElMessage.error('记录数据异常，无法取消')
    return
  }
  await checkinApi.cancel(oid, pid)
  ElMessage.success('取消值机成功')
  await queryCheckin()
}

watch(
  () => checkinForm.orderId,
  () => {
    seatMapPayload.value = null
    orderSnapshot.value = null
    checkinRecords.value = []
    passengerOptions.value = []
    checkinForm.passengerId = ''
    checkinWindowBlocked.value = false
    checkinWindowMessage.value = ''
  }
)

onMounted(() => {
  bootstrapFromEntryContext()
})

onBeforeRouteUpdate(async to => {
  if (to.name !== 'Checkin') return
  const qOrder = firstQuery(to.query.orderId).trim()
  if (!qOrder) {
    // 从 /checkin?orderId= 回到 /checkin 时清空，避免仍显示上一单的座位图
    checkinForm.orderId = ''
    checkinForm.passengerId = ''
    checkinForm.seatNo = ''
    seatMapPayload.value = null
    orderSnapshot.value = null
    checkinRecords.value = []
    passengerOptions.value = []
    checkinWindowBlocked.value = false
    checkinWindowMessage.value = ''
    orderStore.setOrderId(null)
    return
  }
  checkinForm.orderId = qOrder
  checkinForm.passengerId = firstQuery(to.query.passengerId).trim()
  await queryCheckin()
})

watch(
  () => boardingPassPayloadText.value,
  async (payload) => {
    if (!payload) {
      boardingQrDataUrl.value = ''
      return
    }
    try {
      boardingQrDataUrl.value = await QRCode.toDataURL(payload, {
        width: 180,
        margin: 1
      })
    } catch {
      boardingQrDataUrl.value = ''
    }
  },
  { immediate: true }
)
</script>

<style scoped>
.checkin-page {
  max-width: 1100px;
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
.top-form {
  margin-bottom: 8px;
}
.flight-banner {
  margin: 12px 0 18px;
  padding: 14px 16px;
  border-radius: 10px;
  background: linear-gradient(120deg, #eff6ff 0%, #f8fafc 100%);
  border: 1px solid #e5e7eb;
}
.fb-main {
  display: flex;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
}
.fb-no {
  font-size: 20px;
  font-weight: 900;
  color: #0f172a;
}
.fb-route {
  font-size: 15px;
  font-weight: 700;
  color: #334155;
}
.fb-sub {
  margin-top: 6px;
  font-size: 13px;
  color: #64748b;
}
.fb-cabin {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.fb-tip {
  font-size: 12px;
  color: #94a3b8;
}
.cabin-tabs {
  margin-top: 6px;
}
.cabin-tabs :deep(.el-tabs__header) {
  margin-bottom: 8px;
}
.cabin-hint {
  margin: 0 0 12px;
  font-size: 12px;
  color: #64748b;
}
.section-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 12px;
  flex-wrap: wrap;
}
.section-title {
  font-size: 16px;
  font-weight: 600;
  margin: 12px 0;
}
.legend {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 14px;
  font-size: 12px;
  color: #64748b;
}
.legend span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.lg {
  width: 12px;
  height: 12px;
  border-radius: 3px;
  display: inline-block;
  border: 1px solid #cbd5e1;
}
.lg-free {
  background: #dcfce7;
}
.lg-occ {
  background: #e5e7eb;
}
.lg-cur {
  background: #dbeafe;
}
.lg-exit {
  background: #fef3c7;
}
.lg-baby {
  background: #fce7f3;
}
.lg-acc {
  background: #e0e7ff;
}

.seat-map-section {
  margin-top: 10px;
}
.seat-lock-alert { margin-bottom: 10px; }
.bottom-form {
  max-width: 560px;
  margin-top: 18px;
}

.checkin-records {
  margin-top: 20px;
}
.boarding-pass-card {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  background: linear-gradient(135deg, #f8fbff 0%, #eef6ff 100%);
  padding: 14px;
  margin-bottom: 14px;
}
.boarding-left {
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
  color: #374151;
  flex: 1;
  min-width: 0;
}
.boarding-title {
  font-size: 16px;
  font-weight: 800;
  color: #1f2937;
}
.boarding-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px 14px;
}
.bg-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.bg-item .k {
  font-size: 11px;
  color: #9ca3af;
}
.bg-item .v {
  font-weight: 600;
  color: #111827;
  word-break: break-all;
}
.seat-strong {
  font-size: 18px;
  font-weight: 900;
  color: #e31837;
}
.cabin-strong {
  font-size: 15px;
  font-weight: 800;
  color: #b45309;
}
.bp-link {
  font-size: 13px;
}
.bp-actions {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.boarding-qr-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}
.boarding-qr {
  width: 86px;
  height: 86px;
  border: 2px dashed #60a5fa;
  border-radius: 6px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #1d4ed8;
  font-size: 20px;
  font-weight: 700;
  background: #fff;
  flex-shrink: 0;
}
.qr-caption {
  font-size: 12px;
  color: #64748b;
}
.dlg-hint {
  margin-bottom: 0;
}
@media (max-width: 720px) {
  .row {
    grid-template-columns: 28px 1fr 40px 1fr;
    gap: 4px;
  }
  .boarding-grid {
    grid-template-columns: 1fr;
  }
}
</style>
