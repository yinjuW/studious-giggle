<template>
  <div class="seat-map-wrap" v-if="seatRows.length">
    <div class="legend">
      <span><i class="lg lg-free" />可选</span>
      <span><i class="lg lg-occ" />已占</span>
      <span><i class="lg lg-sel" />已选</span>
      <span><i class="lg lg-exit" />出口</span>
    </div>
    <div class="fuselage">
      <div class="row header-row" aria-hidden="true">
        <span class="row-label" />
        <span class="letters"><span>A</span><span>B</span><span>C</span></span>
        <span class="aisle-gap" />
        <span class="letters"><span>D</span><span>E</span><span>F</span></span>
      </div>
      <div v-for="block in seatRows" :key="block.row" class="row" :class="{ 'exit-row': block.exitRow }">
        <span class="row-label">{{ block.row }}</span>
        <div class="group">
          <button
            v-for="col in ['A', 'B', 'C']"
            :key="col"
            type="button"
            class="seat-btn"
            :class="seatClass(block.cols[col])"
            :disabled="isDisabled(block.cols[col])"
            @click="onPick(block.cols[col])"
          >
            {{ col }}
          </button>
        </div>
        <div class="aisle"><span>过道</span></div>
        <div class="group">
          <button
            v-for="col in ['D', 'E', 'F']"
            :key="col"
            type="button"
            class="seat-btn"
            :class="seatClass(block.cols[col])"
            :disabled="isDisabled(block.cols[col])"
            @click="onPick(block.cols[col])"
          >
            {{ col }}
          </button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  seats: { type: Array, default: () => [] },
  /** 单选高亮（值机等页） */
  selectedSeat: { type: String, default: '' },
  /** 多选高亮（预订多乘客各一座）；非空时优先于 selectedSeat */
  selectedSeats: { type: Array, default: () => [] },
  cabin: { type: String, default: '' }
})

const emit = defineEmits(['pick'])

const seatRows = computed(() => {
  const list = Array.isArray(props.seats) ? props.seats : []
  const filtered = props.cabin ? list.filter(item => item.cabin === props.cabin) : list
  const byRow = new Map()
  for (const seat of filtered) {
    const row = Number(seat.row)
    const col = String(seat.col || '').toUpperCase()
    if (!Number.isFinite(row) || !col) continue
    if (!byRow.has(row)) byRow.set(row, { row, cols: {}, exitRow: false })
    const block = byRow.get(row)
    block.cols[col] = seat
    if (seat.exitRow || seat.specialType === 'EXIT') block.exitRow = true
  }
  return Array.from(byRow.values()).sort((a, b) => a.row - b.row)
})

function isDisabled(seat) {
  if (!seat) return true
  return seat.status === 'OCCUPIED'
}

function isSeatSelected(seat) {
  if (!seat) return false
  const no = String(seat.seatNo || '').toUpperCase()
  const multi = Array.isArray(props.selectedSeats) ? props.selectedSeats : []
  if (multi.length > 0) {
    return multi.some((s) => String(s || '').toUpperCase() === no)
  }
  return String(props.selectedSeat || '').toUpperCase() === no
}

function seatClass(seat) {
  if (!seat) return 'empty'
  if (isSeatSelected(seat)) return 'selected'
  if (seat.status === 'OCCUPIED') return 'occupied'
  if (seat.specialType === 'EXIT') return 'exit'
  return 'free'
}

function onPick(seat) {
  if (!seat || isDisabled(seat)) return
  emit('pick', seat)
}
</script>

<style scoped>
.seat-map-wrap {
  width: min(100%, 620px);
}
.legend { display: flex; flex-wrap: wrap; gap: 10px 14px; font-size: 12px; color: #64748b; margin-bottom: 10px; }
.legend span { display: inline-flex; align-items: center; gap: 4px; }
.lg { width: 12px; height: 12px; border-radius: 3px; display: inline-block; border: 1px solid #cbd5e1; }
.lg-free { background: #dcfce7; }
.lg-occ { background: #e5e7eb; }
.lg-sel { background: #dbeafe; }
.lg-exit { background: #fef3c7; }
.fuselage { border: 1px solid #e2e8f0; border-radius: 12px; padding: 12px 14px; background: #fff; }
.row { display: grid; grid-template-columns: 44px 1fr 68px 1fr; gap: 10px; align-items: center; margin-bottom: 8px; }
.header-row { font-size: 12px; color: #94a3b8; font-weight: 700; margin-bottom: 10px; }
.row-label { text-align: right; padding-right: 6px; font-size: 13px; color: #64748b; font-weight: 700; }
.letters { display: grid; grid-template-columns: repeat(3, 1fr); text-align: center; gap: 8px; }
.aisle-gap { width: 68px; }
.group { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.aisle { display: flex; align-items: center; justify-content: center; border: 1px dashed #cbd5e1; border-radius: 8px; min-height: 42px; color: #94a3b8; font-size: 11px; }
.seat-btn { height: 42px; border-radius: 9px; border: 1px solid #cbd5e1; font-size: 12px; font-weight: 700; cursor: pointer; }
.seat-btn.free { background: #ecfdf5; color: #166534; }
.seat-btn.occupied { background: #e5e7eb; color: #6b7280; cursor: not-allowed; }
.seat-btn.selected { background: #dbeafe; color: #1d4ed8; border-color: #60a5fa; }
.seat-btn.exit { background: #fef9c3; color: #854d0e; border-color: #facc15; }
.seat-btn.empty { visibility: hidden; pointer-events: none; }
@media (max-width: 768px) {
  .seat-map-wrap {
    width: 100%;
  }
  .row {
    grid-template-columns: 34px 1fr 46px 1fr;
    gap: 6px;
  }
  .group,
  .letters {
    gap: 5px;
  }
  .seat-btn {
    height: 34px;
    font-size: 11px;
  }
  .aisle {
    min-height: 34px;
    font-size: 10px;
  }
}
</style>
